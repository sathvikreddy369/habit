package com.habit1.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun DeleteAction(kind: String, name: String, showLabel: Boolean = false, onDelete: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val error = MaterialTheme.colorScheme.error
    if (showLabel) {
        TextButton(onClick = { confirming = true }) {
            Text("Delete", color = error)
        }
    } else {
        IconButton(onClick = { confirming = true }) {
            Icon(Icons.Default.Delete, contentDescription = "Delete $kind", tint = error)
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Delete $kind?") },
            text = { Text(name) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onClick = {
                        confirming = false
                        onDelete()
                    }
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } }
        )
    }
}
