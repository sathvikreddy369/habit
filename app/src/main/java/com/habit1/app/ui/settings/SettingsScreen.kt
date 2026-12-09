package com.habit1.app.ui.settings

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habit1.app.data.backup.BackupPreviewInfo
import com.habit1.app.data.backup.RestoreMode
import com.habit1.app.domain.model.AppLockTimeout
import com.habit1.app.platform.health.HealthConnectAvailability
import com.habit1.app.ui.components.DataExportDialog
import com.habit1.app.ui.theme.PrecisionAccents
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class SettingsPage(val title: String, val eyebrow: String) {
    HUB("Settings", "SYSTEM // CONTROL"),
    APPEARANCE("Appearance & Accent", "01 // DISPLAY"),
    SOURCES("Connected Sources", "02 // INTEGRATIONS"),
    REMINDERS("Reminders & Nudges", "03 // NOTIFICATIONS"),
    SECURITY("Privacy & App Lock", "04 // SECURITY"),
    DATA("Backup, Export & Storage", "05 // DATA")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToCustomReminders: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentPage by remember { mutableStateOf(SettingsPage.HUB) }

    BackHandler(enabled = currentPage != SettingsPage.HUB) {
        currentPage = SettingsPage.HUB
    }

    LaunchedEffect(uiState.exportSuccessMessage) {
        uiState.exportSuccessMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }
    LaunchedEffect(uiState.restoreSuccessMessage) {
        uiState.restoreSuccessMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }

    val context = LocalContext.current
    val isNotificationPermissionGranted = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    } else {
        androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    val alarmManager = remember {
        context.getSystemService(android.content.Context.ALARM_SERVICE) as? android.app.AlarmManager
    }
    val isExactAlarmPermitted = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        alarmManager?.canScheduleExactAlarms() ?: true
    } else {
        true
    }

    var showDigestTimePicker by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val healthPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { grantedPermissions ->
        viewModel.onHealthPermissionsResult(grantedPermissions)
    }

    val appVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "3.0"
        }.getOrDefault("3.0")
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let { viewModel.requestExportPassphraseOrPlain(it) }
    }

    val autoBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        treeUri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.onAutoBackupFolderSelected(it)
        }
    }

    val habitExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(uiState.exportFormat.mimeType)
    ) { uri: Uri? ->
        uri?.let { viewModel.executeHabitExport(it, context) }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.onBackupFileSelected(it)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = currentPage.eyebrow,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = currentPage.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (currentPage != SettingsPage.HUB) {
                                currentPage = SettingsPage.HUB
                            } else {
                                onNavigateBack()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (currentPage) {
                    SettingsPage.HUB -> {
                        SettingsHubContent(
                            uiState = uiState,
                            appVersion = appVersion,
                            onOpenPage = { currentPage = it },
                            onOpenCustomReminders = onNavigateToCustomReminders,
                            onSyncAllNow = {
                                if (uiState.healthSyncEnabled) viewModel.syncStepsNow()
                                if (uiState.leetcodeSyncEnabled) viewModel.verifyLeetCodeNow()
                            }
                        )
                    }

                    SettingsPage.APPEARANCE -> {
                        AppearanceSubScreen(
                            uiState = uiState,
                            onSelectTheme = viewModel::selectThemeMode,
                            onSelectAccent = viewModel::updateAccentColorHex,
                            onToggleDotMatrix = viewModel::updatePrecisionDotMatrix
                        )
                    }

                    SettingsPage.SOURCES -> {
                        ConnectedSourcesSubScreen(
                            uiState = uiState,
                            onConnectHealth = {
                                healthPermissionLauncher.launch(viewModel.getRequiredHealthPermissions())
                            },
                            onSyncStepsNow = viewModel::syncStepsNow,
                            onDisconnectHealth = viewModel::disconnectHealthSync,
                            onOpenHealthSettings = {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent("android.health.connect.action.HEALTH_HOME_SETTINGS")
                                    )
                                }
                            },
                            onSaveLeetCode = viewModel::updateLeetCodeConfig,
                            onVerifyLeetCodeNow = viewModel::verifyLeetCodeNow,
                            onClearAuditLog = viewModel::clearNetworkAuditLog
                        )
                    }

                    SettingsPage.REMINDERS -> {
                        RemindersSubScreen(
                            uiState = uiState,
                            isNotificationPermissionGranted = isNotificationPermissionGranted,
                            isExactAlarmPermitted = isExactAlarmPermitted,
                            onRequestNotificationPermission = {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onOpenCustomReminders = onNavigateToCustomReminders,
                            onToggleDigest = viewModel::toggleEveningDigest,
                            onPickDigestTime = { showDigestTimePicker = true }
                        )
                    }

                    SettingsPage.SECURITY -> {
                        SecuritySubScreen(
                            uiState = uiState,
                            onToggleAppLock = viewModel::toggleAppLock,
                            onSelectTimeout = viewModel::updateAppLockTimeout
                        )
                    }

                    SettingsPage.DATA -> {
                        DataBackupSubScreen(
                            uiState = uiState,
                            onOpenExportDialog = viewModel::openExportDialog,
                            onBackupNow = { exportLauncher.launch("habit1_backup_${LocalDate.now()}.json") },
                            onRestoreBackup = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            onSelectAutoBackupFolder = { autoBackupFolderLauncher.launch(null) },
                            onDisableAutoBackup = viewModel::disableAutoBackup,
                            onRefreshStorage = viewModel::refreshStorageUsage
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }

            if (uiState.isExporting || uiState.isInspecting || uiState.isRestoring) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Card(elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)) {
                        Row(
                            modifier = Modifier.padding(24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(
                                text = when {
                                    uiState.isExporting -> "Exporting data..."
                                    uiState.isInspecting -> "Validating backup..."
                                    else -> "Restoring database..."
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDigestTimePicker) {
        DigestTimePickerDialog(
            initialTime = uiState.eveningDigestTime,
            onDismiss = { showDigestTimePicker = false },
            onConfirm = { newTime ->
                viewModel.updateEveningDigestTime(java.time.LocalTime.parse(newTime))
                showDigestTimePicker = false
            }
        )
    }

    if (uiState.isExportDialogOpen) {
        DataExportDialog(
            allHabits = uiState.allHabits,
            selectedHabitIds = uiState.selectedHabitIds,
            exportFormat = uiState.exportFormat,
            onToggleHabit = { viewModel.toggleHabitSelection(it) },
            onSelectAllHabits = { viewModel.selectAllHabits(it) },
            onFormatChange = { viewModel.updateExportFormat(it) },
            onDateRangeChange = { start, end -> viewModel.updateExportDateRange(start, end) },
            onConfirmExport = {
                habitExportLauncher.launch("habit1_export_${LocalDate.now()}.${uiState.exportFormat.extension}")
            },
            onDismiss = { viewModel.dismissExportDialog() }
        )
    }

    uiState.previewInfo?.let { preview ->
        RestorePreviewDialog(
            preview = preview,
            onDismiss = { viewModel.dismissPreviewDialog() },
            onConfirm = { mode -> viewModel.confirmRestore(mode) }
        )
    }

    if (uiState.showEncryptPassphraseDialog && uiState.pendingExportUriForEncryption != null) {
        PassphraseDialog(
            title = "Protect Backup (Optional)",
            subtitle = "Enter a passphrase to encrypt with AES-256-GCM, or leave blank for unencrypted JSON.",
            confirmLabel = "Create Backup",
            allowBlank = true,
            onConfirm = { pass ->
                val uri = uiState.pendingExportUriForEncryption!!
                viewModel.dismissEncryptPassphraseDialog()
                viewModel.exportBackup(uri, pass.takeIf { it.isNotBlank() })
            },
            onDismiss = { viewModel.dismissEncryptPassphraseDialog() }
        )
    }

    uiState.pendingEncryptedRestoreUri?.let { uri ->
        PassphraseDialog(
            title = "Encrypted Backup",
            subtitle = "Enter the passphrase used when this backup was created.",
            confirmLabel = "Unlock & Inspect",
            allowBlank = false,
            onConfirm = { pass -> viewModel.inspectBackupWithPassphrase(uri, pass) },
            onDismiss = { viewModel.dismissEncryptedRestoreDialog() }
        )
    }
}

@Composable
private fun SettingsHubContent(
    uiState: SettingsUiState,
    appVersion: String,
    onOpenPage: (SettingsPage) -> Unit,
    onOpenCustomReminders: () -> Unit,
    onSyncAllNow: () -> Unit
) {
    // System Pulse Hero
    PrecisionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Habit1 Precision v$appVersion",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${uiState.themeMode} • ${if (uiState.autoBackupEnabled) "Auto-Backup ON" else "Local-First"}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val activeSources = (if (uiState.healthSyncEnabled) 1 else 0) + (if (uiState.leetcodeSyncEnabled) 1 else 0)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Text(
                    text = if (activeSources > 0) "$activeSources SYNCED" else "OFFLINE",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 12.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PulseMetric(
                value = uiState.storageUsage?.totalFormatted ?: "--",
                label = "LOCAL DATA",
                modifier = Modifier.weight(1f)
            )
            PulseMetric(
                value = "${uiState.allHabits.size}",
                label = "HABITS",
                modifier = Modifier.weight(1f)
            )
            PulseMetric(
                value = if (uiState.appLockEnabled) "LOCKED" else "OPEN",
                label = "SECURITY",
                modifier = Modifier.weight(1f)
            )
        }
    }

    // 2-Column Bento Category Hub
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HubCategoryTile(
            index = "01",
            icon = Icons.Default.Palette,
            title = "Appearance",
            subtitle = "${uiState.themeMode} • Dot-Matrix",
            onClick = { onOpenPage(SettingsPage.APPEARANCE) },
            modifier = Modifier.weight(1f)
        )
        HubCategoryTile(
            index = "02",
            icon = Icons.Default.Sync,
            title = "Sources",
            subtitle = buildString {
                append(if (uiState.healthSyncEnabled) "Health ON" else "Health OFF")
                append(" • ")
                append(if (uiState.leetcodeSyncEnabled) "LC 9PM" else "LC OFF")
            },
            onClick = { onOpenPage(SettingsPage.SOURCES) },
            modifier = Modifier.weight(1f)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HubCategoryTile(
            index = "03",
            icon = Icons.Default.NotificationsActive,
            title = "Reminders",
            subtitle = "Custom nudges & digest",
            onClick = { onOpenPage(SettingsPage.REMINDERS) },
            modifier = Modifier.weight(1f)
        )
        HubCategoryTile(
            index = "04",
            icon = Icons.Default.Lock,
            title = "Privacy & Lock",
            subtitle = if (uiState.appLockEnabled) "Biometric ON" else "Lock OFF",
            onClick = { onOpenPage(SettingsPage.SECURITY) },
            modifier = Modifier.weight(1f)
        )
    }

    // Full-width Tile 05: Data & Backup
    Surface(
        onClick = { onOpenPage(SettingsPage.DATA) },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "05 // DATA & PORTABILITY",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Backup, Restore & CSV/JSON Export",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "AES-256-GCM encrypted backups, weekly auto-backup & storage breakdown",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }

    // Quick Action Strip: Custom Nudges & Sync Now
    PrecisionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Standalone Reminders",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Hourly, specific hours, or time nudges without creating a habit",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onOpenCustomReminders) {
                Text("Manage")
            }
        }
        if (uiState.healthSyncEnabled || uiState.leetcodeSyncEnabled) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Run active sync checks now",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onSyncAllNow) {
                    Text("Sync Now")
                }
            }
        }
    }
}

