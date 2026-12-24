package com.habit1.app.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habit1.app.data.backup.BackupPreviewInfo
import com.habit1.app.data.backup.RestoreMode
import com.habit1.app.data.export.ExportFilter
import com.habit1.app.data.export.ExportFormat
import com.habit1.app.data.export.HabitDataExporter
import com.habit1.app.data.repository.BackupRepository
import com.habit1.app.data.repository.CategoryRepository
import com.habit1.app.data.repository.HabitRecordRepository
import com.habit1.app.data.repository.HabitRepository
import com.habit1.app.data.storage.AppStorageUsage
import com.habit1.app.data.storage.StorageCalculator
import com.habit1.app.domain.mapper.EntityMappers.toDomain
import com.habit1.app.domain.model.Habit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

import com.habit1.app.core.util.DateTimeUtils
import com.habit1.app.data.local.preferences.UserPreferencesDataStore
import com.habit1.app.domain.health.StepSyncCoordinator
import com.habit1.app.domain.health.StepSyncOutcome
import com.habit1.app.domain.model.AppLockTimeout
import com.habit1.app.platform.health.AndroidHealthConnectStepClient
import com.habit1.app.platform.health.HealthConnectAvailability
import com.habit1.app.platform.health.HealthConnectStepClient
import com.habit1.app.platform.health.StepSyncScheduler
import com.habit1.app.platform.reminder.EveningDigestScheduler
import com.habit1.app.platform.security.AppLockManager
import com.habit1.app.platform.security.BiometricAuthManager
import java.time.LocalDate
import java.time.LocalTime

data class SettingsUiState(
    val themeMode: String = "SYSTEM",
    val eveningDigestEnabled: Boolean = false,
    val eveningDigestTime: String = "21:00",
    val appLockEnabled: Boolean = false,
    val appLockTimeout: AppLockTimeout = AppLockTimeout.IMMEDIATELY,
    val canAuthenticate: Boolean = false,
    val isDeviceSecure: Boolean = false,
    val isExporting: Boolean = false,
    val isInspecting: Boolean = false,
    val isRestoring: Boolean = false,
    val previewInfo: BackupPreviewInfo? = null,
    val pendingRestoreUri: Uri? = null,
    val exportSuccessMessage: String? = null,
    val restoreSuccessMessage: String? = null,
    val errorMessage: String? = null,

    // Storage Usage
    val storageUsage: AppStorageUsage? = null,

    // Data Export Dialog State
    val isExportDialogOpen: Boolean = false,
    val allHabits: List<Habit> = emptyList(),
    val selectedHabitIds: Set<String> = emptySet(),
    val exportStartDate: LocalDate? = null,
    val exportEndDate: LocalDate? = null,
    val exportFormat: ExportFormat = ExportFormat.CSV,

    // Health Connect Step Sync State
    val healthConnectAvailability: HealthConnectAvailability = HealthConnectAvailability.NOT_SUPPORTED,
    val healthSyncEnabled: Boolean = false,
    val healthStepPermissionGranted: Boolean = false,
    val healthBackgroundPermissionGranted: Boolean = false,
    val healthSyncLastTimestamp: Long? = null,
    val healthSyncLastStatus: String? = null,
    val healthSyncLastSteps: Long? = null,
    val healthSyncLastTargetDate: String? = null,
    val isSyncingSteps: Boolean = false,
    val hasActiveStepsHabit: Boolean = false,

    // Auto-Backup & Encrypted Backup State
    val autoBackupEnabled: Boolean = false,
    val autoBackupTreeUri: String? = null,
    val autoBackupLastTimestamp: Long? = null,
    val pendingEncryptedRestoreUri: Uri? = null,
    val showEncryptPassphraseDialog: Boolean = false,
    val pendingExportUriForEncryption: Uri? = null,

    // Precision Appearance & LeetCode Sync
    val accentColorHex: String = "#FF2D2D",
    val precisionDotMatrix: Boolean = true,
    val leetcodeSyncEnabled: Boolean = false,
    val leetcodeUsername: String = "",
    val leetcodeAutoComplete: Boolean = true,
    val leetcodeLastPotdTitle: String? = null,
    val leetcodeLastPotdDifficulty: String? = null,
    val leetcodeLastPotdSolved: Boolean = false,
    val leetcodeLastCheckEpochMillis: Long? = null,
    val leetcodeLastCheckStatus: String? = null,
    val isSyncingLeetCode: Boolean = false,
    val networkAuditEntries: List<com.habit1.app.domain.leetcode.NetworkAuditEntry> = emptyList()
)

