package com.habit1.app.ui.today

import com.habit1.app.domain.model.DailyReview
import com.habit1.app.domain.model.HabitRecordStatus
import com.habit1.app.domain.model.MeasurementType
import com.habit1.app.domain.model.StreakResult
import java.time.LocalDate

/**
 * Immutable UI model representing a habit item on the Today screen.
 */
data class TodayHabitItem(
    val id: String,
    val name: String,
    val description: String?,
    val measurementType: MeasurementType,
    val targetValue: Double,
    val actualValue: Double,
    val unit: String?,
    val status: HabitRecordStatus = HabitRecordStatus.UNRECORDED,
    val isCompleted: Boolean,
    val progressRatio: Float,
    val formattedProgress: String,
    val streakResult: StreakResult,
    val colorHex: String? = null,
    val notes: String? = null,
    val isScheduled: Boolean = true,
    val categoryId: String? = null,
    val categoryName: String? = null,
    val categoryColorHex: String? = null,
    val categoryIcon: String? = null,
    val routineSlot: com.habit1.app.domain.model.RoutineSlot = com.habit1.app.domain.model.RoutineSlot.ANYTIME,
    val stackCue: String? = null,
    val syncSource: String? = null
)

/**
 * Grouped habits under a category on Today screen (Decision 6.1).
 */
data class TodayCategoryGroup(
    val categoryId: String?,
    val categoryName: String,
    val categoryColorHex: String? = null,
    val categoryIcon: String? = null,
    val habits: List<TodayHabitItem>,
    val completedCount: Int,
    val totalCount: Int,
    val isCollapsed: Boolean = false
) {
    val progress: Float
        get() = if (totalCount > 0) completedCount.toFloat() / totalCount else 0.0f
}

/**
 * Immutable UI model representing a subtask on the Today screen.
 */
data class TodaySubtaskItem(
    val id: String,
    val title: String,
    val isCompleted: Boolean,
    val displayOrder: Int = 0,
    val canMoveUp: Boolean = false,
    val canMoveDown: Boolean = false
)

/**
 * Immutable UI model representing a daily goal on the Today screen.
 */
data class TodayGoalItem(
    val id: String,
    val title: String,
    val isCompleted: Boolean,
    val subtasks: List<TodaySubtaskItem> = emptyList(),
    val notes: String? = null,
    val reminderTime: java.time.LocalTime? = null,
    val displayOrder: Int = 0,
    val canMoveUp: Boolean = false,
    val canMoveDown: Boolean = false,
    val isExpanded: Boolean = true
)

/**
 * Full immutable UI state for the Today screen.
 */
data class TodayUiState(
    val currentDate: LocalDate,
    val todayDate: LocalDate = currentDate,
    val formattedDate: String,
    val habits: List<TodayHabitItem> = emptyList(),
    val unscheduledHabits: List<TodayHabitItem> = emptyList(),
    val goals: List<TodayGoalItem> = emptyList(),
    val completedHabitsCount: Int = 0,
    val totalScheduledHabitsCount: Int = 0,
    val missedHabitsCount: Int = 0,
    val skippedHabitsCount: Int = 0,
    val completedGoalsCount: Int = 0,
    val totalGoalsCount: Int = 0,
    val habitProgress: Float = 0.0f,
    val goalProgress: Float = 0.0f,
    val overallProgress: Float = 0.0f,
    val dailyReview: DailyReview? = null,
    val isReviewDialogOpen: Boolean = false,
    val isLoading: Boolean = false,
    val userMessage: String? = null,
    val isAddGoalDialogOpen: Boolean = false,
    val goalPendingEdit: TodayGoalItem? = null,
    val goalPendingDeletion: TodayGoalItem? = null,
    val goalPendingMoveTomorrow: TodayGoalItem? = null,
    val lastMovedGoalId: String? = null,
    val lastClearedRecordHabitName: String? = null,
    val subtaskPendingEdit: Pair<String, TodaySubtaskItem>? = null,
    val activeActionSheetHabit: TodayHabitItem? = null,
    val isActionSheetOpen: Boolean = false,
    val numericDialogHabit: TodayHabitItem? = null,
    val notesDialogHabit: TodayHabitItem? = null,
    val precisionDotMatrix: Boolean = true,
    val weeklyCompletionRatios: Map<LocalDate, Float> = emptyMap(),
    val leetcodeSyncEnabled: Boolean = false,
    val leetcodePotdLabel: String? = null,
    val routineGroupingEnabled: Boolean = false,
    val categoryGroupingEnabled: Boolean = false,
    val selectedCategoryFilter: String? = null,
    val categories: List<com.habit1.app.domain.model.Category> = emptyList(),
    val collapsedCategoryIds: Set<String> = emptySet(),
    val groupedHabits: List<TodayCategoryGroup> = emptyList()
) {
    val remainingHabitsCount: Int
        get() = (totalScheduledHabitsCount - completedHabitsCount - missedHabitsCount - skippedHabitsCount)
            .coerceAtLeast(0)

    val isViewingPastDate: Boolean
        get() = currentDate.isBefore(todayDate)

    val canStepBackward: Boolean
        get() = currentDate.isAfter(todayDate.minusDays(7))

    val canStepForward: Boolean
        get() = currentDate.isBefore(todayDate)
}