@Composable
private fun PulseMetric(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HubCategoryTile(
    index: String,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = index,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceSubScreen(
    uiState: SettingsUiState,
    onSelectTheme: (String) -> Unit,
    onSelectAccent: (String) -> Unit,
    onToggleDotMatrix: (Boolean) -> Unit
) {
    PrecisionCard {
        Text("Theme Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            text = "Follows system light/dark, or locks to Light, Dark, or pure #000000 AMOLED Black.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "SYSTEM" to "System",
                "LIGHT" to "Light",
                "DARK" to "Dark",
                "AMOLED" to "AMOLED Black"
            ).forEach { (mode, label) ->
                FilterChip(
                    selected = uiState.themeMode == mode,
                    onClick = { onSelectTheme(mode) },
                    label = { Text(label) }
                )
            }
        }
    }

    PrecisionCard {
        Text("Precision Accent", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            text = "High-contrast accent applied across Light, Dark, and AMOLED surfaces.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrecisionAccents.presets.forEach { (hex, label) ->
                val color = Color(android.graphics.Color.parseColor(hex))
                val selected = uiState.accentColorHex.equals(hex, ignoreCase = true)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onSelectAccent(hex) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = label,
                                tint = if (hex == "#FFFFFF") Color.Black else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = label.substringBefore(" "),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }

    PrecisionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Dot-Matrix & Segmented Bars", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Display precision dot-matrix momentum & segmented progress bars on Today.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = uiState.precisionDotMatrix, onCheckedChange = onToggleDotMatrix)
        }
    }
}

