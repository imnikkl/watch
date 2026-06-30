package com.example.footballwatch.data

/**
 * Live snapshot of the match, updated from Health Services + the accelerometer.
 * Cumulative-since-start except [heartRateBpm] and [speedMps] which are instantaneous.
 */
data class MatchMetrics(
    // --- from Health Services (sensor fusion) ---
    val heartRateBpm: Int = 0,
    val maxHeartRateBpm: Int = 0,
    val distanceMeters: Double = 0.0,
    val speedMps: Double = 0.0,          // current speed in meters/second
    val activeCalories: Double = 0.0,
    val steps: Long = 0,
    val sprintCount: Int = 0,            // GPS-speed based: bursts above SPRINT_SPEED_MPS
    val elapsedSeconds: Long = 0,
    // --- from the accelerometer (football-specific) ---
    val accelerations: Int = 0,          // hard accel/decel events (changes of pace)
    val highIntensityEfforts: Int = 0,   // events above the high-intensity threshold
    val playerLoad: Double = 0.0,        // Catapult-style cumulative load (arbitrary units)
) {
    val distanceKm: Double get() = distanceMeters / 1000.0
    val speedKmh: Double get() = speedMps * 3.6

    companion object {
        /** ~21.6 km/h. Above this we count a sprint. Tune for your level. */
        const val SPRINT_SPEED_MPS = 6.0
    }
}

/** Subset produced by the accelerometer, merged into [MatchMetrics] by the repository. */
data class AccelMetrics(
    val accelerations: Int = 0,
    val highIntensityEfforts: Int = 0,
    val playerLoad: Double = 0.0,
)

/** One heart-rate reading kept for the time-series we write to Health Connect. */
data class HrSample(val time: java.time.Instant, val bpm: Long)

enum class MatchState { IDLE, ACTIVE, ENDED }
