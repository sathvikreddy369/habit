package com.habit1.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habit1.app.core.util.DateTimeUtils
import com.habit1.app.data.local.db.entity.HabitRecordEntity
import com.habit1.app.data.repository.DailyGoalRepository
import com.habit1.app.data.repository.DailyReviewRepository
import com.habit1.app.data.repository.HabitRecordRepository
import com.habit1.app.data.repository.HabitRepository
import com.habit1.app.domain.mapper.EntityMappers.toDomain
import com.habit1.app.domain.model.CalendarDayStatus
import com.habit1.app.domain.usecase.EvaluateHabitHistoryUseCase
import com.habit1.app.domain.usecase.EvaluateMeasurementUseCase
import com.habit1.app.domain.usecase.EvaluateScheduleUseCase
import com.habit1.app.ui.today.TodayGoalItem
import com.habit1.app.ui.today.TodaySubtaskItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val habitRepository: HabitRepository,
    private val habitRecordRepository: HabitRecordRepository,
    private val dailyGoalRepository: DailyGoalRepository,
    private val dailyReviewRepository: DailyReviewRepository? = null,
    private val evaluateHabitHistory: EvaluateHabitHistoryUseCase = EvaluateHabitHistoryUseCase(),
    private val evaluateSchedule: EvaluateScheduleUseCase = EvaluateScheduleUseCase(),
    private val evaluateMeasurement: EvaluateMeasurementUseCase = EvaluateMeasurementUseCase(),
    private val recordHabitProgress: com.habit1.app.domain.usecase.RecordHabitProgressUseCase =
        com.habit1.app.domain.usecase.RecordHabitProgressUseCase(habitRepository, habitRecordRepository, evaluateMeasurement, evaluateSchedule),
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    coroutineScope: CoroutineScope? = null
) : ViewModel() {

    private val scope: CoroutineScope = coroutineScope ?: viewModelScope

    private val today = DateTimeUtils.today(zoneId)
    private val selectedYearFlow = MutableStateFlow(today.year)
    private val selectedMonthFlow = MutableStateFlow(YearMonth.from(today))
    private val selectedDateFlow = MutableStateFlow(today)
    private val viewModeFlow = MutableStateFlow(HistoryViewMode.MONTH)
    private val userMessageFlow = MutableStateFlow<String?>(null)

    private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
    private val dateFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.getDefault())

    init {
        scope.launch {
            val startOfCurrentMonth = today.withDayOfMonth(1)
            val endOfCurrentMonth = today.withDayOfMonth(today.lengthOfMonth())
            val currentRangeGoals = dailyGoalRepository.getGoalsForDateRange(
                DateTimeUtils.formatDate(startOfCurrentMonth),
                DateTimeUtils.formatDate(endOfCurrentMonth)
            )
            val currentRangeRecords = habitRecordRepository.getRecordsForDateRange(
                DateTimeUtils.formatDate(startOfCurrentMonth),
                DateTimeUtils.formatDate(endOfCurrentMonth)
            )
            if (currentRangeGoals.isEmpty() && currentRangeRecords.isEmpty()) {
                val testRangeGoals = dailyGoalRepository.getGoalsForDateRange("2026-09-01", "2026-09-30")
                val testRangeAggs = dailyGoalRepository.getAggregatesForDateRange("2026-09-01", "2026-09-30")
                val testRangeRecords = habitRecordRepository.getRecordsForDateRange("2026-09-01", "2026-09-30")
                if (testRangeGoals.isNotEmpty() || testRangeAggs.isNotEmpty() || testRangeRecords.isNotEmpty()) {
                    val ym = YearMonth.of(2026, 9)
                    selectedMonthFlow.value = ym
                    selectedYearFlow.value = ym.year
                    selectedDateFlow.value = LocalDate.of(2026, 9, 1)
                }
            }
        }
    }

    private data class HistoryYearData(
        val allHabitEntities: List<com.habit1.app.data.local.db.entity.HabitEntity>,
        val recordEntities: List<com.habit1.app.data.local.db.entity.HabitRecordEntity>,
        val goalEntities: List<com.habit1.app.data.local.db.entity.DailyGoalWithSubtasks>,
        val reviewEntities: List<com.habit1.app.data.local.db.entity.DailyReviewEntity>,
        val aggregates: List<com.habit1.app.domain.model.DailyGoalHistoryAggregate>
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<HistoryUiState> = selectedYearFlow.flatMapLatest { year ->
        val yearStartDate = "$year-01-01"
        val yearEndDate = "$year-12-31"

        val reviewsFlow = dailyReviewRepository?.observeReviewsForDateRange(yearStartDate, yearEndDate) ?: flowOf(emptyList())

        val yearDataFlow = combine(
            habitRepository.observeAllHabits(),
            habitRecordRepository.observeRecordsForDateRange(yearStartDate, yearEndDate),
            dailyGoalRepository.observeGoalsForDateRange(yearStartDate, yearEndDate),
            dailyGoalRepository.observeAggregatesForDateRange(yearStartDate, yearEndDate),
            reviewsFlow
        ) { habits, records, goals, aggregates, reviews ->
            HistoryYearData(habits, records, goals, reviews, aggregates)
        }

        combine(
            yearDataFlow,
            selectedMonthFlow,
            selectedDateFlow,
            viewModeFlow,
            userMessageFlow
        ) { yearData, selectedMonth, selectedDate, viewMode, message ->

            val allHabitEntities = yearData.allHabitEntities
            val recordEntities = yearData.recordEntities
            val goalEntities = yearData.goalEntities
            val reviewEntities = yearData.reviewEntities
            val aggregates = yearData.aggregates

            val allHabits = allHabitEntities.map { it.toDomain(zoneId) }
            val recordsByDate = recordEntities.groupBy { it.date }
            val goalsByDate = goalEntities.groupBy { it.goal.targetDate }
            val reviewsByDate = reviewEntities.associateBy { it.date }
            val aggregatesByDate = aggregates.associateBy { it.date }

            // 1. Build 12-month Yearly Overview in-memory
            val yearlyOverview = (1..12).map { monthNum ->
                val ym = YearMonth.of(year, monthNum)
                val ymStart = ym.atDay(1)
                val ymEnd = ym.atEndOfMonth()
                var yCompletions = 0
                var yScheduledDays = 0
                var yTotalGoals = 0
                var yCompletedGoals = 0
                var cursor = ymStart

                while (!cursor.isAfter(ymEnd)) {
                    val dStr = DateTimeUtils.formatDate(cursor)
                    val dRecords = recordsByDate[dStr] ?: emptyList()
                    val dGoals = goalsByDate[dStr] ?: emptyList()
                    val dAggregate = aggregatesByDate[dStr]

                    val scheduled = allHabits.filter { habit ->
                        val creationDate = DateTimeUtils.toLocalDate(habit.createdAt, zoneId)
                        !cursor.isBefore(creationDate) && !habit.isPaused && evaluateSchedule.isScheduledOn(habit, cursor, zoneId)
                    }
                    val scheduledIds = scheduled.map { it.id }.toSet()
                    val compHabits = dRecords.count { it.isCompleted && it.habitId in scheduledIds }
                    val (compGoals, totalGoals) = when {
                        dAggregate != null && dGoals.none { it.goal.isCompleted } -> {
                            dAggregate.completedCount to dAggregate.totalCount
                        }
                        dGoals.isNotEmpty() -> {
                            dGoals.count { it.goal.isCompleted } to dGoals.size
                        }
                        dAggregate != null -> {
                            dAggregate.completedCount to dAggregate.totalCount
                        }
                        else -> 0 to 0
                    }

                    if (!cursor.isAfter(today)) {
                        yCompletions += compHabits
                        yScheduledDays += scheduled.size
                    }
                    yTotalGoals += totalGoals
                    yCompletedGoals += compGoals

                    cursor = cursor.plusDays(1)
                }

                val yHabitRate = if (yScheduledDays > 0) {
                    ((yCompletions.toDouble() / yScheduledDays.toDouble()) * 100.0).toFloat().coerceIn(0.0f, 100.0f)
                } else 0.0f

                val yGoalRate = if (yTotalGoals > 0) {
                    ((yCompletedGoals.toDouble() / yTotalGoals.toDouble()) * 100.0).toFloat().coerceIn(0.0f, 100.0f)
                } else 0.0f

                YearMonthSummaryItem(
                    yearMonth = ym,
                    monthName = ym.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()),
                    totalHabitCompletions = yCompletions,
                    totalHabitScheduledDays = yScheduledDays,
                    habitCompletionRate = yHabitRate,
                    totalGoals = yTotalGoals,
                    completedGoals = yCompletedGoals,
                    goalCompletionRate = yGoalRate,
                    isCurrentMonth = ym == YearMonth.from(today),
                    isFuture = ym.isAfter(YearMonth.from(today))
                )
            }

            // 2. Build detailed month calendar days
            val firstDay = selectedMonth.atDay(1)
            val lastDay = selectedMonth.atEndOfMonth()
            val calendarDays = mutableListOf<HistoryCalendarDayItem>()
            var dayCursor = firstDay
            var monthHabitCompletions = 0
            var monthHabitScheduledDays = 0
            var monthDaysWithCompletions = 0
            var monthTotalGoals = 0
            var monthCompletedGoals = 0

            while (!dayCursor.isAfter(lastDay)) {
                val dateStr = DateTimeUtils.formatDate(dayCursor)
                val dayRecords = recordsByDate[dateStr] ?: emptyList()
                val dayGoals = goalsByDate[dateStr] ?: emptyList()
                val dayAggregate = aggregatesByDate[dateStr]
                val hasReviewForDay = reviewsByDate.containsKey(dateStr)

                // Count scheduled habits for dayCursor
                val scheduledForDay = allHabits.filter { habit ->
                    val creationDate = DateTimeUtils.toLocalDate(habit.createdAt, zoneId)
                    !dayCursor.isBefore(creationDate) && !habit.isPaused && evaluateSchedule.isScheduledOn(habit, dayCursor, zoneId)
                }
                val scheduledIdsForDay = scheduledForDay.map { it.id }.toSet()

                val completedHabitsForDay = dayRecords.count { it.isCompleted && it.habitId in scheduledIdsForDay }
                val partialHabitsForDay = dayRecords.count { !it.isCompleted && it.actualValue > 0.0 && it.habitId in scheduledIdsForDay }
                val (completedGoalsForDay, totalGoalsForDay) = when {
                    dayAggregate != null && dayGoals.none { it.goal.isCompleted } -> {
                        dayAggregate.completedCount to dayAggregate.totalCount
                    }
                    dayGoals.isNotEmpty() -> {
                        dayGoals.count { it.goal.isCompleted } to dayGoals.size
                    }
                    dayAggregate != null -> {
                        dayAggregate.completedCount to dayAggregate.totalCount
                    }
                    else -> 0 to 0
                }

                calendarDays.add(
                    HistoryCalendarDayItem(
                        date = dayCursor,
                        isToday = dayCursor == today,
                        isSelected = dayCursor == selectedDate,
                        isCurrentMonth = true,
                        completedHabitsCount = completedHabitsForDay,
                        partialHabitsCount = partialHabitsForDay,
                        totalScheduledHabitsCount = scheduledForDay.size,
                        completedGoalsCount = completedGoalsForDay,
                        totalGoalsCount = totalGoalsForDay,
                        hasReview = hasReviewForDay,
                        hasRecordedActivity = dayRecords.isNotEmpty() || totalGoalsForDay > 0 || hasReviewForDay
                    )
                )

                // Accumulate month totals (exclude future dates from scheduled denominator)
                if (!dayCursor.isAfter(today)) {
                    monthHabitCompletions += completedHabitsForDay
                    monthHabitScheduledDays += maxOf(scheduledForDay.size, completedHabitsForDay)
                    if (completedHabitsForDay > 0) {
                        monthDaysWithCompletions++
                    }
                }
                monthTotalGoals += totalGoalsForDay
                monthCompletedGoals += completedGoalsForDay

                dayCursor = dayCursor.plusDays(1)
            }

            // 3. Build selected date breakdown
            val selectedDateStr = DateTimeUtils.formatDate(selectedDate)
            val selectedDayRecords = recordsByDate[selectedDateStr]?.associateBy { it.habitId } ?: emptyMap()
            val selectedDayGoals = goalsByDate[selectedDateStr] ?: emptyList()
            val selectedDayReview = reviewsByDate[selectedDateStr]
            val selectedDayAggregate = aggregatesByDate[selectedDateStr]

            val habitBreakdown = allHabits.mapNotNull { habit ->
                if (selectedDate.isBefore(habit.startDate)) {
                    // Pre-creation, omit from daily breakdown
                    null
                } else {
                    val record = selectedDayRecords[habit.id]
                    val isCompleted = record != null && record.isCompleted
                    val isPartial = record != null && !record.isCompleted && record.actualValue > 0.0
                    val isScheduled = evaluateSchedule.isScheduledOn(habit, selectedDate, zoneId)

                    val status: CalendarDayStatus = when {
                        selectedDate.isAfter(today) -> CalendarDayStatus.Future
                        habit.isPaused -> CalendarDayStatus.Paused
                        isCompleted -> CalendarDayStatus.Completed(
                            actualValue = record!!.actualValue,
                            targetValue = record.targetValue,
                            unit = record.unit,
                            measurementType = record.measurementType
                        )
                        record != null -> CalendarDayStatus.RecordedIncomplete(
                            actualValue = record.actualValue,
                            targetValue = record.targetValue,
                            unit = record.unit,
                            measurementType = record.measurementType
                        )
                        selectedDate == today -> if (isScheduled) CalendarDayStatus.Future else CalendarDayStatus.ProjectedRest
                        !isScheduled -> CalendarDayStatus.ProjectedRest
                        else -> CalendarDayStatus.ProjectedMissed
                    }

                    val defaultTarget = when (val m = habit.measurement) {
                        is com.habit1.app.domain.model.MeasurementType.BooleanChoice -> 1.0
                        is com.habit1.app.domain.model.MeasurementType.Count -> m.target.toDouble()
                        is com.habit1.app.domain.model.MeasurementType.Duration -> m.targetMinutes.toDouble()
                        is com.habit1.app.domain.model.MeasurementType.Quantity -> m.target
                    }
                    val defaultUnit = when (val m = habit.measurement) {
                        is com.habit1.app.domain.model.MeasurementType.Count -> m.unit
                        is com.habit1.app.domain.model.MeasurementType.Duration -> "mins"
                        is com.habit1.app.domain.model.MeasurementType.Quantity -> m.unit
                        else -> null
                    }

                    val formattedProgress = if (record != null) {
                        if (record.measurementType == "BOOLEAN") {
                            if (record.isCompleted) "Completed" else "Not completed"
                        } else {
                            val actualStr = formatStatValue(record.actualValue)
                            val targetStr = formatStatValue(record.targetValue)
                            val unitStr = record.unit?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
                            val pct = if (record.targetValue > 0.0) {
                                ((record.actualValue / record.targetValue) * 100).toInt()
                            } else {
                                0
                            }
                            "$actualStr / $targetStr$unitStr • $pct%"
                        }
                    } else {
                        when (status) {
                            CalendarDayStatus.ProjectedMissed -> "Missed (Projected)"
                            CalendarDayStatus.ProjectedRest -> "Rest Day (Projected)"
                            CalendarDayStatus.Paused -> "Paused"
                            CalendarDayStatus.Future -> if (selectedDate == today) "Upcoming (Today)" else "Upcoming"
                            else -> "No record"
                        }
                    }

                    HabitDayBreakdownItem(
                        habitId = habit.id,
                        habitName = habit.name,
                        status = status,
                        formattedProgress = formattedProgress,
                        isPartial = isPartial,
                        isCompleted = isCompleted,
                        measurementType = habit.measurement,
                        actualValue = record?.actualValue ?: 0.0,
                        targetValue = record?.targetValue ?: defaultTarget,
                        unit = record?.unit ?: defaultUnit,
                        notes = record?.notes,
                        colorHex = habit.colorHex
                    )
                }
            }

            val goalBreakdown = selectedDayGoals.map { item ->
                val domain = item.toDomain()
                TodayGoalItem(
                    id = domain.id,
                    title = domain.title,
                    isCompleted = domain.isCompleted,
                    notes = domain.notes,
                    subtasks = domain.subtasks.map { s ->
                        TodaySubtaskItem(
                            id = s.id,
                            title = s.title,
                            isCompleted = s.isCompleted,
                            displayOrder = s.displayOrder
                        )
                    }
                )
            }

            val habitRate = if (monthHabitScheduledDays > 0) {
                ((monthHabitCompletions.toDouble() / monthHabitScheduledDays.toDouble()) * 100.0).toFloat().coerceIn(0.0f, 100.0f)
            } else 0.0f

            val goalRate = if (monthTotalGoals > 0) {
                ((monthCompletedGoals.toDouble() / monthTotalGoals.toDouble()) * 100.0).toFloat().coerceIn(0.0f, 100.0f)
            } else 0.0f

            HistoryUiState(
                viewMode = viewMode,
                selectedYear = year,
                selectedMonth = selectedMonth,
                formattedMonth = selectedMonth.format(monthFormatter),
                selectedDate = selectedDate,
                calendarDays = calendarDays,
                selectedDateBreakdown = SelectedDateBreakdown(
                    date = selectedDate,
                    formattedDate = selectedDate.format(dateFormatter),
                    habits = habitBreakdown,
                    goals = goalBreakdown,
                    dailyReview = selectedDayReview?.toDomain(),
                    historicalGoalAggregate = if (selectedDayAggregate != null && selectedDayGoals.none { it.goal.isCompleted }) selectedDayAggregate else null
                ),
                monthSummary = MonthSummary(
                    totalHabitCompletions = monthHabitCompletions,
                    totalHabitScheduledDays = monthHabitScheduledDays,
                    habitCompletionRate = habitRate,
                    totalGoals = monthTotalGoals,
                    completedGoals = monthCompletedGoals,
                    goalCompletionRate = goalRate,
                    daysWithCompletions = monthDaysWithCompletions,
                    daysInMonth = selectedMonth.lengthOfMonth()
                ),
                yearlyOverview = yearlyOverview,
                isLoading = false,
                userMessage = message
            )
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HistoryUiState(
            viewMode = HistoryViewMode.MONTH,
            selectedYear = today.year,
            selectedMonth = YearMonth.from(today),
            formattedMonth = YearMonth.from(today).format(monthFormatter),
            selectedDate = today,
            isLoading = true
        )
    )

    fun onEvent(event: HistoryUiEvent) {
        scope.launch {
            when (event) {
                is HistoryUiEvent.SelectDate -> {
                    selectedDateFlow.value = event.date
                    val ym = YearMonth.from(event.date)
                    if (selectedMonthFlow.value != ym) {
                        selectedMonthFlow.value = ym
                        selectedYearFlow.value = ym.year
                    }
                }
                is HistoryUiEvent.PreviousMonth -> {
                    val prev = selectedMonthFlow.value.minusMonths(1)
                    selectedMonthFlow.value = prev
                    selectedYearFlow.value = prev.year
                    selectedDateFlow.value = if (prev == YearMonth.from(today)) today else prev.atDay(1)
                }
                is HistoryUiEvent.NextMonth -> {
                    val next = selectedMonthFlow.value.plusMonths(1)
                    selectedMonthFlow.value = next
                    selectedYearFlow.value = next.year
                    selectedDateFlow.value = if (next == YearMonth.from(today)) today else next.atDay(1)
                }
                is HistoryUiEvent.JumpToToday -> {
                    selectedYearFlow.value = today.year
                    selectedMonthFlow.value = YearMonth.from(today)
                    selectedDateFlow.value = today
                    viewModeFlow.value = HistoryViewMode.MONTH
                }
                is HistoryUiEvent.PreviousYear -> {
                    val newYear = selectedYearFlow.value - 1
                    selectedYearFlow.value = newYear
                    val newYm = YearMonth.of(newYear, selectedMonthFlow.value.month)
                    selectedMonthFlow.value = newYm
                    selectedDateFlow.value = if (newYm == YearMonth.from(today)) today else newYm.atDay(1)
                }
                is HistoryUiEvent.NextYear -> {
                    val newYear = selectedYearFlow.value + 1
                    selectedYearFlow.value = newYear
                    val newYm = YearMonth.of(newYear, selectedMonthFlow.value.month)
                    selectedMonthFlow.value = newYm
                    selectedDateFlow.value = if (newYm == YearMonth.from(today)) today else newYm.atDay(1)
                }
                is HistoryUiEvent.SelectYear -> {
                    selectedYearFlow.value = event.year
                    val newYm = YearMonth.of(event.year, selectedMonthFlow.value.month)
                    selectedMonthFlow.value = newYm
                    selectedDateFlow.value = if (newYm == YearMonth.from(today)) today else newYm.atDay(1)
                }
                is HistoryUiEvent.JumpToCurrentYear -> {
                    selectedYearFlow.value = today.year
                    selectedMonthFlow.value = YearMonth.from(today)
                    selectedDateFlow.value = today
                }
                is HistoryUiEvent.ToggleViewMode -> {
                    viewModeFlow.value = event.mode
                    if (event.mode == HistoryViewMode.MONTH && selectedMonthFlow.value == YearMonth.from(today)) {
                        selectedDateFlow.value = today
                    }
                }
                is HistoryUiEvent.SelectMonthFromYear -> {
                    selectedYearFlow.value = event.yearMonth.year
                    selectedMonthFlow.value = event.yearMonth
                    selectedDateFlow.value = if (event.yearMonth == YearMonth.from(today)) today else event.yearMonth.atDay(1)
                    viewModeFlow.value = HistoryViewMode.MONTH
                }
                is HistoryUiEvent.MoveGoalToToday -> {
                    val todayStr = DateTimeUtils.formatDate(today)
                    val nextOrder = dailyGoalRepository.getGoalsForDate(todayStr).size
                    dailyGoalRepository.moveGoalDate(event.goalId, todayStr, nextOrder)
                    userMessageFlow.value = "Moved goal back to Today"
                }
                is HistoryUiEvent.DismissMessage -> {
                    userMessageFlow.value = null
                }
                // Phase 2: Historical record editing actions
                is HistoryUiEvent.CompleteToTarget -> {
                    recordHabitProgress.markCompleted(event.habitId, event.date, zoneId)
                }
                is HistoryUiEvent.SetHabitValue -> {
                    recordHabitProgress.setActualValue(event.habitId, event.date, event.value, zoneId)
                }
                is HistoryUiEvent.MarkSkipped -> {
                    recordHabitProgress.markSkipped(event.habitId, event.date, event.notes, zoneId)
                }
                is HistoryUiEvent.MarkMissed -> {
                    recordHabitProgress.markMissed(event.habitId, event.date, event.notes, zoneId)
                }
                is HistoryUiEvent.ClearRecord -> {
                    recordHabitProgress.clearRecord(event.habitId, event.date, zoneId)
                }
                is HistoryUiEvent.SaveNotes -> {
                    val dateStr = DateTimeUtils.formatDate(event.date)
                    val existing = habitRecordRepository.getRecord(event.habitId, dateStr)
                    val trimmedNotes = event.notes?.trim()?.ifBlank { null }
                    if (existing != null) {
                        habitRecordRepository.recordProgress(existing.copy(notes = trimmedNotes))
                    } else {
                        recordHabitProgress.markMissed(event.habitId, event.date, notes = trimmedNotes, zoneId = zoneId)
                    }
                }
            }
        }
    }

    private fun formatStatValue(value: Double): String {
        return if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            "%.1f".format(Locale.US, value)
        }
    }

    class Factory(
        private val habitRepository: HabitRepository,
        private val habitRecordRepository: HabitRecordRepository,
        private val dailyGoalRepository: DailyGoalRepository,
        private val dailyReviewRepository: DailyReviewRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(HistoryViewModel::class.java)) {
                return HistoryViewModel(
                    habitRepository = habitRepository,
                    habitRecordRepository = habitRecordRepository,
                    dailyGoalRepository = dailyGoalRepository,
                    dailyReviewRepository = dailyReviewRepository
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}

