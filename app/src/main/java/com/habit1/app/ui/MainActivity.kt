package com.habit1.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import com.habit1.app.HabitApplication
import com.habit1.app.ui.habits.form.HabitFormScreen
import com.habit1.app.ui.habits.form.HabitFormViewModel
import com.habit1.app.ui.habits.list.HabitListScreen
import com.habit1.app.ui.habits.list.HabitListViewModel
import com.habit1.app.ui.navigation.Screen
import com.habit1.app.ui.security.LockScreen
import com.habit1.app.ui.theme.HabitTheme
import com.habit1.app.ui.today.TodayScreen
import com.habit1.app.ui.today.TodayViewModel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Event
import androidx.compose.foundation.layout.Column
import com.habit1.app.ui.analytics.GlobalAnalyticsScreen
import com.habit1.app.ui.analytics.GlobalAnalyticsViewModel

class MainActivity : FragmentActivity() {

    private val pendingDestination = mutableStateOf<Screen?>(null)

    private val timers: FocusViewModel by viewModels()

    private val todayViewModel: TodayViewModel by viewModels {
        val app = application as HabitApplication
        TodayViewModel.Factory(
            habitRepository = app.container.habitRepository,
            habitRecordRepository = app.container.habitRecordRepository,
            dailyGoalRepository = app.container.dailyGoalRepository,
            dailyReviewRepository = app.container.dailyReviewRepository,
            goalReminderScheduler = app.container.goalReminderScheduler,
            categoryRepository = app.container.categoryRepository,
            userPreferences = app.container.userPreferences
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseDestination(intent)?.let { destination ->
            pendingDestination.value = destination
        }
    }

    override fun onResume() {
        super.onResume()
        timers.refreshTimer()
        val app = application as? HabitApplication ?: return
        lifecycleScope.launch {
            val prefs = app.container.userPreferences.userPreferencesFlow.first()
            if (prefs.leetcodeSyncEnabled) {
                app.container.leetCodeSyncScheduler.ensureScheduled(prefs.leetcodeLastCheckEpochMillis)
            }
            app.container.reminderCoordinator.reconcileAllReminders()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val app = application as HabitApplication
            val userPrefs by app.container.userPreferences.userPreferencesFlow.collectAsStateWithLifecycle(initialValue = null)
            val isDarkTheme = when (userPrefs?.themeMode) {
                "LIGHT" -> false
                "DARK", "AMOLED" -> true
                else -> isSystemInDarkTheme()
            }
            val isAmoled = userPrefs?.themeMode == "AMOLED"
            val accentColorHex = userPrefs?.accentColorHex ?: "#FF2D2D"

            HabitTheme(darkTheme = isDarkTheme, isAmoled = isAmoled, accentColorHex = accentColorHex) {
                val isLocked by app.container.appLockManager.isLocked.collectAsStateWithLifecycle()
                val isAppLockEnabled by app.container.appLockManager.isAppLockEnabled.collectAsStateWithLifecycle()

                // Dynamic FLAG_SECURE protection (Decision 7.2)
                LaunchedEffect(isAppLockEnabled) {
                    if (isAppLockEnabled) {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (isLocked) {
                        var authError by remember { mutableStateOf<String?>(null) }
                        LockScreen(
                            onTriggerAuth = {
                                authError = null
                                app.container.biometricAuthManager.authenticate(
                                    activity = this@MainActivity,
                                    title = "Unlock Habit1",
                                    subtitle = "Authenticate to access your habits and history",
                                    onSuccess = {
                                        authError = null
                                        app.container.appLockManager.unlock()
                                    },
                                    onError = { errorCode, errString ->
                                        if (errorCode != androidx.biometric.BiometricPrompt.ERROR_USER_CANCELED &&
                                            errorCode != androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                                            errorCode != androidx.biometric.BiometricPrompt.ERROR_CANCELED) {
                                            authError = errString.toString()
                                        }
                                    },
                                    onFailed = {
                                        authError = "Authentication failed. Please try again."
                                    }
                                )
                            },
                            errorMessage = authError
                        )
                    } else {
                        val initialDestination = remember { parseDestination(intent) }
                    val backstack = remember {
                        mutableStateListOf<Screen>().apply {
                            add(Screen.Today)
                            if (initialDestination != null) {
                                add(initialDestination)
                            }
                        }
                    }
                    val currentScreen = backstack.lastOrNull() ?: Screen.Today

                    val newDest = pendingDestination.value
                    LaunchedEffect(newDest) {
                        if (newDest != null) {
                            if (backstack.lastOrNull() != newDest) {
                                backstack.add(newDest)
                            }
                            pendingDestination.value = null
                        }
                    }

                    BackHandler(enabled = backstack.size > 1) {
                        backstack.removeAt(backstack.size - 1)
                    }

                    val isRootDestination = currentScreen is Screen.Today ||
                            currentScreen is Screen.HabitList ||
                            currentScreen is Screen.History ||
                            currentScreen is Screen.Analytics || currentScreen is Screen.Events || currentScreen is Screen.Focus

                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                        bottomBar = {
                            if (isRootDestination) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(32.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        tonalElevation = 6.dp,
                                        shadowElevation = 8.dp,
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val navItems = listOf(
                                                Triple("Today", Icons.Default.CheckCircle, currentScreen is Screen.Today),
                                                Triple("Habits", Icons.AutoMirrored.Filled.List, currentScreen is Screen.HabitList),
                                                Triple("Focus", Icons.Default.Timer, currentScreen is Screen.Focus),
                                                Triple("Events", Icons.Default.Event, currentScreen is Screen.Events),
                                                Triple("Analytics", Icons.Default.Assessment, currentScreen is Screen.Analytics || currentScreen is Screen.History)
                                            )
                                            navItems.forEach { (label, icon, selected) ->
                                                val targetScreen = when (label) {
                                                    "Today" -> Screen.Today
                                                    "Habits" -> Screen.HabitList
                                                    "Focus" -> Screen.Focus
                                                    "Events" -> Screen.Events
                                                    else -> Screen.Analytics
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(24.dp),
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        androidx.compose.ui.graphics.Color.Transparent
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(24.dp))
                                                        .clickable {
                                                            if (currentScreen != targetScreen) {
                                                                backstack.clear()
                                                                backstack.add(Screen.Today)
                                                                if (targetScreen != Screen.Today) {
                                                                    backstack.add(targetScreen)
                                                                }
                                                            }
                                                        }
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(vertical = 7.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally
                                                    ) {
                                                        Icon(
                                                            imageVector = icon,
                                                            contentDescription = label,
                                                            tint = if (selected) {
                                                                MaterialTheme.colorScheme.onPrimaryContainer
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                        Text(
                                                            text = label,
                                                            fontSize = 11.sp,
                                                            maxLines = 1,
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    ) { scaffoldPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = scaffoldPadding.calculateBottomPadding())
                        ) {
                            when (currentScreen) {
                                is Screen.Events -> EventsScreen(app.container.database.calendarEventDao())
                                is Screen.Focus -> FocusScreen(timers)
                                is Screen.Today -> {
                                    TodayScreen(
                                        viewModel = todayViewModel,
                                        runningTimer = {
                                            RunningTimer(timers) { backstack.add(Screen.Focus) }
                                        },
                                        onOpenTimer = { habit, date ->
                                            timers.openSession(habit, date)
                                            backstack.add(Screen.Focus)
                                        },
                                        onCreateHabit = {
                                            backstack.add(Screen.HabitForm(null))
                                        },
                                        onOpenCustomReminders = {
                                            backstack.add(Screen.CustomReminders)
                                        },
                                        onOpenRevisions = {
                                            backstack.add(Screen.Revisions)
                                        },
                                        onInspectHabit = { habitId ->
                                            backstack.add(Screen.HabitHistory(habitId))
                                        },
                                        onNavigateToHabits = {
                                            backstack.clear()
                                            backstack.add(Screen.Today)
                                            backstack.add(Screen.HabitList)
                                        },
                                        onNavigateToHistory = {
                                            backstack.clear()
                                            backstack.add(Screen.Today)
                                            backstack.add(Screen.History)
                                        },
                                        onNavigateToSettings = {
                                            backstack.add(Screen.Settings)
                                        }
                                    )
                                }

                                is Screen.HabitList -> {
                                    val habitListViewModel: HabitListViewModel = viewModel(
                                        factory = HabitListViewModel.Factory(
                                            habitRepository = app.container.habitRepository,
                                            categoryRepository = app.container.categoryRepository,
                                            habitRecordRepository = app.container.habitRecordRepository,
                                            reminderCoordinator = app.container.reminderCoordinator
                                        )
                                    )
                                    HabitListScreen(
                                        viewModel = habitListViewModel,
                                        onCreateHabit = {
                                            backstack.add(Screen.HabitForm(null))
                                        },
                                        onEditHabit = { habitId ->
                                            backstack.add(Screen.HabitForm(habitId))
                                        },
                                        onInspectHabit = { habitId ->
                                            backstack.add(Screen.HabitHistory(habitId))
                                        },
                                        onNavigateToTemplates = {
                                            backstack.add(Screen.HabitTemplates)
                                        },
                                        onNavigateToSettings = {
                                            backstack.add(Screen.Settings)
                                        },
                                        onNavigateBack = null
                                    )
                                }

                                is Screen.HabitTemplates -> {
                                    com.habit1.app.ui.habits.templates.HabitTemplatesScreen(
                                        onSelectTemplate = { templateId ->
                                            backstack.add(Screen.HabitForm(habitId = null, templateId = templateId))
                                        },
                                        onNavigateBack = {
                                            if (backstack.size > 1) {
                                                backstack.removeAt(backstack.size - 1)
                                            }
                                        }
                                    )
                                }

                                is Screen.HabitForm -> {
                                    val formKey = currentScreen.habitId ?: ("new_habit_" + (currentScreen.templateId ?: "empty"))
                                    val habitFormViewModel: HabitFormViewModel = viewModel(
                                        key = formKey,
                                        factory = HabitFormViewModel.Factory(
                                            habitRepository = app.container.habitRepository,
                                            reminderCoordinator = app.container.reminderCoordinator,
                                            categoryRepository = app.container.categoryRepository,
                                            habitId = currentScreen.habitId,
                                            templateId = currentScreen.templateId
                                        )
                                    )
                                    HabitFormScreen(
                                        viewModel = habitFormViewModel,
                                        onNavigateBack = {
                                            if (backstack.size > 1) {
                                                backstack.removeAt(backstack.size - 1)
                                            }
                                        }
                                    )
                                }

                                is Screen.Analytics -> {
                                    val analyticsViewModel: GlobalAnalyticsViewModel = viewModel(
                                        factory = GlobalAnalyticsViewModel.Factory(
                                            habitRepository = app.container.habitRepository,
                                            habitRecordRepository = app.container.habitRecordRepository,
                                            computeGlobalAnalyticsUseCase = app.container.computeGlobalAnalyticsUseCase
                                        )
                                    )
                                    GlobalAnalyticsScreen(
                                        viewModel = analyticsViewModel,
                                        onSwitch = { backstack[backstack.lastIndex] = Screen.History },
                                        onInspectHabit = { habitId ->
                                            backstack.add(Screen.HabitHistory(habitId))
                                        },
                                        onNavigateToSettings = {
                                            backstack.add(Screen.Settings)
                                        }
                                    )
                                }

                                is Screen.History -> {
                                    val historyViewModel: com.habit1.app.ui.history.HistoryViewModel = viewModel(
                                        factory = com.habit1.app.ui.history.HistoryViewModel.Factory(
                                            habitRepository = app.container.habitRepository,
                                            habitRecordRepository = app.container.habitRecordRepository,
                                            dailyGoalRepository = app.container.dailyGoalRepository,
                                            dailyReviewRepository = app.container.dailyReviewRepository
                                        )
                                    )

                                    com.habit1.app.ui.history.HistoryScreen(
                                        viewModel = historyViewModel,
                                        onNavigateBack = null,
                                        onSwitch = { backstack[backstack.lastIndex] = Screen.Analytics },
                                        onInspectHabit = { habitId ->
                                            backstack.add(Screen.HabitHistory(habitId))
                                        },
                                        onNavigateToSettings = {
                                            backstack.add(Screen.Settings)
                                        }
                                    )
                                }

                                is Screen.HabitHistory -> {
                                    val habitHistoryViewModel: com.habit1.app.ui.history.HabitHistoryViewModel = viewModel(
                                        key = "habit_history_${currentScreen.habitId}",
                                        factory = com.habit1.app.ui.history.HabitHistoryViewModel.Factory(
                                            habitId = currentScreen.habitId,
                                            habitRepository = app.container.habitRepository,
                                            habitRecordRepository = app.container.habitRecordRepository,
                                            computeHabitAnalytics = app.container.computeHabitAnalyticsUseCase
                                        )
                                    )
                                    com.habit1.app.ui.history.HabitHistoryScreen(
                                        viewModel = habitHistoryViewModel,
                                        onNavigateBack = {
                                            if (backstack.size > 1) {
                                                backstack.removeAt(backstack.size - 1)
                                            }
                                        },
                                        onEditHabit = { habitId ->
                                            backstack.add(Screen.HabitForm(habitId))
                                        }
                                    )
                                }

                                is Screen.Settings -> {
                                    val settingsViewModel: com.habit1.app.ui.settings.SettingsViewModel = viewModel(
                                        factory = com.habit1.app.ui.settings.SettingsViewModel.Factory(
                                            backupRepository = app.container.backupRepository,
                                            userPreferences = app.container.userPreferences,
                                            habitRepository = app.container.habitRepository,
                                            habitRecordRepository = app.container.habitRecordRepository,
                                            categoryRepository = app.container.categoryRepository,
                                            eveningDigestScheduler = app.container.eveningDigestScheduler,
                                            biometricAuthManager = app.container.biometricAuthManager,
                                            appLockManager = app.container.appLockManager,
                                            appContext = applicationContext,
                                            healthConnectStepClient = app.container.healthConnectStepClient,
                                            stepSyncScheduler = app.container.stepSyncScheduler,
                                            stepSyncCoordinator = app.container.stepSyncCoordinator,
                                            autoBackupScheduler = app.container.autoBackupScheduler,
                                            leetCodeSyncCoordinator = app.container.leetCodeSyncCoordinator,
                                            leetCodeSyncScheduler = app.container.leetCodeSyncScheduler
                                        )
                                    )
                                    com.habit1.app.ui.settings.SettingsScreen(
                                        viewModel = settingsViewModel,
                                        onNavigateToCustomReminders = {
                                            backstack.add(Screen.CustomReminders)
                                        },
                                        onNavigateBack = {
                                            if (backstack.size > 1) {
                                                backstack.removeAt(backstack.size - 1)
                                            }
                                        }
                                    )
                                }

                                is Screen.CustomReminders -> {
                                    com.habit1.app.ui.reminders.CustomRemindersScreen(
                                        dao = app.container.database.customReminderDao(),
                                        scheduler = app.container.customReminderScheduler,
                                        onNavigateBack = {
                                            if (backstack.size > 1) {
                                                backstack.removeAt(backstack.size - 1)
                                            }
                                        }
                                    )
                                }

                                is Screen.Revisions -> {
                                    com.habit1.app.ui.revisions.RevisionsScreen(
                                        dao = app.container.database.revisionDao(),
                                        onNavigateBack = {
                                            if (backstack.size > 1) {
                                                backstack.removeAt(backstack.size - 1)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    companion object {
        fun parseDestination(intent: Intent?): Screen? {
            val uri = intent?.data ?: return null
            if (uri.scheme != "habit1") return null
            if (uri.host == "events") return Screen.Events
            val segments = uri.pathSegments
            val habitId = when {
                uri.host == "open_habit" -> segments.firstOrNull()
                segments.firstOrNull() == "open_habit" -> segments.getOrNull(1)
                else -> null
            }
            return if (!habitId.isNullOrBlank()) {
                Screen.HabitHistory(habitId)
            } else {
                null
            }
        }
    }
}