class SettingsViewModel(
    private val backupRepository: BackupRepository,
    private val userPreferences: UserPreferencesDataStore,
    private val habitRepository: HabitRepository? = null,
    private val habitRecordRepository: HabitRecordRepository? = null,
    private val categoryRepository: CategoryRepository? = null,
    private val eveningDigestScheduler: EveningDigestScheduler? = null,
    private val biometricAuthManager: BiometricAuthManager? = null,
    private val appLockManager: AppLockManager? = null,
    private val appContext: Context? = null,
    private val healthConnectStepClient: HealthConnectStepClient? = null,
    private val stepSyncScheduler: StepSyncScheduler? = null,
    private val stepSyncCoordinator: StepSyncCoordinator? = null,
    private val autoBackupScheduler: com.habit1.app.platform.reminder.AutoBackupScheduler? = null,
    private val leetCodeSyncCoordinator: com.habit1.app.domain.leetcode.LeetCodeSyncCoordinator? = null,
    private val leetCodeSyncScheduler: com.habit1.app.platform.network.LeetCodeSyncScheduler? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        val canAuth = biometricAuthManager?.canAuthenticate() == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
        val isSecure = biometricAuthManager?.isDeviceSecure() ?: false
        viewModelScope.launch {
            userPreferences.userPreferencesFlow.collect { prefs ->
                _uiState.update {
                    it.copy(
                        themeMode = prefs.themeMode,
                        eveningDigestEnabled = prefs.eveningDigestEnabled,
                        eveningDigestTime = prefs.eveningDigestTime,
                        appLockEnabled = prefs.appLockEnabled,
                        appLockTimeout = AppLockTimeout.fromName(prefs.appLockTimeout),
                        canAuthenticate = canAuth,
                        isDeviceSecure = isSecure,
                        healthSyncEnabled = prefs.healthSyncEnabled,
                        healthSyncLastTimestamp = prefs.healthSyncLastTimestamp,
                        healthSyncLastStatus = prefs.healthSyncLastStatus,
                        healthSyncLastSteps = prefs.healthSyncLastSteps,
                        healthSyncLastTargetDate = prefs.healthSyncLastTargetDate,
                        autoBackupEnabled = prefs.autoBackupEnabled,
                        autoBackupTreeUri = prefs.autoBackupTreeUri,
                        autoBackupLastTimestamp = prefs.autoBackupLastTimestamp,
                        accentColorHex = prefs.accentColorHex,
                        precisionDotMatrix = prefs.precisionDotMatrix,
                        leetcodeSyncEnabled = prefs.leetcodeSyncEnabled,
                        leetcodeUsername = prefs.leetcodeUsername,
                        leetcodeAutoComplete = prefs.leetcodeAutoComplete,
                        leetcodeLastPotdTitle = prefs.leetcodeLastPotdTitle,
                        leetcodeLastPotdDifficulty = prefs.leetcodeLastPotdDifficulty,
                        leetcodeLastPotdSolved = prefs.leetcodeLastPotdSolved,
                        leetcodeLastCheckEpochMillis = prefs.leetcodeLastCheckEpochMillis,
                        leetcodeLastCheckStatus = prefs.leetcodeLastCheckStatus,
                        networkAuditEntries = runCatching {
                            kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                                .decodeFromString<List<com.habit1.app.domain.leetcode.NetworkAuditEntry>>(prefs.networkAuditLogJson)
                        }.getOrDefault(emptyList())
                    )
                }
            }
        }
        refreshStorageUsage()
        loadHabitsForExport()
        refreshHealthConnectStatus()
    }

    fun refreshHealthConnectStatus() {
        val client = healthConnectStepClient ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val availability = client.getSdkStatus()
            val hasStepPerm = if (availability == HealthConnectAvailability.AVAILABLE) {
                client.hasStepPermission()
            } else {
                false
            }
            val hasBgPerm = if (availability == HealthConnectAvailability.AVAILABLE) {
                client.hasBackgroundReadPermission()
            } else {
                false
            }
            val hasStepsHabit = stepSyncCoordinator?.findStepsHabit() != null
            val prefs = userPreferences.userPreferencesFlow.first()
            if (prefs.healthSyncEnabled && !hasStepPerm) {
                // Permission was revoked externally: gracefully disable auto-sync
                userPreferences.updateHealthSyncEnabled(false)
                stepSyncScheduler?.cancelAllCheckpoints()
            }
            _uiState.update {
                it.copy(
                    healthConnectAvailability = availability,
                    healthStepPermissionGranted = hasStepPerm,
                    healthBackgroundPermissionGranted = hasBgPerm,
                    hasActiveStepsHabit = hasStepsHabit
                )
            }
        }
    }

    fun getRequiredHealthPermissions(): Set<String> {
        return healthConnectStepClient?.getRequiredPermissions()
            ?: setOf(AndroidHealthConnectStepClient.STEP_READ_PERMISSION)
    }

    fun onHealthPermissionsResult(grantedPermissions: Set<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            val client = healthConnectStepClient
            val hasStepPerm = client?.hasStepPermission()
                ?: (AndroidHealthConnectStepClient.STEP_READ_PERMISSION in grantedPermissions)
            val hasBgPerm = client?.hasBackgroundReadPermission() ?: false

            if (hasStepPerm) {
                userPreferences.updateHealthSyncEnabled(true)
                stepSyncScheduler?.scheduleAllCheckpoints()
                _uiState.update {
                    it.copy(
                        healthStepPermissionGranted = true,
                        healthBackgroundPermissionGranted = hasBgPerm,
                        healthSyncEnabled = true
                    )
                }
                syncStepsNow()
            } else {
                userPreferences.updateHealthSyncEnabled(false)
                stepSyncScheduler?.cancelAllCheckpoints()
                _uiState.update {
                    it.copy(
                        healthStepPermissionGranted = false,
                        healthBackgroundPermissionGranted = false,
                        healthSyncEnabled = false,
                        errorMessage = "Health Connect step-reading permission is required to sync steps."
                    )
                }
            }
        }
    }

    fun disconnectHealthSync() {
        viewModelScope.launch(Dispatchers.IO) {
            userPreferences.updateHealthSyncEnabled(false)
            stepSyncScheduler?.cancelAllCheckpoints()
            _uiState.update {
                it.copy(
                    healthSyncEnabled = false,
                    exportSuccessMessage = "Automatic step sync disabled."
                )
            }
        }
    }

    fun syncStepsNow() {
        val coordinator = stepSyncCoordinator ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isSyncingSteps = true) }
            val outcome = coordinator.syncTodayAndYesterday()
            val hasStepsHabit = coordinator.findStepsHabit() != null
            val message = when (outcome) {
                is StepSyncOutcome.Synced -> "Synced ${outcome.steps} steps for ${outcome.date}."
                is StepSyncOutcome.SkippedManualOverride -> "Manual step entry (${outcome.preservedValue.toLong()}) preserved for ${outcome.date}."
                is StepSyncOutcome.NoStepsData -> "No step records found in Health Connect for ${outcome.date}."
                is StepSyncOutcome.NoStepsHabit -> "No active quantitative Steps habit found."
                is StepSyncOutcome.PermissionDenied -> "Step permission not granted in Health Connect."
                is StepSyncOutcome.BackgroundPermissionDenied -> "Background read permission not granted."
                is StepSyncOutcome.Unavailable -> "Health Connect is unavailable on this device."
                is StepSyncOutcome.Failed -> outcome.message
                StepSyncOutcome.SkippedFutureDate, StepSyncOutcome.SkippedPreStartDate -> null
            }
            val isError = outcome is StepSyncOutcome.PermissionDenied ||
                outcome is StepSyncOutcome.Unavailable ||
                outcome is StepSyncOutcome.Failed ||
                outcome is StepSyncOutcome.NoStepsHabit
            _uiState.update {
                it.copy(
                    isSyncingSteps = false,
                    hasActiveStepsHabit = hasStepsHabit,
                    exportSuccessMessage = if (!isError) message else null,
                    errorMessage = if (isError) message else null
                )
            }
        }
    }

    fun refreshStorageUsage() {
        val context = appContext ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val usage = StorageCalculator.calculateStorageUsage(context)
            _uiState.update { it.copy(storageUsage = usage) }
        }
    }

    private fun loadHabitsForExport() {
        val repo = habitRepository ?: return
        viewModelScope.launch {
            val habitEntities = repo.observeAllHabits().first()
            val habits = habitEntities.map { it.toDomain() }
            _uiState.update {
                it.copy(
                    allHabits = habits,
                    selectedHabitIds = habits.map { h -> h.id }.toSet()
                )
            }
        }
    }

    fun openExportDialog(preselectedHabitId: String? = null) {
        val habits = _uiState.value.allHabits
        val initialSelected = if (preselectedHabitId != null) {
            setOf(preselectedHabitId)
        } else {
            habits.map { it.id }.toSet()
        }
        _uiState.update {
            it.copy(
                isExportDialogOpen = true,
                selectedHabitIds = initialSelected,
                exportStartDate = null,
                exportEndDate = null,
                exportFormat = ExportFormat.CSV
            )
        }
    }

    fun dismissExportDialog() {
        _uiState.update { it.copy(isExportDialogOpen = false) }
    }

    fun toggleHabitSelection(habitId: String) {
        val current = _uiState.value.selectedHabitIds
        val next = if (current.contains(habitId)) current - habitId else current + habitId
        _uiState.update { it.copy(selectedHabitIds = next) }
    }

    fun selectAllHabits(selectAll: Boolean) {
        val next = if (selectAll) _uiState.value.allHabits.map { it.id }.toSet() else emptySet()
        _uiState.update { it.copy(selectedHabitIds = next) }
    }

    fun updateExportFormat(format: ExportFormat) {
        _uiState.update { it.copy(exportFormat = format) }
    }

    fun updateExportDateRange(startDate: LocalDate?, endDate: LocalDate?) {
        _uiState.update { it.copy(exportStartDate = startDate, exportEndDate = endDate) }
    }

    fun executeHabitExport(uri: Uri, context: Context) {
        val state = _uiState.value
        val habitRepo = habitRepository ?: return
        val recordRepo = habitRecordRepository ?: return
        val catRepo = categoryRepository

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isExporting = true, isExportDialogOpen = false) }
            try {
                val habits = habitRepo.observeAllHabits().first().map { it.toDomain() }
                val selectedHabits = habits.filter { state.selectedHabitIds.contains(it.id) }
                val recordsEntities = recordRepo.getRecordsForHabits(selectedHabits.map { it.id })
                val recordsByHabit = recordsEntities.map { it.toDomain() }.groupBy { it.habitId }

                val categories = catRepo?.getAllCategories() ?: emptyList()
                val catMap = categories.associate { it.id to it.name }

                val filter = ExportFilter(
                    habitIds = state.selectedHabitIds,
                    startDate = state.exportStartDate,
                    endDate = state.exportEndDate,
                    format = state.exportFormat
                )

                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    when (state.exportFormat) {
                        ExportFormat.CSV -> HabitDataExporter.exportToCsv(
                            habits = selectedHabits,
                            recordsByHabit = recordsByHabit,
                            categoryNames = catMap,
                            filter = filter,
                            outputStream = stream
                        )
                        ExportFormat.JSON -> HabitDataExporter.exportToJson(
                            habits = selectedHabits,
                            recordsByHabit = recordsByHabit,
                            categoryNames = catMap,
                            filter = filter,
                            outputStream = stream
                        )
                    }
                }

                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportSuccessMessage = "Exported ${selectedHabits.size} habits in ${state.exportFormat.name} successfully."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = "Export failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun toggleAppLock(enabled: Boolean) {
        if (enabled) {
            val isSecure = biometricAuthManager?.isDeviceSecure() ?: true
            if (!isSecure) {
                _uiState.update {
                    it.copy(errorMessage = "A screen lock (PIN, pattern, or biometric) must be configured in device settings to enable App Lock.")
                }
                return
            }
        }
        _uiState.update { it.copy(appLockEnabled = enabled) }
        viewModelScope.launch {
            userPreferences.updateAppLockEnabled(enabled)
            appContext?.let { com.habit1.app.platform.widget.EventsWidgetProvider.refresh(it) }
            if (!enabled) {
                appLockManager?.unlock()
            }
        }
    }

    fun updateAppLockTimeout(timeout: AppLockTimeout) {
        _uiState.update { it.copy(appLockTimeout = timeout) }
        viewModelScope.launch {
            userPreferences.updateAppLockTimeout(timeout.name)
        }
    }

    fun toggleEveningDigest(enabled: Boolean) {
        val currentTime = _uiState.value.eveningDigestTime
        _uiState.update { it.copy(eveningDigestEnabled = enabled) }
        viewModelScope.launch {
            userPreferences.updateEveningDigestSettings(enabled, currentTime)
            if (eveningDigestScheduler != null) {
                if (enabled) {
                    val time = try { LocalTime.parse(currentTime) } catch (_: Exception) { LocalTime.of(21, 0) }
                    eveningDigestScheduler.scheduleDigest(time)
                } else {
                    eveningDigestScheduler.cancelDigest()
                }
            }
        }
    }

    fun updateEveningDigestTime(time: LocalTime) {
        val timeStr = DateTimeUtils.formatTime(time)
        val enabled = _uiState.value.eveningDigestEnabled
        _uiState.update { it.copy(eveningDigestTime = timeStr) }
        viewModelScope.launch {
            userPreferences.updateEveningDigestSettings(enabled, timeStr)
            if (enabled && eveningDigestScheduler != null) {
                eveningDigestScheduler.scheduleDigest(time)
            }
        }
    }

    fun selectThemeMode(mode: String) {
        _uiState.update { it.copy(themeMode = mode) }
        viewModelScope.launch {
            userPreferences.updateThemeMode(mode)
        }
    }

    fun exportBackup(uri: Uri, passphrase: String? = null) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExporting = true,
                    showEncryptPassphraseDialog = false,
                    pendingExportUriForEncryption = null,
                    errorMessage = null,
                    exportSuccessMessage = null
                )
            }
            val result = backupRepository.exportBackup(uri, passphrase)
            result.onSuccess { summary ->
                val encLabel = if (!passphrase.isNullOrBlank()) " (AES-256 encrypted)" else ""
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportSuccessMessage = "Backup exported$encLabel (${summary.habitsCount} habits, ${summary.recordsCount} records, ${summary.goalsCount} goals)."
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = error.message ?: "Failed to export backup."
                    )
                }
            }
        }
    }

    fun requestExportPassphraseOrPlain(uri: Uri) {
        _uiState.update {
            it.copy(
                showEncryptPassphraseDialog = true,
                pendingExportUriForEncryption = uri
            )
        }
    }

    fun dismissEncryptPassphraseDialog() {
        _uiState.update {
            it.copy(
                showEncryptPassphraseDialog = false,
                pendingExportUriForEncryption = null
            )
        }
    }

    fun onBackupFileSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspecting = true,
                    errorMessage = null
                )
            }
            if (backupRepository.isEncryptedBackup(uri)) {
                _uiState.update {
                    it.copy(
                        isInspecting = false,
                        pendingEncryptedRestoreUri = uri
                    )
                }
                return@launch
            }
            inspectBackupWithPassphrase(uri, null)
        }
    }

    fun inspectBackupWithPassphrase(uri: Uri, passphrase: String?) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspecting = true,
                    pendingEncryptedRestoreUri = null,
                    errorMessage = null
                )
            }
            val result = backupRepository.inspectBackup(uri, passphrase)
            result.onSuccess { preview ->
                _uiState.update {
                    it.copy(
                        isInspecting = false,
                        previewInfo = preview,
                        pendingRestoreUri = uri
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isInspecting = false,
                        errorMessage = error.message ?: "Invalid or unreadable backup file."
                    )
                }
            }
        }
    }

    fun dismissEncryptedRestoreDialog() {
        _uiState.update { it.copy(pendingEncryptedRestoreUri = null) }
    }

    fun onAutoBackupFolderSelected(treeUri: Uri) {
        viewModelScope.launch {
            userPreferences.updateAutoBackupSettings(enabled = true, treeUri = treeUri.toString())
            autoBackupScheduler?.scheduleWeeklyBackup()
            _uiState.update {
                it.copy(exportSuccessMessage = "Weekly local auto-backup enabled.")
            }
        }
    }

    fun disableAutoBackup() {
        viewModelScope.launch {
            userPreferences.updateAutoBackupSettings(enabled = false, treeUri = null)
            autoBackupScheduler?.cancelWeeklyBackup()
            _uiState.update {
                it.copy(exportSuccessMessage = "Weekly auto-backup disabled.")
            }
        }
    }

    fun confirmRestore(mode: RestoreMode) {
        val uri = _uiState.value.pendingRestoreUri ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRestoring = true,
                    previewInfo = null,
                    pendingRestoreUri = null,
                    errorMessage = null
                )
            }
            val result = backupRepository.restoreBackup(uri, mode)
            result.onSuccess { summary ->
                appContext?.let { com.habit1.app.platform.widget.EventsWidgetProvider.refresh(it) }
                val modeDesc = if (mode == RestoreMode.ReplaceAll) "replaced" else "merged"
                _uiState.update {
                    it.copy(
                        isRestoring = false,
                        restoreSuccessMessage = "Data $modeDesc successfully (${summary.habitsRestored} habits, ${summary.recordsRestored} records, ${summary.goalsRestored} goals)."
                    )
                }
                refreshStorageUsage()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isRestoring = false,
                        errorMessage = error.message ?: "Restore failed. Your data has not been modified."
                    )
                }
            }
        }
    }

    fun dismissPreviewDialog() {
        _uiState.update {
            it.copy(
                previewInfo = null,
                pendingRestoreUri = null
            )
        }
    }

    fun updateAccentColorHex(hex: String) {
        viewModelScope.launch { userPreferences.updateAccentColorHex(hex) }
    }

    fun updatePrecisionDotMatrix(enabled: Boolean) {
        viewModelScope.launch { userPreferences.updatePrecisionDotMatrix(enabled) }
    }

    fun updateLeetCodeConfig(enabled: Boolean, username: String, autoComplete: Boolean) {
        viewModelScope.launch {
            userPreferences.updateLeetCodeConfig(enabled, username, autoComplete)
            if (enabled) {
                if (leetCodeSyncCoordinator?.findLeetCodeHabit() == null && habitRepository != null) {
                    val now = System.currentTimeMillis()
                    val todayStr = DateTimeUtils.formatDate(DateTimeUtils.today())
                    habitRepository.createHabit(
                        com.habit1.app.data.local.db.entity.HabitEntity(
                            id = java.util.UUID.randomUUID().toString(),
                            name = "LeetCode POTD",
                            description = "Solve today's LeetCode Problem of the Day",
                            measurementType = "BOOLEAN",
                            targetValue = 1.0,
                            colorHex = "#FFA116",
                            scheduleType = "DAILY",
                            scheduleConfig = "{}",
                            displayOrder = 0,
                            createdAt = now,
                            updatedAt = now,
                            startDate = todayStr,
                            routineSlot = "ANYTIME"
                        )
                    )
                }
                leetCodeSyncScheduler?.ensureScheduled(userPreferences.userPreferencesFlow.first().leetcodeLastCheckEpochMillis)
            } else {
                leetCodeSyncScheduler?.cancel()
            }
        }
    }

    fun verifyLeetCodeNow() {
        val coordinator = leetCodeSyncCoordinator ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingLeetCode = true, errorMessage = null) }
            val outcome = coordinator.syncToday(force = true)
            _uiState.update { state ->
                when (outcome) {
                    is com.habit1.app.domain.leetcode.LeetCodeSyncOutcome.Solved -> state.copy(
                        isSyncingLeetCode = false,
                        exportSuccessMessage = "POTD solved: ${outcome.title} (${outcome.difficulty})" +
                            if (outcome.autoMarkedHabit) " • Habit marked Done" else ""
                    )
                    is com.habit1.app.domain.leetcode.LeetCodeSyncOutcome.Pending -> state.copy(
                        isSyncingLeetCode = false,
                        exportSuccessMessage = "Today's POTD: ${outcome.title} (${outcome.difficulty}) • Not solved yet"
                    )
                    is com.habit1.app.domain.leetcode.LeetCodeSyncOutcome.SkippedAlreadyDone -> state.copy(
                        isSyncingLeetCode = false,
                        exportSuccessMessage = "${outcome.habitName} already marked Done today."
                    )
                    is com.habit1.app.domain.leetcode.LeetCodeSyncOutcome.Failed -> state.copy(
                        isSyncingLeetCode = false,
                        errorMessage = "LeetCode check failed: ${outcome.message}"
                    )
                    com.habit1.app.domain.leetcode.LeetCodeSyncOutcome.Disabled -> state.copy(isSyncingLeetCode = false)
                }
            }
        }
    }

    fun clearNetworkAuditLog() {
        viewModelScope.launch { userPreferences.updateNetworkAuditLogJson("[]") }
    }

    fun dismissMessage() {
        _uiState.update {
            it.copy(
                exportSuccessMessage = null,
                restoreSuccessMessage = null,
                errorMessage = null
            )
        }
    }

    class Factory(
        private val backupRepository: BackupRepository,
        private val userPreferences: UserPreferencesDataStore,
        private val habitRepository: HabitRepository? = null,
        private val habitRecordRepository: HabitRecordRepository? = null,
        private val categoryRepository: CategoryRepository? = null,
        private val eveningDigestScheduler: EveningDigestScheduler? = null,
        private val biometricAuthManager: BiometricAuthManager? = null,
        private val appLockManager: AppLockManager? = null,
        private val appContext: Context? = null,
        private val healthConnectStepClient: HealthConnectStepClient? = null,
        private val stepSyncScheduler: StepSyncScheduler? = null,
        private val stepSyncCoordinator: StepSyncCoordinator? = null,
        private val autoBackupScheduler: com.habit1.app.platform.reminder.AutoBackupScheduler? = null,
        private val leetCodeSyncCoordinator: com.habit1.app.domain.leetcode.LeetCodeSyncCoordinator? = null,
        private val leetCodeSyncScheduler: com.habit1.app.platform.network.LeetCodeSyncScheduler? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                backupRepository = backupRepository,
                userPreferences = userPreferences,
                habitRepository = habitRepository,
                habitRecordRepository = habitRecordRepository,
                categoryRepository = categoryRepository,
                eveningDigestScheduler = eveningDigestScheduler,
                biometricAuthManager = biometricAuthManager,
                appLockManager = appLockManager,
                appContext = appContext,
                healthConnectStepClient = healthConnectStepClient,
                stepSyncScheduler = stepSyncScheduler,
                stepSyncCoordinator = stepSyncCoordinator,
                autoBackupScheduler = autoBackupScheduler,
                leetCodeSyncCoordinator = leetCodeSyncCoordinator,
                leetCodeSyncScheduler = leetCodeSyncScheduler
            ) as T
        }
    }
}
