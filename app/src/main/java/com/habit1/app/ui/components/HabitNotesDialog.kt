package com.habit1.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun HabitNotesDialog(
    habitName: String,
    initialNotes: String?,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit,
    onScheduleRevision: ((String) -> Unit)? = null
) {
    var text by remember { mutableStateOf(initialNotes ?: "") }
    var scheduleRevision by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Notes for $habitName",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Notes (optional)") },
                    placeholder = { Text("e.g. Reason for skip, topic to revise...") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4
                )
                if (onScheduleRevision != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { scheduleRevision = !scheduleRevision }
                    ) {
                        Checkbox(
                            checked = scheduleRevision,
                            onCheckedChange = { scheduleRevision = it }
                        )
                        Text(
                            text = "Also schedule revision (+3d → +7d → +21d)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val noteText = text.ifBlank { null }
                    if (scheduleRevision && onScheduleRevision != null) {
                        onScheduleRevision(noteText ?: habitName)
                    }
                    onSave(noteText)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
