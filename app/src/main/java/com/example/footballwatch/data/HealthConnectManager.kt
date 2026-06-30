package com.example.footballwatch.data

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import java.time.Instant
import java.time.ZoneOffset

/**
 * Persists a finished match into Health Connect. Samsung Health on the Watch 8
 * syncs from Health Connect, so once written here the session shows up in Samsung
 * Health automatically — no Samsung partner SDK required.
 */
class HealthConnectManager(private val context: Context) {

    val permissions: Set<String> = setOf(
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(HeartRateRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
        HealthPermission.getWritePermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class),
    )

    fun isAvailable(): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(context) }

    /** Build the Intent used to request Health Connect permissions from an Activity. */
    fun permissionContract() = PermissionController.createRequestPermissionResultContract()

    suspend fun hasAllPermissions(): Boolean =
        client.permissionController.getGrantedPermissions().containsAll(permissions)

    /**
     * Writes the session + summary records. HR is stored as a single-sample series
     * (avg + max) for simplicity; swap in a real series if you buffer per-second samples.
     */
    suspend fun saveMatch(
        start: Instant,
        end: Instant,
        metrics: MatchMetrics,
        heartRateSamples: List<HrSample> = emptyList(),
    ) {
        val zone = ZoneOffset.systemDefault().rules.getOffset(start)
        val records = buildList {
            add(
                ExerciseSessionRecord(
                    startTime = start,
                    startZoneOffset = zone,
                    endTime = end,
                    endZoneOffset = zone,
                    exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_SOCCER,
                    title = "Meci fotbal",
                )
            )
            if (metrics.distanceMeters > 0) {
                add(
                    DistanceRecord(
                        startTime = start, startZoneOffset = zone,
                        endTime = end, endZoneOffset = zone,
                        distance = Length.meters(metrics.distanceMeters),
                    )
                )
            }
            if (metrics.activeCalories > 0) {
                add(
                    TotalCaloriesBurnedRecord(
                        startTime = start, startZoneOffset = zone,
                        endTime = end, endZoneOffset = zone,
                        energy = Energy.kilocalories(metrics.activeCalories),
                    )
                )
            }
            if (metrics.steps > 0) {
                add(
                    StepsRecord(
                        startTime = start, startZoneOffset = zone,
                        endTime = end, endZoneOffset = zone,
                        count = metrics.steps,
                    )
                )
            }
            // Real HR time-series → Samsung Health shows an actual graph, not a flat line.
            // Keep only samples inside [start, end] and sorted; Health Connect rejects
            // out-of-range or empty series.
            val series = heartRateSamples
                .filter { !it.time.isBefore(start) && !it.time.isAfter(end) }
                .sortedBy { it.time }
                .map { HeartRateRecord.Sample(it.time, it.bpm) }
            if (series.isNotEmpty()) {
                add(
                    HeartRateRecord(
                        startTime = series.first().time, startZoneOffset = zone,
                        endTime = series.last().time, endZoneOffset = zone,
                        samples = series,
                    )
                )
            } else if (metrics.maxHeartRateBpm > 0) {
                // Fallback: at least record the max if we somehow collected no series.
                add(
                    HeartRateRecord(
                        startTime = start, startZoneOffset = zone,
                        endTime = end, endZoneOffset = zone,
                        samples = listOf(HeartRateRecord.Sample(end, metrics.maxHeartRateBpm.toLong())),
                    )
                )
            }
        }
        try {
            client.insertRecords(records)
            Log.d(TAG, "Saved ${records.size} records to Health Connect")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write to Health Connect", e)
            throw e
        }
    }

    companion object {
        private const val TAG = "HealthConnectManager"
    }
}
