package com.habit1.app.ui.reminders

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habit1.app.data.local.db.dao.CustomReminderDao
import com.habit1.app.data.local.db.entity.CustomReminderEntity
import com.habit1.app.platform.reminder.CustomReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomRemindersScreen(
    dao: CustomReminderDao,
    scheduler: CustomReminderScheduler,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reminders by dao.getAllFlow().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CustomReminderEntity?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Custom Reminders",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Standalone nudges without creating a habit or goal",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editing = null
                    showEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "New Reminder")
            }
        }
    ) { innerPadding ->
        if (reminders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "No standalone reminders yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Add lightweight nudges like \"Eat a fruit at 5:00 PM\", \"Drink water every 1h\", or \"Eye break at 10, 14, 18\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { editing = null; showEditor = true }) {
                            Text("Create Reminder")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(reminders, key = { it.id }) { reminder ->
                    Surface(
                        onClick = {
                            editing = reminder
                            showEditor = true
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = reminder.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (!reminder.message.isNullOrBlank()) {
                                    Text(
                                        text = reminder.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = describeSchedule(reminder),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    scope.launch(Dispatchers.IO) {
                                        scheduler.cancel(reminder.id)
                                        dao.deleteById(reminder.id)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete reminder",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = reminder.isEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch(Dispatchers.IO) {
                                        val updated = reminder.copy(isEnabled = enabled)
                                        dao.upsert(updated)
                                        scheduler.schedule(updated)
                                    }
                                }
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }

    if (showEditor) {
        CustomReminderEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { entity ->
                scope.launch(Dispatchers.IO) {
                    dao.upsert(entity)
                    scheduler.schedule(entity)
                }
                showEditor = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomReminderEditorDialog(
    initial: CustomReminderEntity?,
    onDismiss: () -> Unit,
    onSave: (CustomReminderEntity) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var message by remember { mutableStateOf(initial?.message ?: "") }
    var frequencyType by remember { mutableStateOf(initial?.frequencyType ?: "SPECIFIC_TIME") }
    var timeHour by remember { mutableIntStateOf((initial?.timeMinutes ?: 17 * 60) / 60) }
    var timeMinute by remember { mutableIntStateOf((initial?.timeMinutes ?: 17 * 60) % 60) }
    var intervalHours by remember { mutableIntStateOf(initial?.intervalHours ?: 1) }
    var startHour by remember { mutableIntStateOf(initial?.startHour ?: 8) }
    var endHour by remember { mutableIntStateOf(initial?.endHour ?: 22) }
    var selectedHours by remember {
        mutableStateOf(
            (initial?.specificHoursCsv ?: "10,14,18")
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .toSet()
        )
    }
    var daysMask by remember { mutableIntStateOf(initial?.daysMask ?: 127) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Custom Reminder" else "Edit Reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Reminder title (e.g. Eat a fruit)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Frequency", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = frequencyType == "SPECIFIC_TIME",
                        onClick = { frequencyType = "SPECIFIC_TIME" },
                        label = { Text("Specific Time") }
                    )
                    FilterChip(
                        selected = frequencyType == "EVERY_HOUR",
                        onClick = { frequencyType = "EVERY_HOUR" },
                        label = { Text("Every N Hours") }
                    )
                    FilterChip(
                        selected = frequencyType == "SPECIFIC_HOURS",
                        onClick = { frequencyType = "SPECIFIC_HOURS" },
                        label = { Text("Specific Hours") }
                    )
                }

                when (frequencyType) {
                    "SPECIFIC_TIME" -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("At:", style = MaterialTheme.typography.labelMedium)
                            TextButton(onClick = { timeHour = (timeHour + 23) % 24 }) { Text("-1h") }
                            Text(
                                text = formatHourMin(timeHour, timeMinute),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = { timeHour = (timeHour + 1) % 24 }) { Text("+1h") }
                            TextButton(onClick = { timeMinute = (timeMinute + 15) % 60 }) { Text("+15m") }
                        }
                    }
                    "EVERY_HOUR" -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1, 2, 3, 4).forEach { hrs ->
                                FilterChip(
                                    selected = intervalHours == hrs,
                                    onClick = { intervalHours = hrs },
                                    label = { Text("Every ${hrs}h") }
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Window:", style = MaterialTheme.typography.labelSmall)
                            TextButton(onClick = { startHour = ((startHour - 1).coerceAtLeast(0)) }) { Text("Start ${startHour}:00") }
                            TextButton(onClick = { endHour = ((endHour + 1).coerceAtMost(23)) }) { Text("End ${endHour}:00") }
                        }
                    }
                    "SPECIFIC_HOURS" -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22).forEach { h ->
                                val isSel = h in selectedHours
                                FilterChip(
                                    selected = isSel,
                                    onClick = {
                                        selectedHours = if (isSel && selectedHours.size > 1) {
                                            selectedHours - h
                                        } else {
                                            selectedHours + h
                                        }
                                    },
                                    label = { Text("${h}:00") }
                                )
                            }
                        }
                    }
                }

                Text("Days", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { idx, label ->
                        val bit = 1 shl idx
                        val active = (daysMask and bit) != 0
                        FilterChip(
                            selected = active,
                            onClick = {
                                val next = daysMask xor bit
                                if (next != 0) daysMask = next
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val entity = CustomReminderEntity(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        title = title.trim(),
                        message = message.trim().takeIf { it.isNotEmpty() },
                        frequencyType = frequencyType,
                        intervalHours = intervalHours,
                        startHour = startHour,
                        endHour = endHour.coerceAtLeast(startHour),
                        specificHoursCsv = selectedHours.sorted().joinToString(","),
                        timeMinutes = timeHour * 60 + timeMinute,
                        daysMask = daysMask,
                        isEnabled = initial?.isEnabled ?: true,
                        createdAt = initial?.createdAt ?: System.currentTimeMillis()
                    )
                    onSave(entity)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun formatHourMin(hour: Int, minute: Int): String {
    val amPm = if (hour < 12) "AM" else "PM"
    val h12 = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    return "%d:%02d %s".format(h12, minute, amPm)
}

private fun describeSchedule(r: CustomReminderEntity): String {
    val days = if (r.daysMask == 127) "Every day" else "Selected days"
    return when (r.frequencyType) {
        "EVERY_HOUR" -> "Every ${r.intervalHours}h (${r.startHour}:00–${r.endHour}:00) • $days"
        "SPECIFIC_HOURS" -> "At ${r.specificHoursCsv.split(",").joinToString(", ") { "${it.trim()}:00" }} • $days"
        else -> "At ${formatHourMin(r.timeMinutes / 60, r.timeMinutes % 60)} • $days"
    }
}
