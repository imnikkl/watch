package com.example.footballwatch.data

import android.content.Context
import android.util.Log
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import androidx.health.services.client.data.LocationAvailability
import androidx.health.services.client.endExercise
import androidx.health.services.client.getCapabilities
import androidx.health.services.client.pauseExercise
import androidx.health.services.client.resumeExercise
import androidx.health.services.client.startExercise
import java.time.Instant
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * Owns a single ExerciseType.SOCCER session and merges Health Services metrics
 * (HR, GPS, distance, speed, calories) with accelerometer-derived football metrics.
 *
 * Process-wide singleton: the foreground service and the ViewModel must observe the
 * SAME instance, otherwise we'd register two ExerciseClients for one session.
 */
class ExerciseRepository private constructor(context: Context) {

    private val exerciseClient = HealthServices.getClient(context).exerciseClient
    private val accelerometer = AccelerometerTracker(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _hsMetrics = MutableStateFlow(MatchMetrics())

    private val _gpsReady = MutableStateFlow(false)
    val gpsReady: StateFlow<Boolean> = _gpsReady

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused

    // HR time-series for Health Connect. Written from the binder-thread callback,
    // read (snapshotted) from the main thread → keep it synchronized.
    private val hrSamples = Collections.synchronizedList(mutableListOf<HrSample>())

    /** Combined live view: Health Services fields + accelerometer fields. */
    val metrics: StateFlow<MatchMetrics> =
        combine(_hsMetrics, accelerometer.metrics) { hs, accel ->
            hs.copy(
                accelerations = accel.accelerations,
                highIntensityEfforts = accel.highIntensityEfforts,
                playerLoad = accel.playerLoad,
            )
        }.stateIn(scope, SharingStarted.Eagerly, MatchMetrics())

    private val dataTypes = setOf(
        DataType.HEART_RATE_BPM,
        DataType.DISTANCE_TOTAL,
        DataType.SPEED,
        DataType.CALORIES_ACTIVE_TOTAL,
        DataType.STEPS_TOTAL,
        DataType.LOCATION,
    )

    private val callback = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            val latest = update.latestMetrics
            val activeDuration = update.activeDurationCheckpoint?.activeDuration

            val hr = latest.getData(DataType.HEART_RATE_BPM).lastOrNull()?.value?.toInt()
            // Keep every valid HR reading for the Health Connect time-series.
            if (hr != null && hr in 30..240) {
                hrSamples.add(HrSample(Instant.now(), hr.toLong()))
            }
            val distance = latest.getData(DataType.DISTANCE_TOTAL).lastOrNull()?.value
            val speed = latest.getData(DataType.SPEED).lastOrNull()?.value
            val calories = latest.getData(DataType.CALORIES_ACTIVE_TOTAL).lastOrNull()?.value
            val steps = latest.getData(DataType.STEPS_TOTAL).lastOrNull()?.value

            _hsMetrics.update { prev ->
                val newSpeed = speed ?: prev.speedMps
                val crossedUp = prev.speedMps < MatchMetrics.SPRINT_SPEED_MPS &&
                    newSpeed >= MatchMetrics.SPRINT_SPEED_MPS
                val newHr = hr ?: prev.heartRateBpm
                prev.copy(
                    heartRateBpm = newHr,
                    maxHeartRateBpm = maxOf(prev.maxHeartRateBpm, newHr),
                    distanceMeters = distance ?: prev.distanceMeters,
                    speedMps = newSpeed,
                    activeCalories = calories ?: prev.activeCalories,
                    steps = steps ?: prev.steps,
                    sprintCount = prev.sprintCount + if (crossedUp) 1 else 0,
                    elapsedSeconds = activeDuration?.seconds ?: prev.elapsedSeconds,
                )
            }
        }

        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) { /* not used */ }

        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {
            if (availability is LocationAvailability) {
                _gpsReady.value = availability == LocationAvailability.ACQUIRED
            }
        }

        override fun onRegistered() { Log.d(TAG, "Exercise callback registered") }
        override fun onRegistrationFailed(throwable: Throwable) {
            Log.e(TAG, "Callback registration failed", throwable)
        }
    }

    suspend fun isSoccerSupported(): Boolean = try {
        ExerciseType.SOCCER in exerciseClient.getCapabilities().supportedExerciseTypes
    } catch (e: Exception) {
        Log.e(TAG, "Capability check failed", e)
        false
    }

    suspend fun start() {
        _hsMetrics.value = MatchMetrics()
        _paused.value = false
        hrSamples.clear()
        accelerometer.start()
        val config = ExerciseConfig.builder(ExerciseType.SOCCER)
            .setDataTypes(dataTypes)
            .setIsAutoPauseAndResumeEnabled(false)
            .setIsGpsEnabled(true)
            .build()
        exerciseClient.setUpdateCallback(callback)
        exerciseClient.startExercise(config)
    }

    suspend fun pause() {
        try {
            exerciseClient.pauseExercise()
            accelerometer.stop()   // don't accrue load during the break
            _paused.value = true
        } catch (e: Exception) {
            Log.e(TAG, "pauseExercise failed", e)
        }
    }

    suspend fun resume() {
        try {
            exerciseClient.resumeExercise()
            accelerometer.start(resetMetrics = false)
            _paused.value = false
        } catch (e: Exception) {
            Log.e(TAG, "resumeExercise failed", e)
        }
    }

    suspend fun stop() {
        accelerometer.stop()
        _paused.value = false
        try {
            exerciseClient.endExercise()
        } catch (e: Exception) {
            Log.e(TAG, "endExercise failed", e)
        }
    }

    /** Snapshot of the HR series collected so far (safe to call from any thread). */
    fun heartRateSamples(): List<HrSample> = synchronized(hrSamples) { hrSamples.toList() }

    companion object {
        private const val TAG = "ExerciseRepository"

        @Volatile
        private var INSTANCE: ExerciseRepository? = null

        fun getInstance(context: Context): ExerciseRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: ExerciseRepository(context.applicationContext).also { INSTANCE = it }
            }
    }
}
