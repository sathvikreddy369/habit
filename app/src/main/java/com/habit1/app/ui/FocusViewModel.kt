package com.habit1.app.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.habit1.app.HabitApplication
import com.habit1.app.platform.receiver.FocusAlertReceiver
import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import com.habit1.app.ui.today.TodayHabitItem
import java.time.LocalDate
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal data class Session(val habit: TodayHabitItem, val date: LocalDate)

internal data class Timer(
    val elapsedMs: Long = 0,
    val startedAt: Long? = null
) {
    fun elapsed(now: Long): Long = elapsedMs + (startedAt?.let { now - it } ?: 0)

    fun toggle(now: Long): Timer = if (startedAt == null) copy(startedAt = now)
        else Timer(elapsed(now))
}

internal data class FocusTarget(val id: String, val name: String, val date: LocalDate)

class FocusViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as HabitApplication).container
    internal var session by mutableStateOf<Session?>(null)
        private set
    internal var showSession by mutableStateOf(false)
    internal var stopwatch by mutableStateOf(Timer())
    private val prefs = application.getSharedPreferences("focus", Context.MODE_PRIVATE)
    private val boot = Settings.Global.getInt(application.contentResolver, Settings.Global.BOOT_COUNT, 0)
    internal val habits = container.habitRepository.observeActiveHabits()
    internal var alerts by mutableStateOf(prefs.getBoolean("alerts", false))
        private set
    internal var vibrate by mutableStateOf(prefs.getBoolean("vibrate", true))
        private set
    internal var target by mutableStateOf<FocusTarget?>(null)
    internal var pomodoro by mutableStateOf(Timer())
        private set
    internal var focusMinutes by mutableStateOf(25)
    internal var breakMinutes by mutableStateOf(5)
    internal var onBreak by mutableStateOf(false)
        private set
    internal var rounds by mutableStateOf(0)
        private set
    internal var completionDismissed by mutableStateOf(false)
        private set
    internal var logged by mutableStateOf(false)
        private set
    internal val duration get() = (if (onBreak) breakMinutes else focusMinutes) * 60_000L
    internal val finished get() = pomodoro.elapsedMs >= duration
    private var completion: Job? = null
    internal var saving by mutableStateOf(false)
        private set
    internal var message by mutableStateOf<String?>(null)
        private set

    init {
        focusMinutes = prefs.getInt("focus", 25)
        breakMinutes = prefs.getInt("rest", 5)
        if (prefs.getInt("boot", -1) == boot && prefs.getBoolean("active", false)) {
            onBreak = prefs.getBoolean("break", false)
            rounds = prefs.getInt("rounds", 0)
            logged = prefs.getBoolean("logged", false)
            completionDismissed = prefs.getBoolean("completionDismissed", false)
            pomodoro = Timer(prefs.getLong("elapsed", 0), prefs.getLong("start", -1).takeIf { it >= 0 })
            prefs.getString("id", null)?.let {
                target = FocusTarget(it, prefs.getString("name", "").orEmpty(), LocalDate.parse(prefs.getString("date", null)))
            }
            watchCompletion()
        }
    }

    internal fun setMinutes(focus: Boolean, minutes: Int) {
        if (pomodoro != Timer() || minutes !in 1..240) return
        if (focus) focusMinutes = minutes else breakMinutes = minutes
        persist()
    }

    internal fun setAlertMode(vibration: Boolean) {
        vibrate = vibration
        prefs.edit().putBoolean("vibrate", vibration).apply()
    }

    internal fun enableAlerts(enabled: Boolean) {
        alerts = enabled
        persist()
    }

    internal fun dismissCompletion() {
        if (!finished) return
        completionDismissed = true
        persist()
    }

    internal fun togglePomodoro() {
        if (saving) return
        val now = SystemClock.elapsedRealtime()
        if (pomodoro.startedAt != null && pomodoro.elapsed(now) >= duration) {
            watchCompletion()
            return
        }
        if (finished) {
            completionDismissed = false
            onBreak = !onBreak
            if (!onBreak) target = target?.copy(date = LocalDate.now())
            logged = false
            pomodoro = Timer(startedAt = now)
        } else {
            if (pomodoro == Timer()) target = target?.copy(date = LocalDate.now())
            pomodoro = pomodoro.toggle(now)
        }
        message = null
        persist()
        watchCompletion()
    }

    internal fun resetPomodoro() {
        completionDismissed = false
        pomodoro = Timer()
        logged = false
        message = null
        persist()
        watchCompletion()
    }

    internal fun refreshTimer() {
        if (pomodoro.startedAt != null) watchCompletion()
    }

    private fun watchCompletion() {
        completion?.cancel()
        if (pomodoro.startedAt == null) return
        completion = viewModelScope.launch {
            delay((duration - pomodoro.elapsed(SystemClock.elapsedRealtime())).coerceAtLeast(0))
            if (alerts) {
                FocusAlertReceiver.deliver(getApplication(), prefs.getLong("deadline", 0L))
            }
            pomodoro = Timer(duration)
            if (!onBreak) rounds++
            persist()
        }
    }

    private fun persist() {
        val deadline = pomodoro.startedAt?.let { it + duration - pomodoro.elapsedMs }
        val previous = prefs.getLong("deadline", 0L)
        val next = if (alerts) deadline ?: 0L else 0L
        prefs.edit().putInt("boot", boot).putBoolean("active", pomodoro != Timer())
            .putBoolean("alerts", alerts).putLong("deadline", if (finished && alerts) previous else next)
            .putInt("focus", focusMinutes).putInt("rest", breakMinutes)
            .putBoolean("break", onBreak).putInt("rounds", rounds).putBoolean("logged", logged)
            .putBoolean("completionDismissed", completionDismissed)
            .putLong("elapsed", pomodoro.elapsedMs).putLong("start", pomodoro.startedAt ?: -1)
            .putString("id", target?.id).putString("name", target?.name)
            .putString("date", target?.date?.toString()).apply()
        if (previous != next && (!finished || !alerts)) {
            FocusAlertReceiver.schedule(getApplication(), next.takeIf { it > 0 })
        }
    }

    internal fun logPomodoro() {
        val selected = target ?: return
        if (!finished || onBreak || logged || saving) return
        saveMinutes(selected, focusMinutes.toLong(), true)
    }

    fun openSession(habit: TodayHabitItem, date: LocalDate) {
        if (session == null || stopwatch == Timer()) {
            session = Session(habit, date)
            message = null
        } else if (session?.habit?.id != habit.id || session?.date != date) {
            message = "Finish or reset this session before starting another habit."
        }
        showSession = true
    }

    internal fun clearSession() {
        stopwatch = Timer()
        session = null
        showSession = false
        message = null
    }

    internal fun logSession() {
        val target = session ?: return
        if (saving) return
        val now = SystemClock.elapsedRealtime()
        val minutes = stopwatch.elapsed(now) / 60_000
        if (minutes == 0L) return
        stopwatch = Timer(stopwatch.elapsed(now))
        saveMinutes(FocusTarget(target.habit.id, target.habit.name, target.date), minutes, false)
    }

    private fun saveMinutes(target: FocusTarget, minutes: Long, fromPomodoro: Boolean) {
        saving = true
        viewModelScope.launch {
            try {
                val result = container.recordHabitProgressUseCase.addDuration(
                    target.id, target.date, minutes.toDouble()
                )
                if (result.isSuccess) {
                    if (fromPomodoro) {
                        logged = true
                        persist()
                    } else clearSession()
                    message = "Added $minutes min to ${target.name}"
                } else {
                    message = "Couldn’t save this session. Check that the habit is active."
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                message = "Couldn’t save this session. Try again."
            } finally {
                saving = false
            }
        }
    }
}
