package com.habit1.app.ui

import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import java.time.YearMonth
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import com.habit1.app.ui.components.DeleteAction
import java.time.MonthDay
import java.time.Month
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habit1.app.data.local.db.CalendarEvent
import com.habit1.app.data.local.db.CalendarEventDao
import com.habit1.app.data.local.db.nextAnnualDate
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.time.format.DateTimeFormatter
import java.util.UUID
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import com.habit1.app.platform.widget.EventsWidgetProvider
import kotlinx.coroutines.launch

internal fun eventsForToday(events: List<CalendarEvent>, today: LocalDate): List<CalendarEvent> {
    val tomorrow = today.plusDays(1)
    return events.filter { it.occurrence(today) in today..tomorrow }
}

private val eventDateFormat = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy")

@Composable
fun EventsScreen(dao: CalendarEventDao) {
    val events by remember(dao) { dao.observeAll() }.collectAsStateWithLifecycle(emptyList())
    var today by remember { mutableStateOf(LocalDate.now()) }
    val context = LocalContext.current
    LifecycleStartEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                today = LocalDate.now()
            }
        }
        val filter = IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        today = LocalDate.now()
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    val scope = rememberCoroutineScope()
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(today.toString()) }
    var yearly by rememberSaveable { mutableStateOf(false) }
    var pickingDay by rememberSaveable { mutableStateOf(false) }
    var showAll by rememberSaveable { mutableStateOf(false) }

    fun deleteEvent(id: String) {
        scope.launch {
            dao.delete(id)
            EventsWidgetProvider.refresh(context)
            editingId = null
        }
    }

    fun edit(event: CalendarEvent?) {
        title = event?.title.orEmpty()
        date = event?.date ?: today.toString()
        yearly = event?.yearly ?: false
        editingId = event?.id ?: ""
    }

    val tomorrow = today.plusDays(1)
    val visible = remember(events, today, showAll) {
        val selected = if (showAll) events else eventsForToday(events, today)
        selected.sortedWith(compareBy({ it.occurrence(today) < today }, { it.occurrence(today) }))
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 18.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Events", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Button(onClick = { edit(null) }) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(6.dp))
                Text("Add event")
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("Today & tomorrow", "All events").forEachIndexed { index, label ->
                SegmentedButton(
                    selected = showAll == (index == 1),
                    onClick = { showAll = index == 1 },
                    shape = SegmentedButtonDefaults.itemShape(index, 2)
                ) { Text(label) }
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (visible.isEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.DateRange, null, Modifier.size(46.dp),
                            tint = MaterialTheme.colorScheme.primary)
                        Text(
                            if (showAll) "No events yet" else "No events today or tomorrow",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (!showAll && events.isNotEmpty()) {
                            TextButton(onClick = { showAll = true }) { Text("View all events") }
                        }
                    }
                }
            }
            items(visible, key = { it.id }) { event ->
                val day = event.occurrence(today)
                val label = when (day) {
                    today -> "Today"
                    tomorrow -> "Tomorrow"
                    else -> if (day < today) "Past" else "Upcoming"
                }
                Card(onClick = { edit(event) }, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(
                                Modifier.width(54.dp).padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    day.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary)
                            Text(event.title, style = MaterialTheme.typography.titleMedium,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                day.format(eventDateFormat) + if (event.yearly) " · Yearly" else " · Once",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { edit(event) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit ${event.title}")
                        }
                    }
                }
            }
        }
    }

    editingId?.let { id ->
        val selected = LocalDate.parse(date)
        AlertDialog(
            onDismissRequest = { editingId = null },
            title = { Text(if (id.isEmpty()) "Add event" else "Edit event") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { if (it.length <= 120) title = it },
                        label = { Text("Event name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text("Frequency", style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        listOf("Once", "Every year").forEachIndexed { index, label ->
                            SegmentedButton(
                                selected = yearly == (index == 1),
                                onClick = { yearly = index == 1 },
                                shape = SegmentedButtonDefaults.itemShape(index, 2)
                            ) { Text(label) }
                        }
                    }
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                        pickingDay = true
                    }) {
                        Icon(Icons.Default.DateRange, null)
                        Spacer(Modifier.width(8.dp))
                        Text(selected.format(if (yearly) annualDateFormat else eventDateFormat))
                    }
                    if (yearly && selected.monthValue == 2 && selected.dayOfMonth == 29) {
                        Text("Leap years only", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(enabled = title.isNotBlank(), onClick = {
                    val event = CalendarEvent(
                        id.ifEmpty { UUID.randomUUID().toString() }, title.trim(), date, System.currentTimeMillis(), yearly
                    )
                    scope.launch {
                        dao.save(event)
                        EventsWidgetProvider.refresh(context)
                        showAll = event.occurrence(today) !in today..tomorrow
                        editingId = null
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                if (id.isNotEmpty()) {
                    DeleteAction("event", events.firstOrNull { it.id == id }?.title ?: title, showLabel = true) {
                        deleteEvent(id)
                    }
                }
                TextButton(onClick = { editingId = null }) { Text("Cancel") }
            }
        )
        if (pickingDay) {
            EventDatePicker(
                initial = selected,
                yearly = yearly,
                onDismiss = { pickingDay = false },
                onSelect = { chosen ->
                    date = if (yearly) nextAnnualDate(MonthDay.from(chosen), today).toString()
                        else chosen.toString()
                    pickingDay = false
                }
            )
        }
    }
}

private val annualDateFormat = DateTimeFormatter.ofPattern("MMMM d")

@Composable
private fun EventDatePicker(
    initial: LocalDate,
    yearly: Boolean,
    onDismiss: () -> Unit,
    onSelect: (LocalDate) -> Unit
) {
    var month by rememberSaveable { mutableIntStateOf(initial.monthValue) }
    var day by rememberSaveable { mutableIntStateOf(initial.dayOfMonth) }
    var yearText by rememberSaveable { mutableStateOf(initial.year.toString()) }
    val year = if (yearly) 2000 else yearText.toIntOrNull()?.takeIf { it in 1..9999 }
    val days = YearMonth.of(year ?: initial.year, month).lengthOfMonth()
    val selectedDay = day.coerceAtMost(days)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (yearly) "Every year" else "Choose date") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    MonthChoice(month, Modifier.weight(1f)) {
                        month = it
                        day = day.coerceAtMost(YearMonth.of(year ?: initial.year, it).lengthOfMonth())
                    }
                    if (!yearly) {
                        OutlinedTextField(
                            value = yearText,
                            onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) yearText = it },
                            modifier = Modifier.width(96.dp),
                            label = { Text("Year") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            isError = year == null
                        )
                    }
                }
                Text("Day", style = MaterialTheme.typography.labelLarge)
                for (first in 1..days step 7) {
                    Row(Modifier.fillMaxWidth()) {
                        for (number in first until first + 7) {
                            if (number > days) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                val selected = selectedDay == number
                                Surface(
                                    onClick = { day = number },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = androidx.compose.foundation.shape.CircleShape,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(number.toString(), style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
                if (yearly && month == 2 && selectedDay == 29) Text("Leap years only")
            }
        },
        confirmButton = {
            Button(enabled = year != null, onClick = {
                if (year != null) onSelect(LocalDate.of(year, month, selectedDay))
            }) { Text("Set") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MonthChoice(month: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val locale = Locale.getDefault()
    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(Month.of(month).getDisplayName(TextStyle.FULL, locale))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (option in Month.values()) {
                DropdownMenuItem(text = { Text(option.getDisplayName(TextStyle.FULL, locale)) }, onClick = {
                    onSelect(option.value)
                    expanded = false
                })
            }
        }
    }
}
