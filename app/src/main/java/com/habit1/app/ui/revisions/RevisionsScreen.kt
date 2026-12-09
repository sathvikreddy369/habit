package com.habit1.app.ui.revisions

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habit1.app.core.util.DateTimeUtils
import com.habit1.app.data.local.db.dao.RevisionDao
import com.habit1.app.data.local.db.entity.RevisionItemEntity
import com.habit1.app.domain.reminder.RevisionScheduleCalculator
import com.habit1.app.platform.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RevisionsScreen(
    dao: RevisionDao,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val allItems by dao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val today = remember { DateTimeUtils.today() }
    val todayStr = remember(today) { DateTimeUtils.formatDate(today) }
    val scope = rememberCoroutineScope()

    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<RevisionItemEntity?>(null) }

    val dueItems = remember(allItems, todayStr) {
        allItems.filter { !it.isCompleted && it.dueDate <= todayStr }
    }
    val upcomingItems = remember(allItems, todayStr) {
        allItems.filter { !it.isCompleted && it.dueDate > todayStr }
    }
    val completedItems = remember(allItems) {
        allItems.filter { it.isCompleted }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Reminders & Revisions",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Date-specific reminders & spaced repetition (shown on widget)",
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
                onClick = { editing = null; showEditor = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Date Reminder or Revision")
            }
        }
    ) { innerPadding ->
        if (allItems.isEmpty()) {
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
                            imageVector = Icons.Default.EventRepeat,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "No date reminders or revisions yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Add a reminder for any specific date (e.g. \"Submit form on Dec 15\") or enable 3d → 7d → 21d spaced repetition. Due items appear on your Home Screen widget.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { editing = null; showEditor = true }) {
                            Text("Add Reminder")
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
                if (dueItems.isNotEmpty()) {
                    item(key = "hdr_due") {
                        SectionLabel("DUE TODAY & OVERDUE (${dueItems.size})")
                    }
                    items(dueItems, key = { "due_${it.id}" }) { item ->
                        RevisionRowCard(
                            item = item,
                            isDue = true,
                            onEdit = { editing = item; showEditor = true },
                            onComplete = {
                                scope.launch(Dispatchers.IO) {
                                    dao.upsert(RevisionScheduleCalculator.completeOrAdvance(item, today))
                                    WidgetUpdater.refreshAllWidgets(context)
                                }
                            },
                            onSnooze = {
                                scope.launch(Dispatchers.IO) {
                                    dao.upsert(RevisionScheduleCalculator.snoozeOneDay(item, today))
                                    WidgetUpdater.refreshAllWidgets(context)
                                }
                            },
                            onDelete = {
                                scope.launch(Dispatchers.IO) {
                                    dao.deleteById(item.id)
                                    WidgetUpdater.refreshAllWidgets(context)
                                }
                            }
                        )
                    }
                }

                if (upcomingItems.isNotEmpty()) {
                    item(key = "hdr_upcoming") {
                        SectionLabel("UPCOMING (${upcomingItems.size})")
                    }
                    items(upcomingItems, key = { "up_${it.id}" }) { item ->
                        RevisionRowCard(
                            item = item,
                            isDue = false,
                            onEdit = { editing = item; showEditor = true },
                            onComplete = {
                                scope.launch(Dispatchers.IO) {
                                    dao.upsert(RevisionScheduleCalculator.completeOrAdvance(item, today))
                                    WidgetUpdater.refreshAllWidgets(context)
                                }
                            },
                            onSnooze = null,
                            onDelete = {
                                scope.launch(Dispatchers.IO) {
                                    dao.deleteById(item.id)
                                    WidgetUpdater.refreshAllWidgets(context)
                                }
                            }
                        )
                    }
                }

                if (completedItems.isNotEmpty()) {
                    item(key = "hdr_done") {
                        SectionLabel("COMPLETED (${completedItems.size})")
                    }
                    items(completedItems, key = { "done_${it.id}" }) { item ->
                        RevisionRowCard(
                            item = item,
                            isDue = false,
                            onEdit = { editing = item; showEditor = true },
                            onComplete = null,
                            onSnooze = null,
                            onDelete = {
                                scope.launch(Dispatchers.IO) {
                                    dao.deleteById(item.id)
                                    WidgetUpdater.refreshAllWidgets(context)
                                }
                            }
                        )
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }

    if (showEditor) {
        RevisionEditorDialog(
            initial = editing,
            today = today,
            onDismiss = { showEditor = false },
            onSave = { entity ->
                scope.launch(Dispatchers.IO) {
                    dao.upsert(entity)
                    WidgetUpdater.refreshAllWidgets(context)
                }
                showEditor = false
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun RevisionRowCard(
    item: RevisionItemEntity,
    isDue: Boolean,
    onEdit: () -> Unit,
    onComplete: (() -> Unit)?,
    onSnooze: (() -> Unit)?,
    onDelete: () -> Unit
) {
    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(16.dp),
        color = if (item.isCompleted) {
            Color(0xFF00C853).copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = when {
                item.isCompleted -> Color(0xFF00C853).copy(alpha = 0.4f)
                isDue -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (!item.note.isNullOrBlank()) {
                    Text(
                        text = item.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(3.dp))
                val meta = buildString {
                    append("Due: ${item.dueDate}")
                    if (item.isSpacedRepetition) {
                        append(" • Stage ${RevisionScheduleCalculator.stageLabel(item)}")
                    } else {
                        append(" • One-time")
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = if (isDue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onSnooze != null) {
                IconButton(onClick = onSnooze) {
                    Icon(Icons.Default.Snooze, contentDescription = "Snooze 1 day")
                }
            }
            if (onComplete != null) {
                IconButton(onClick = onComplete) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Mark done / advance",
                        tint = Color(0xFF00C853)
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RevisionEditorDialog(
    initial: RevisionItemEntity?,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (RevisionItemEntity) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var selectedDate by remember {
        mutableStateOf(
            initial?.let { runCatching { DateTimeUtils.parseDate(it.dueDate) }.getOrNull() } ?: today
        )
    }
    var isSpaced by remember { mutableStateOf(initial?.isSpacedRepetition ?: false) }
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { ms ->
                            selectedDate = Instant.ofEpochMilli(ms).atZone(ZoneId.of("UTC")).toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Reminder / Revision" else "Edit Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (e.g. Submit form, Revise DP)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Target Date: ${DateTimeUtils.formatDate(selectedDate)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedDate == today,
                        onClick = { selectedDate = today },
                        label = { Text("Today") }
                    )
                    FilterChip(
                        selected = selectedDate == today.plusDays(1),
                        onClick = { selectedDate = today.plusDays(1) },
                        label = { Text("Tomorrow") }
                    )
                    FilterChip(
                        selected = selectedDate == today.plusDays(3),
                        onClick = { selectedDate = today.plusDays(3) },
                        label = { Text("+3 days") }
                    )
                    OutlinedButton(onClick = { showDatePicker = true }) {
                        Text("Pick Date")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Spaced Repetition", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "Advance +3d → +7d → +21d on check",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = isSpaced, onCheckedChange = { isSpaced = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val entity = RevisionItemEntity(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        title = title.trim(),
                        note = note.trim().takeIf { it.isNotEmpty() },
                        habitId = initial?.habitId,
                        dueDate = DateTimeUtils.formatDate(selectedDate),
                        isSpacedRepetition = isSpaced,
                        stage = initial?.stage ?: 0,
                        isCompleted = initial?.isCompleted ?: false,
                        createdAt = initial?.createdAt ?: System.currentTimeMillis(),
                        completedAt = initial?.completedAt
                    )
                    onSave(entity)
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