@Composable
private fun ConnectedSourcesSubScreen(
    uiState: SettingsUiState,
    onConnectHealth: () -> Unit,
    onSyncStepsNow: () -> Unit,
    onDisconnectHealth: () -> Unit,
    onOpenHealthSettings: () -> Unit,
    onSaveLeetCode: (Boolean, String, Boolean) -> Unit,
    onVerifyLeetCodeNow: () -> Unit,
    onClearAuditLog: () -> Unit
) {
    // 1. Samsung Health / Health Connect
    PrecisionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Samsung Health (Health Connect)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (uiState.healthSyncEnabled) {
                        "Connected • Auto-sync at 9:00 PM, 10:30 PM & 12:05 AM (Steps, Sleep, Workouts)"
                    } else {
                        "Offline • Tap Connect to sync Steps, Sleep & Workouts"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        uiState.healthSyncLastTimestamp?.let { ts ->
            val fmt = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Last check ($fmt): ${uiState.healthSyncLastStatus ?: "--"}" +
                    (uiState.healthSyncLastSteps?.let { " • $it steps" } ?: ""),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!uiState.healthSyncEnabled || !uiState.healthStepPermissionGranted) {
                Button(onClick = onConnectHealth, enabled = uiState.healthConnectAvailability == HealthConnectAvailability.AVAILABLE) {
                    Text("Connect")
                }
            } else {
                Button(onClick = onSyncStepsNow, enabled = !uiState.isSyncingSteps) {
                    Text(if (uiState.isSyncingSteps) "Syncing..." else "Sync Now")
                }
                OutlinedButton(onClick = onDisconnectHealth) { Text("Disconnect") }
            }
            TextButton(onClick = onOpenHealthSettings) { Text("Permissions") }
        }
    }

    // 2. LeetCode POTD Sync (Opt-in Network)
    var lcEnabled by remember(uiState.leetcodeSyncEnabled) { mutableStateOf(uiState.leetcodeSyncEnabled) }
    var lcUsername by remember(uiState.leetcodeUsername) { mutableStateOf(uiState.leetcodeUsername) }
    var lcAutoMark by remember(uiState.leetcodeAutoComplete) { mutableStateOf(uiState.leetcodeAutoComplete) }

    PrecisionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("LeetCode POTD (9:00 PM)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Single daily ~7 KB check (<0.1% battery). Skipped if already Done.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = lcEnabled,
                onCheckedChange = {
                    lcEnabled = it
                    onSaveLeetCode(it, lcUsername, lcAutoMark)
                }
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = lcUsername,
            onValueChange = { lcUsername = it },
            label = { Text("Public LeetCode Username") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Auto-mark LeetCode habit Done if solved", style = MaterialTheme.typography.bodySmall)
            Switch(
                checked = lcAutoMark,
                onCheckedChange = {
                    lcAutoMark = it
                    onSaveLeetCode(lcEnabled, lcUsername, it)
                }
            )
        }
        uiState.leetcodeLastPotdTitle?.let { potd ->
            Spacer(Modifier.height(6.dp))
            Text(
                text = "POTD: $potd (${uiState.leetcodeLastPotdDifficulty ?: ""}) • ${if (uiState.leetcodeLastPotdSolved) "SOLVED" else "PENDING"}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = if (uiState.leetcodeLastPotdSolved) Color(0xFF00C853) else MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onSaveLeetCode(lcEnabled, lcUsername, lcAutoMark) }) {
                Text("Save")
            }
            Button(
                onClick = {
                    onSaveLeetCode(lcEnabled, lcUsername, lcAutoMark)
                    onVerifyLeetCodeNow()
                },
                enabled = !uiState.isSyncingLeetCode
            ) {
                Text(if (uiState.isSyncingLeetCode) "Checking..." else "Check Now")
            }
        }
    }

    // 3. Transparent Network Audit Log
    PrecisionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Network Audit Log", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            if (uiState.networkAuditEntries.isNotEmpty()) {
                TextButton(onClick = onClearAuditLog) { Text("Clear") }
            }
        }
        if (uiState.networkAuditEntries.isEmpty()) {
            Text(
                text = "No network requests have been made.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            uiState.networkAuditEntries.take(8).forEach { entry ->
                val timeStr = Instant.ofEpochMilli(entry.timestampMillis).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("MMM d HH:mm"))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$timeStr • ${entry.detail}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = entry.status,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun RemindersSubScreen(
    uiState: SettingsUiState,
    isNotificationPermissionGranted: Boolean,
    isExactAlarmPermitted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenCustomReminders: () -> Unit,
    onToggleDigest: (Boolean) -> Unit,
    onPickDigestTime: () -> Unit
) {
    PrecisionCard {
        Text("Standalone Custom Reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            text = "Create flexible nudges (e.g. \"Eat a fruit at 5 PM\", \"Every 1 hour\", \"Specific hours\") without adding a habit or goal.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Button(onClick = onOpenCustomReminders, modifier = Modifier.fillMaxWidth()) {
            Text("Open Custom Reminders")
        }
    }

    PrecisionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Notification Permission", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (isNotificationPermissionGranted) "Allowed • Alarms: ${if (isExactAlarmPermitted) "Exact" else "Inexact"}" else "Disabled",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isNotificationPermissionGranted) {
                OutlinedButton(onClick = onRequestNotificationPermission) { Text("Allow") }
            } else {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Evening Digest", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Daily summary at ${uiState.eveningDigestTime}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = uiState.eveningDigestEnabled, onCheckedChange = onToggleDigest)
        }
        if (uiState.eveningDigestEnabled) {
            TextButton(onClick = onPickDigestTime) {
                Text("Change Digest Time (${uiState.eveningDigestTime})")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecuritySubScreen(
    uiState: SettingsUiState,
    onToggleAppLock: (Boolean) -> Unit,
    onSelectTimeout: (AppLockTimeout) -> Unit
) {
    PrecisionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("App Lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (uiState.isDeviceSecure) "Require biometric or device PIN to open Habit1." else "Set a device PIN/biometric first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = uiState.appLockEnabled,
                enabled = uiState.isDeviceSecure,
                onCheckedChange = onToggleAppLock
            )
        }
        if (uiState.appLockEnabled) {
            Spacer(Modifier.height(10.dp))
            Text("Lock Timeout", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLockTimeout.entries.forEach { timeout ->
                    FilterChip(
                        selected = uiState.appLockTimeout == timeout,
                        onClick = { onSelectTimeout(timeout) },
                        label = { Text(timeout.label) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DataBackupSubScreen(
    uiState: SettingsUiState,
    onOpenExportDialog: () -> Unit,
    onBackupNow: () -> Unit,
    onRestoreBackup: () -> Unit,
    onSelectAutoBackupFolder: () -> Unit,
    onDisableAutoBackup: () -> Unit,
    onRefreshStorage: () -> Unit
) {
    PrecisionCard {
        Text("Portability & Backup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onOpenExportDialog, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export")
            }
            Button(onClick = onBackupNow, modifier = Modifier.weight(1f)) {
                Text("Backup")
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onRestoreBackup, modifier = Modifier.fillMaxWidth()) {
            Text("Restore Backup File")
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Weekly Auto-Backup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (uiState.autoBackupEnabled) "Enabled • Keeps last 5 backups locally" else "Select a folder for weekly local backups",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = uiState.autoBackupEnabled,
                onCheckedChange = { checked ->
                    if (checked) onSelectAutoBackupFolder() else onDisableAutoBackup()
                }
            )
        }
    }

    PrecisionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Local Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = onRefreshStorage) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Storage")
            }
        }
        StorageMetricRow("Database (SQLite + WAL)", "Habits, records, goals", uiState.storageUsage?.databaseFormatted ?: "--")
        Spacer(Modifier.height(6.dp))
        StorageMetricRow("Preferences & Config", "DataStore settings", uiState.storageUsage?.preferencesFormatted ?: "--")
        Spacer(Modifier.height(6.dp))
        StorageMetricRow("Cache", "Temporary execution files", uiState.storageUsage?.cacheFormatted ?: "--")
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Total App Data", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = uiState.storageUsage?.totalFormatted ?: "--",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun PrecisionCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun StorageMetricRow(label: String, subtext: String, sizeString: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtext, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            text = sizeString,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun DigestTimePickerDialog(
    initialTime: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var hour by remember { mutableStateOf(initialTime.substringBefore(":").toIntOrNull() ?: 21) }
    var minute by remember { mutableStateOf(initialTime.substringAfter(":").toIntOrNull() ?: 0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Evening Digest Time") },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { hour = (hour + 23) % 24 }) { Text("-1h") }
                Text(
                    text = "%02d:%02d".format(hour, minute),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { hour = (hour + 1) % 24 }) { Text("+1h") }
                TextButton(onClick = { minute = (minute + 15) % 60 }) { Text("+15m") }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm("%02d:%02d".format(hour, minute)) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PassphraseDialog(
    title: String,
    subtitle: String,
    confirmLabel: String,
    allowBlank: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = allowBlank || passphrase.isNotBlank(),
                onClick = { onConfirm(passphrase) }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun RestorePreviewDialog(
    preview: BackupPreviewInfo,
    onDismiss: () -> Unit,
    onConfirm: (RestoreMode) -> Unit
) {
    var selectedMode by remember { mutableStateOf(RestoreMode.Merge) }
    var showDestructiveConfirmation by remember { mutableStateOf(false) }

    if (showDestructiveConfirmation) {
        AlertDialog(
            onDismissRequest = { showDestructiveConfirmation = false },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Confirm Replace All Data") },
            text = { Text("This permanently deletes all existing habits, records, and goals and replaces them with the backup.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDestructiveConfirmation = false
                        onConfirm(RestoreMode.ReplaceAll)
                    }
                ) { Text("Delete & Replace All") }
            },
            dismissButton = {
                TextButton(onClick = { showDestructiveConfirmation = false }) { Text("Cancel") }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore Backup Preview") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Exported: ${preview.exportedAt}", style = MaterialTheme.typography.bodySmall)
                Text("Habits: ${preview.habitsCount} • Records: ${preview.recordsCount} • Goals: ${preview.goalsCount}", fontWeight = FontWeight.SemiBold)
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = selectedMode == RestoreMode.Merge, onClick = { selectedMode = RestoreMode.Merge }, role = Role.RadioButton)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selectedMode == RestoreMode.Merge, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Merge with Existing Data", style = MaterialTheme.typography.bodyMedium)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = selectedMode == RestoreMode.ReplaceAll, onClick = { selectedMode = RestoreMode.ReplaceAll }, role = Role.RadioButton)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selectedMode == RestoreMode.ReplaceAll, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Replace All Data", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedMode == RestoreMode.ReplaceAll) showDestructiveConfirmation = true
                    else onConfirm(RestoreMode.Merge)
                }
            ) { Text("Confirm Restore") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
