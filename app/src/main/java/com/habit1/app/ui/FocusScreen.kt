package com.habit1.app.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun FocusScreen(model: FocusViewModel) {
    val session = model.session
    val tracking = model.showSession && session != null
    val timer = if (tracking) model.stopwatch else model.pomodoro
    val duration = model.duration
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var confirmReset by remember(tracking) { mutableStateOf(false) }
    LaunchedEffect(timer, tracking, duration) {
        now = SystemClock.elapsedRealtime()
        while (timer.startedAt != null) {
            delay(1000 - timer.elapsed(now) % 1000)
            now = SystemClock.elapsedRealtime()
        }
    }
    val elapsed = timer.elapsed(now).coerceAtLeast(0)
    val finished = !tracking && model.finished
    val seconds = if (tracking) elapsed / 1000 else (duration - elapsed).coerceAtLeast(0).plus(999) / 1000
    val display = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    val accent = if (!tracking && model.onBreak) MaterialTheme.colorScheme.tertiary
        else MaterialTheme.colorScheme.primary

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Focus", style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start))
        if (session != null) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Pomodoro", "Habit timer").forEachIndexed { index, title ->
                    SegmentedButton(
                        selected = tracking == (index == 1),
                        onClick = { model.showSession = index == 1 },
                        shape = SegmentedButtonDefaults.itemShape(index, 2)
                    ) { Text(title) }
                }
            }
        }
        if (tracking) {
            Text(session.habit.name, style = MaterialTheme.typography.titleLarge)
            Text(
                session.date.format(DateTimeFormatter.ofPattern("EEE, MMM d")) +
                    " · ${session.habit.targetValue.toInt()} min target",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(if (model.onBreak) "Break" else "Pomodoro", style = MaterialTheme.typography.titleLarge)
            Text("${model.rounds} focus sessions completed", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Box(Modifier.size(224.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = {
                    if (tracking) {
                        (elapsed / (session.habit.targetValue * 60_000)).toFloat().coerceIn(0f, 1f)
                    } else (1f - elapsed.toFloat() / duration).coerceIn(0f, 1f)
                },
                modifier = Modifier.fillMaxSize(),
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeWidth = 9.dp
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(display, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        finished -> "Complete"
                        timer.startedAt != null -> "Running"
                        elapsed > 0 -> "Paused"
                        else -> "Ready"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                enabled = (tracking || elapsed > 0) && !model.saving,
                onClick = { confirmReset = true },
                modifier = Modifier.weight(1f).height(50.dp)
            ) { Text("Reset") }
            Button(
                enabled = !model.saving,
                modifier = Modifier.weight(1f).height(50.dp),
                onClick = {
                    val instant = SystemClock.elapsedRealtime()
                    if (tracking) {
                        model.stopwatch = timer.toggle(instant)
                    } else {
                        model.togglePomodoro()
                    }
                }
            ) {
                Text(when {
                    finished -> if (model.onBreak) "Start focus" else "Start break"
                    timer.startedAt != null -> "Pause"
                    elapsed > 0 -> "Resume"
                    else -> "Start"
                })
            }
        }
        if (tracking) {
            FilledTonalButton(
                enabled = elapsed >= 60_000 && !model.saving,
                onClick = model::logSession,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Log ${elapsed / 60_000} min") }
            Text("Only full minutes are logged.", style = MaterialTheme.typography.bodySmall)
        } else {
            PomodoroSettings(model)
            TimerOptions("Focus", listOf(15, 25, 45, 60), model.focusMinutes, timer == Timer()) {
                model.setMinutes(focus = true, minutes = it)
            }
            TimerOptions("Break", listOf(5, 10, 15), model.breakMinutes, timer == Timer()) {
                model.setMinutes(focus = false, minutes = it)
            }
        }
        model.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset timer?") },
            text = { Text(if (tracking) "This session’s unlogged time will be lost." else "Restart this interval.") },
            confirmButton = {
                TextButton(onClick = {
                    if (tracking) model.clearSession() else model.resetPomodoro()
                    confirmReset = false
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimerOptions(
    label: String,
    choices: List<Int>,
    selected: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth()) {
        Text("$label minutes", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { minutes ->
                FilterChip(
                    selected = selected == minutes,
                    enabled = enabled,
                    onClick = { onSelect(minutes) },
                    label = { Text(minutes.toString()) }
                )
            }
            FilterChip(
                selected = selected !in choices,
                enabled = enabled,
                onClick = {
                    input = selected.toString()
                    editing = true
                },
                label = { Text(if (selected in choices) "Custom" else "Custom · $selected") }
            )
        }
    }
    if (editing && enabled) {
        val minutes = input.toIntOrNull()
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("$label duration") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) input = it },
                    label = { Text("Minutes") },
                    supportingText = { Text("1–240 minutes") },
                    isError = input.isNotEmpty() && minutes !in 1..240,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(enabled = minutes in 1..240, onClick = {
                    minutes?.let(onSelect)
                    editing = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PomodoroSettings(model: FocusViewModel) {
    val habits by model.habits.collectAsStateWithLifecycle(emptyList())
    val timed = habits.filter { it.measurementType == "DURATION" && !it.isPaused && !it.isCurrentlyPaused }
    val target = model.target
    var expanded by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        model.enableAlerts(it)
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    if (!model.onBreak) {
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(
                enabled = model.pomodoro == Timer(),
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(target?.name ?: "Standalone · Choose a Time habit", maxLines = 1)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("Standalone") }, onClick = {
                    model.target = null
                    expanded = false
                })
                timed.forEach { habit ->
                    DropdownMenuItem(text = { Text(habit.name) }, onClick = {
                        model.target = FocusTarget(habit.id, habit.name, java.time.LocalDate.now())
                        expanded = false
                    })
                }
                if (timed.isEmpty()) {
                    DropdownMenuItem(text = { Text("Create a habit with Time to link it") },
                        onClick = {}, enabled = false)
                }
            }
        }
        if (model.finished && target != null && !model.logged) {
            FilledTonalButton(
                enabled = !model.saving,
                onClick = model::logPomodoro,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Log ${model.focusMinutes} min · ${target.name}") }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Timer alerts", modifier = Modifier.weight(1f))
        Switch(checked = model.alerts, onCheckedChange = { enabled ->
            if (enabled && android.os.Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else model.enableAlerts(enabled)
        })
    }
    if (model.alerts) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("Vibration", "Sound").forEachIndexed { index, label ->
                SegmentedButton(
                    selected = model.vibrate == (index == 0),
                    onClick = { model.setAlertMode(index == 0) },
                    shape = SegmentedButtonDefaults.itemShape(index, 2)
                ) { Text(label) }
            }
        }
    }
}

@Composable
internal fun RunningTimer(model: FocusViewModel, open: () -> Unit) {
    val tracking = model.stopwatch.startedAt != null ||
        (model.stopwatch != Timer() && model.pomodoro == Timer())
    val timer = if (tracking) model.stopwatch else model.pomodoro
    val finished = !tracking && model.finished
    if (timer == Timer() || (finished && model.completionDismissed)) return
    var now by remember(timer) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(timer) {
        while (timer.startedAt != null) {
            delay(1000 - timer.elapsed(now) % 1000)
            now = SystemClock.elapsedRealtime()
        }
    }
    val elapsed = timer.elapsed(now)
    val seconds = if (tracking) elapsed / 1000 else (model.duration - elapsed).coerceAtLeast(0).plus(999) / 1000
    val label = when {
        tracking -> model.session?.habit?.name.orEmpty()
        model.onBreak -> "Break"
        else -> model.target?.name ?: "Pomodoro"
    }
    Surface(
        onClick = {
            model.showSession = tracking
            open()
        },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    ) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(if (finished) "Complete" else String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60),
                style = MaterialTheme.typography.titleMedium)
            if (finished) {
                TextButton(onClick = { model.showSession = false; open() }) { Text("Open") }
                IconButton(onClick = model::dismissCompletion) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss completed Pomodoro")
                }
            } else {
                val running = timer.startedAt != null
                IconButton(enabled = !model.saving, onClick = {
                    if (tracking) model.stopwatch = timer.toggle(SystemClock.elapsedRealtime())
                    else model.togglePomodoro()
                }) {
                    Icon(if (running) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (running) "Pause timer" else "Resume timer")
                }
            }
        }
    }
}
