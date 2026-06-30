package com.example.footballwatch.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Raw-accelerometer processing for football-specific metrics that Health Services
 * doesn't give you directly:
 *
 *  - **accelerations**: hard changes of pace (accel or decel) — rising edges above
 *    [ACCEL_THRESHOLD] m/s², debounced so one burst isn't counted many times.
 *  - **highIntensityEfforts**: events above the higher [HI_THRESHOLD].
 *  - **playerLoad**: a Catapult-style accumulated load — the per-sample jerk
 *    (vector change between consecutive samples) summed over the match.
 *
 * Uses TYPE_LINEAR_ACCELERATION (gravity already removed) when available; otherwise
 * falls back to TYPE_ACCELEROMETER. Values are intentionally simple heuristics —
 * calibrate the thresholds against your own data.
 */
class AccelerometerTracker(context: Context) : SensorEventListener {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val sensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val usesRawAccelerometer =
        sensor?.type == Sensor.TYPE_ACCELEROMETER

    private val _metrics = MutableStateFlow(AccelMetrics())
    val metrics: StateFlow<AccelMetrics> = _metrics

    // previous sample (for jerk / player load)
    private var px = 0f
    private var py = 0f
    private var pz = 0f
    private var hasPrev = false

    // debounce so a single sprint start doesn't inflate the count
    private var lastAccelEventNanos = 0L
    private var lastHiEventNanos = 0L

    /**
     * @param resetMetrics true at match start (zero the totals); false on resume after a
     *        halftime pause (keep first-half totals, just re-baseline the sample state).
     */
    fun start(resetMetrics: Boolean = true) {
        if (resetMetrics) _metrics.value = AccelMetrics()
        // Always drop the previous sample so the break doesn't produce a giant fake jerk.
        hasPrev = false
        lastAccelEventNanos = 0L
        lastHiEventNanos = 0L
        val s = sensor ?: return
        // ~50 Hz; high enough to catch sharp changes, low enough on battery.
        sensorManager.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        var x = event.values[0]
        var y = event.values[1]
        var z = event.values[2]

        // If we only have the raw accelerometer, subtract gravity with a cheap high-pass.
        if (usesRawAccelerometer) {
            gravity[0] = ALPHA * gravity[0] + (1 - ALPHA) * x
            gravity[1] = ALPHA * gravity[1] + (1 - ALPHA) * y
            gravity[2] = ALPHA * gravity[2] + (1 - ALPHA) * z
            x -= gravity[0]; y -= gravity[1]; z -= gravity[2]
        }

        val magnitude = sqrt(x * x + y * y + z * z)

        // --- player load: accumulate the change vs the previous sample ---
        var loadDelta = 0.0
        if (hasPrev) {
            val dx = x - px; val dy = y - py; val dz = z - pz
            loadDelta = sqrt((dx * dx + dy * dy + dz * dz).toDouble()) / LOAD_SCALE
        }
        px = x; py = y; pz = z; hasPrev = true

        val now = event.timestamp // nanoseconds, monotonic
        val accelEvent = magnitude >= ACCEL_THRESHOLD &&
            (now - lastAccelEventNanos) > DEBOUNCE_NANOS
        val hiEvent = magnitude >= HI_THRESHOLD &&
            (now - lastHiEventNanos) > DEBOUNCE_NANOS
        if (accelEvent) lastAccelEventNanos = now
        if (hiEvent) lastHiEventNanos = now

        _metrics.update { prev ->
            prev.copy(
                accelerations = prev.accelerations + if (accelEvent) 1 else 0,
                highIntensityEfforts = prev.highIntensityEfforts + if (hiEvent) 1 else 0,
                playerLoad = prev.playerLoad + loadDelta,
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) { /* no-op */ }

    private val gravity = floatArrayOf(0f, 0f, 0f)

    companion object {
        private const val ALPHA = 0.8f               // high-pass smoothing for gravity removal
        private const val ACCEL_THRESHOLD = 3.5f     // m/s² — change of pace
        private const val HI_THRESHOLD = 5.5f        // m/s² — high-intensity effort
        private const val DEBOUNCE_NANOS = 800_000_000L // 0.8 s between counted events
        private const val LOAD_SCALE = 100.0         // keeps playerLoad in a readable range
    }
}
