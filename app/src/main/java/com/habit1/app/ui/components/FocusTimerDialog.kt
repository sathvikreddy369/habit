package com.habit1.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Built-in Focus / Pomodoro timer dialog for DURATION habits.
 * Automatically logs elapsed minutes into today's habit record.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusTimerDialog(
    habitName: String,
    targetMinutes: Int,
    currentMinutes: Double,
    accentColor: Color,
    onLogMinutes: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val remainingTarget = (targetMinutes - currentMinutes.roundToInt()).coerceAtLeast(1)
    val presets = remember(remainingTarget) {
        listOf(remainingTarget, 10, 15, 25, 45).distinct().sorted()
    }

    var selectedDurationMin by remember { mutableIntStateOf(remainingTarget.coerceIn(5, 60)) }
    var remainingSeconds by remember(selectedDurationMin) { mutableIntStateOf(selectedDurationMin * 60) }
    var isRunning by remember { mutableStateOf(false) }

    LaunchedEffect(isRunning) {
        while (isRunning && remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds--
        }
        if (isRunning && remainingSeconds == 0) {
            isRunning = false
            val logged = currentMinutes + selectedDurationMin.toDouble()
            onLogMinutes(logged)
        }
    }

    val elapsedSeconds = (selectedDurationMin * 60 - remainingSeconds).coerceAtLeast(0)
    val progress = if (selectedDurationMin > 0) {
        elapsedSeconds.toFloat() / (selectedDurationMin * 60).toFloat()
    } else 0f

    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val timeText = String.format("%02d:%02d", mins, secs)

    AlertDialog(
        onDismissRequest = {
            isRunning = false
            onDismiss()
        },
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text(
                    text = "Focus Timer",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = habitName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )

                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                Text(
                    text = "Logged today: ${currentMinutes.roundToInt()} / $targetMinutes min",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!isRunning && elapsedSeconds == 0) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { presetMin ->
                            FilterChip(
                                selected = selectedDurationMin == presetMin,
                                onClick = {
                                    selectedDurationMin = presetMin
                                    remainingSeconds = presetMin * 60
                                },
                                label = { Text("${presetMin}m") }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { isRunning = !isRunning },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isRunning) "Pause" else if (elapsedSeconds > 0) "Resume" else "Start")
                    }
                    if (elapsedSeconds > 0) {
                        OutlinedButton(
                            onClick = {
                                isRunning = false
                                remainingSeconds = selectedDurationMin * 60
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reset")
                        }
                    }
                }
            }
        },
        confirmButton = {
            val elapsedMins = (elapsedSeconds / 60.0)
            if (elapsedSeconds >= 10) {
                Button(
                    onClick = {
                        isRunning = false
                        val minsToAdd = if (elapsedMins < 1.0) 1.0 else elapsedMins.roundToInt().toDouble()
                        onLogMinutes(currentMinutes + minsToAdd)
                    }
                ) {
                    val minsDisplay = if (elapsedMins < 1.0) 1 else elapsedMins.roundToInt()
                    Text("Log +${minsDisplay}m")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    isRunning = false
                    onDismiss()
                }
            ) {
                Text("Close")
            }
        }
    )
}
