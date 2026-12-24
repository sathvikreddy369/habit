package com.habit1.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun TodayHeader(
    formattedDate: String,
    isViewingPastDate: Boolean,
    canStepBackward: Boolean,
    canStepForward: Boolean,
    onStepBackward: () -> Unit,
    onStepForward: () -> Unit,
    onReturnToToday: () -> Unit,
    completedHabitsCount: Int,
    totalScheduledHabitsCount: Int,
    remainingHabitsCount: Int,
    missedHabitsCount: Int,
    skippedHabitsCount: Int,
    habitProgress: Float,
    completedGoalsCount: Int = 0,
    totalGoalsCount: Int = 0,
    goalProgress: Float = 0.0f,
    currentDate: LocalDate = LocalDate.now(),
    todayDate: LocalDate = LocalDate.now(),
    onSelectDate: (LocalDate) -> Unit = {},
    precisionDotMatrix: Boolean = true,
    weeklyCompletionRatios: Map<LocalDate, Float> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val animatedHabitProgress by animateFloatAsState(
        targetValue = habitProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "overview_radial_progress"
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // 1. DATE NAVIGATION BAR
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Backward Chevron Button
                IconButton(
                    onClick = onStepBackward,
                    enabled = canStepBackward,
                    modifier = Modifier
                        .size(36.dp)
                        .semantics { contentDescription = "Previous Day" }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = if (canStepBackward) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Date Title & Context
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isViewingPastDate) formattedDate else "Today • $formattedDate",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (isViewingPastDate) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            onClick = onReturnToToday,
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.height(26.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Today,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Today",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                // Forward Chevron Button
                IconButton(
                    onClick = onStepForward,
                    enabled = canStepForward,
                    modifier = Modifier
                        .size(36.dp)
                        .semantics { contentDescription = "Next Day" }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = if (canStepForward) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 1.5. 7-DAY INTERACTIVE WEEK PILL STRIP
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (offset in 6 downTo 0) {
                    val dayDate = todayDate.minusDays(offset.toLong())
                    val isSelected = dayDate == currentDate
                    val ratio = (weeklyCompletionRatios[dayDate] ?: 0f).coerceIn(0f, 1f)
                    val dayLetter = dayDate.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
                        },
                        border = if (!isSelected && ratio > 0f) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectDate(dayDate) }
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                        ) {
                            Text(
                                text = dayLetter,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = dayDate.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            // Proportional completion bar (shows % achieved like 4/5 -> 80% filled)
                            val track = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                            val fill = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                ratio >= 1f -> Color(0xFF00C853)
                                else -> MaterialTheme.colorScheme.primary
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(track)
                            ) {
                                if (ratio > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ratio)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(fill)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 2. RADIAL COMPLETION DONUT & REMAINING SUMMARY ROW
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Radial Donut (54dp)
                val primaryColor = MaterialTheme.colorScheme.primary
                val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                val isAllCompleted = totalScheduledHabitsCount > 0 && completedHabitsCount == totalScheduledHabitsCount

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.dp)
                        .semantics {
                            val percent = (habitProgress * 100).toInt()
                            contentDescription = "$percent percent of scheduled habits completed"
                        }
                ) {
                    Canvas(modifier = Modifier.size(54.dp)) {
                        val strokePx = 5.dp.toPx()
                        val arcSize = 54.dp.toPx() - strokePx
                        val offset = strokePx / 2f

                        // Background track
                        drawCircle(
                            color = trackColor,
                            radius = arcSize / 2f,
                            style = Stroke(width = strokePx)
                        )

                        // Progress arc
                        if (animatedHabitProgress > 0f) {
                            drawArc(
                                color = if (isAllCompleted) Color(0xFF2E7D32) else primaryColor,
                                startAngle = -90f,
                                sweepAngle = animatedHabitProgress * 360f,
                                useCenter = false,
                                topLeft = androidx.compose.ui.geometry.Offset(offset, offset),
                                size = androidx.compose.ui.geometry.Size(arcSize, arcSize),
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }

                    if (isAllCompleted) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        val percentInt = (habitProgress * 100).toInt()
                        Text(
                            text = "$percentInt%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                // Textual Summary & Remaining Indicator
                Column(modifier = Modifier.weight(1f)) {
                    val habitHeadline = when {
                        totalScheduledHabitsCount == 0 -> "No habits scheduled"
                        isAllCompleted -> "All $totalScheduledHabitsCount habits completed"
                        else -> "$completedHabitsCount of $totalScheduledHabitsCount habits completed"
                    }

                    Text(
                        text = habitHeadline,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    val remainingText = when {
                        totalScheduledHabitsCount == 0 -> "Rest day"
                        isAllCompleted -> "All caught up"
                        remainingHabitsCount == 1 -> "1 habit remaining"
                        else -> "$remainingHabitsCount habits remaining"
                    }
                    val remainingColor = when {
                        isAllCompleted -> Color(0xFF2E7D32)
                        totalScheduledHabitsCount == 0 -> MaterialTheme.colorScheme.outline
                        else -> MaterialTheme.colorScheme.primary
                    }

                    Text(
                        text = remainingText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = remainingColor
                    )

                    if (missedHabitsCount > 0 || skippedHabitsCount > 0) {
                        Text(
                            text = listOfNotNull(
                                "$missedHabitsCount missed".takeIf { missedHabitsCount > 0 },
                                "$skippedHabitsCount skipped".takeIf { skippedHabitsCount > 0 }
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Secondary daily goals progress if any
                    if (totalGoalsCount > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Daily Goals: $completedGoalsCount of $totalGoalsCount completed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (precisionDotMatrix && totalScheduledHabitsCount > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                val filledCells = (animatedHabitProgress * 20f).toInt().coerceIn(0, 20)
                val allDone = completedHabitsCount == totalScheduledHabitsCount
                val cellColor = if (allDone) Color(0xFF00C853) else MaterialTheme.colorScheme.primary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    for (i in 0 until 20) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (i < filledCells) cellColor else MaterialTheme.colorScheme.outlineVariant
                                )
                        )
                    }
                }
            }
        }
    }
}
