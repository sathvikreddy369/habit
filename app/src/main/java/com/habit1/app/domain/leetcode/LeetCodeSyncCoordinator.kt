package com.habit1.app.domain.leetcode

import com.habit1.app.core.util.DateTimeUtils
import com.habit1.app.data.local.db.entity.HabitEntity
import com.habit1.app.data.local.db.entity.HabitRecordEntity
import com.habit1.app.data.local.preferences.UserPreferencesDataStore
import com.habit1.app.data.repository.HabitRecordRepository
import com.habit1.app.data.repository.HabitRepository
import com.habit1.app.domain.model.HabitRecordStatus
import com.habit1.app.platform.network.LeetCodeClient
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@Serializable
data class NetworkAuditEntry(
    val timestampMillis: Long,
    val source: String,
    val status: String,
    val detail: String
)

sealed interface LeetCodeSyncOutcome {
    data class Solved(val title: String, val difficulty: String, val autoMarkedHabit: Boolean) : LeetCodeSyncOutcome
    data class Pending(val title: String, val difficulty: String) : LeetCodeSyncOutcome
    data class SkippedAlreadyDone(val habitName: String) : LeetCodeSyncOutcome
    data object Disabled : LeetCodeSyncOutcome
    data class Failed(val message: String) : LeetCodeSyncOutcome
}

class LeetCodeSyncCoordinator(
    private val habitRepository: HabitRepository,
    private val habitRecordRepository: HabitRecordRepository,
    private val leetCodeClient: LeetCodeClient,
    private val userPreferences: UserPreferencesDataStore
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun findLeetCodeHabit(): HabitEntity? {
        return habitRepository.getActiveHabitsList()
            .filter { !it.isArchived && !it.isPaused && !it.isCurrentlyPaused }
            .firstOrNull {
                it.name.contains("leetcode", ignoreCase = true) ||
                    it.name.contains("potd", ignoreCase = true)
            }
    }

    suspend fun syncToday(
        force: Boolean = false,
        refreshProblem: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMillis: Long = System.currentTimeMillis()
    ): LeetCodeSyncOutcome {
        val prefs = userPreferences.userPreferencesFlow.first()
        if (!force && !prefs.leetcodeSyncEnabled) {
            return LeetCodeSyncOutcome.Disabled
        }

        val today = DateTimeUtils.today(zoneId)
        val todayStr = DateTimeUtils.formatDate(today)
        val lcHabit = findLeetCodeHabit()

        if (!force && !refreshProblem && lcHabit != null) {
            val existing = habitRecordRepository.getRecord(lcHabit.id, todayStr)
            if (existing?.isCompleted == true || existing?.status == HabitRecordStatus.DONE.name) {
                appendAuditLog(
                    NetworkAuditEntry(
                        timestampMillis = nowEpochMillis,
                        source = "LeetCode",
                        status = "SKIPPED",
                        detail = "Already marked Done early (${lcHabit.name})"
                    )
                )
                return LeetCodeSyncOutcome.SkippedAlreadyDone(lcHabit.name)
            }
        }

        val result = leetCodeClient.checkDailyProgress(
            username = prefs.leetcodeUsername,
            targetDate = today,
            zoneId = zoneId
        )

        return result.fold(
            onSuccess = { check ->
                val solved = check.solvedPotdToday
                val statusLabel = if (solved) "SOLVED" else "PENDING"
                userPreferences.updateLeetCodeSyncResult(
                    timestamp = nowEpochMillis,
                    status = statusLabel,
                    potdTitle = check.potd.title,
                    potdDifficulty = check.potd.difficulty,
                    potdSlug = check.potd.titleSlug,
                    potdDate = todayStr,
                    solved = solved
                )

                var autoMarked = false
                if (solved && prefs.leetcodeAutoComplete && lcHabit != null) {
                    val existing = habitRecordRepository.getRecord(lcHabit.id, todayStr)
                    if (existing?.isCompleted == true) {
                        return@fold LeetCodeSyncOutcome.Solved(check.potd.title, check.potd.difficulty, false)
                    }
                    val target = existing?.targetValue ?: lcHabit.targetValue
                    val actual = if (lcHabit.measurementType == "BOOLEAN") 1.0 else maxOf(target, existing?.actualValue ?: target)
                    habitRecordRepository.recordProgress(
                        HabitRecordEntity(
                            id = existing?.id ?: UUID.randomUUID().toString(),
                            habitId = lcHabit.id,
                            date = todayStr,
                            actualValue = actual,
                            targetValue = target,
                            measurementType = lcHabit.measurementType,
                            unit = lcHabit.unit,
                            isCompleted = true,
                            notes = "POTD: ${check.potd.title} (${check.potd.difficulty})",
                            recordedAt = nowEpochMillis,
                            status = HabitRecordStatus.DONE.name,
                            syncSource = "LEETCODE",
                            lastSyncedAt = nowEpochMillis
                        )
                    )
                    autoMarked = true
                }

                appendAuditLog(
                    NetworkAuditEntry(
                        timestampMillis = nowEpochMillis,
                        source = "LeetCode",
                        status = "200 OK",
                        detail = if (solved) "POTD Solved: ${check.potd.title}" else "POTD Pending: ${check.potd.title}"
                    )
                )

                if (solved) {
                    LeetCodeSyncOutcome.Solved(check.potd.title, check.potd.difficulty, autoMarked)
                } else {
                    LeetCodeSyncOutcome.Pending(check.potd.title, check.potd.difficulty)
                }
            },
            onFailure = { err ->
                val msg = err.message ?: "Network error"
                userPreferences.updateLeetCodeSyncResult(
                    timestamp = nowEpochMillis,
                    status = "FAILED",
                    potdTitle = prefs.leetcodeLastPotdTitle,
                    potdDifficulty = prefs.leetcodeLastPotdDifficulty,
                    potdSlug = prefs.leetcodeLastPotdSlug,
                    potdDate = prefs.leetcodeLastPotdDate,
                    solved = prefs.leetcodeLastPotdSolved
                )
                appendAuditLog(
                    NetworkAuditEntry(
                        timestampMillis = nowEpochMillis,
                        source = "LeetCode",
                        status = "ERROR",
                        detail = msg
                    )
                )
                LeetCodeSyncOutcome.Failed(msg)
            }
        )
    }

    private suspend fun appendAuditLog(entry: NetworkAuditEntry) {
        val currentJson = userPreferences.userPreferencesFlow.first().networkAuditLogJson
        val existing = runCatching {
            json.decodeFromString<List<NetworkAuditEntry>>(currentJson)
        }.getOrDefault(emptyList())
        val updated = (listOf(entry) + existing).take(15)
        userPreferences.updateNetworkAuditLogJson(json.encodeToString(updated))
    }
}
