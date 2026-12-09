package com.habit1.app.platform.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.feature.ExperimentalFeatureAvailabilityApi
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.LocalDate
import java.time.ZoneId

enum class HealthConnectAvailability {
    AVAILABLE,
    NOT_INSTALLED,
    UPDATE_REQUIRED,
    NOT_SUPPORTED
}

sealed interface StepReadResult {
    data class Success(val steps: Long) : StepReadResult
    data class Unavailable(val availability: HealthConnectAvailability) : StepReadResult
    data object PermissionDenied : StepReadResult
    data object BackgroundPermissionDenied : StepReadResult
    data class Failure(val message: String) : StepReadResult
}

interface HealthConnectStepClient {
    fun getSdkStatus(): HealthConnectAvailability
    suspend fun hasStepPermission(): Boolean
    suspend fun hasBackgroundReadPermission(): Boolean
    fun getRequiredPermissions(): Set<String>
    suspend fun readAggregatedSteps(
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): StepReadResult

    suspend fun readSleepMinutes(
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? = null

    suspend fun readExerciseMinutes(
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? = null
}

class AndroidHealthConnectStepClient(
    private val context: Context
) : HealthConnectStepClient {

    companion object {
        const val SAMSUNG_HEALTH_PACKAGE = "com.sec.android.app.shealth"
        val STEP_READ_PERMISSION: String = HealthPermission.getReadPermission(StepsRecord::class)
        val SLEEP_READ_PERMISSION: String = HealthPermission.getReadPermission(SleepSessionRecord::class)
        val EXERCISE_READ_PERMISSION: String = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
        val BACKGROUND_READ_PERMISSION: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
    }

    override fun getSdkStatus(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                // Distinguish between not installed and update required if needed; both route to Play Store / update
                HealthConnectAvailability.UPDATE_REQUIRED
            }
            else -> HealthConnectAvailability.NOT_SUPPORTED
        }
    }

    private fun getClientOrNull(): HealthConnectClient? {
        if (getSdkStatus() != HealthConnectAvailability.AVAILABLE) return null
        return try {
            HealthConnectClient.getOrCreate(context)
        } catch (_: Exception) {
            null
        }
    }

    @OptIn(ExperimentalFeatureAvailabilityApi::class)
    override fun getRequiredPermissions(): Set<String> {
        val client = getClientOrNull()
        val supportsBackground = try {
            client?.features?.getFeatureStatus(
                HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND
            ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        } catch (_: Exception) {
            false
        }
        return if (supportsBackground) {
            setOf(STEP_READ_PERMISSION, SLEEP_READ_PERMISSION, EXERCISE_READ_PERMISSION, BACKGROUND_READ_PERMISSION)
        } else {
            setOf(STEP_READ_PERMISSION, SLEEP_READ_PERMISSION, EXERCISE_READ_PERMISSION)
        }
    }

    override suspend fun hasStepPermission(): Boolean {
        val client = getClientOrNull() ?: return false
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            STEP_READ_PERMISSION in granted
        } catch (_: Exception) {
            false
        }
    }

    @OptIn(ExperimentalFeatureAvailabilityApi::class)
    override suspend fun hasBackgroundReadPermission(): Boolean {
        val client = getClientOrNull() ?: return false
        return try {
            val supportsBackground = client.features.getFeatureStatus(
                HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND
            ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
            if (!supportsBackground) {
                // On older Health Connect versions without separate background permission, foreground permission suffices
                return hasStepPermission()
            }
            val granted = client.permissionController.getGrantedPermissions()
            BACKGROUND_READ_PERMISSION in granted
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun readAggregatedSteps(
        date: LocalDate,
        zoneId: ZoneId
    ): StepReadResult {
        val availability = getSdkStatus()
        if (availability != HealthConnectAvailability.AVAILABLE) {
            return StepReadResult.Unavailable(availability)
        }

        val client = getClientOrNull()
            ?: return StepReadResult.Unavailable(HealthConnectAvailability.NOT_SUPPORTED)

        return try {
            val granted = client.permissionController.getGrantedPermissions()
            if (STEP_READ_PERMISSION !in granted) {
                return StepReadResult.PermissionDenied
            }

            val startTime = date.atStartOfDay(zoneId).toInstant()
            val endTime = date.plusDays(1).atStartOfDay(zoneId).toInstant()
            val timeRange = TimeRangeFilter.between(startTime, endTime)

            // Prefer Samsung Health's own DataOrigin to prevent double-counting with
            // Android's on-device step sensor when both write to Health Connect.
            val samsungResponse = client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = timeRange,
                    dataOriginFilter = setOf(DataOrigin(SAMSUNG_HEALTH_PACKAGE))
                )
            )
            val samsungSteps = samsungResponse[StepsRecord.COUNT_TOTAL]
            if (samsungSteps != null && samsungSteps > 0L) {
                return StepReadResult.Success(samsungSteps)
            }

            // Fallback to general aggregated steps if Samsung Health has no records for this date
            val response = client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = timeRange
                )
            )
            val totalSteps = (response[StepsRecord.COUNT_TOTAL] ?: 0L).coerceAtLeast(0L)
            StepReadResult.Success(totalSteps)
        } catch (e: SecurityException) {
            val msg = e.message.orEmpty()
            if (msg.contains("background", ignoreCase = true)) {
                StepReadResult.BackgroundPermissionDenied
            } else {
                StepReadResult.PermissionDenied
            }
        } catch (e: Exception) {
            StepReadResult.Failure(e.message ?: "Failed to read steps from Health Connect")
        }
    }

    override suspend fun readSleepMinutes(date: LocalDate, zoneId: ZoneId): Long? {
        val client = getClientOrNull() ?: return null
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            if (SLEEP_READ_PERMISSION !in granted) return null

            val startTime = date.minusDays(1).atTime(18, 0).atZone(zoneId).toInstant()
            val endTime = date.atTime(18, 0).atZone(zoneId).toInstant()
            val response = client.aggregate(
                AggregateRequest(
                    metrics = setOf(SleepSessionRecord.SLEEP_DURATION_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime)
                )
            )
            response[SleepSessionRecord.SLEEP_DURATION_TOTAL]?.toMinutes()?.coerceAtLeast(0L)
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun readExerciseMinutes(date: LocalDate, zoneId: ZoneId): Long? {
        val client = getClientOrNull() ?: return null
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            if (EXERCISE_READ_PERMISSION !in granted) return null

            val startTime = date.atStartOfDay(zoneId).toInstant()
            val endTime = date.plusDays(1).atStartOfDay(zoneId).toInstant()
            val response = client.aggregate(
                AggregateRequest(
                    metrics = setOf(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime)
                )
            )
            response[ExerciseSessionRecord.EXERCISE_DURATION_TOTAL]?.toMinutes()?.coerceAtLeast(0L)
        } catch (_: Exception) {
            null
        }
    }
}
