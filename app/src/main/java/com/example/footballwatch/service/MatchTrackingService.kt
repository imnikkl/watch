package com.example.footballwatch.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.footballwatch.data.ExerciseRepository
import com.example.footballwatch.data.HealthConnectManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Foreground service of type "health" that keeps the match session alive while the
 * screen is off / the app is backgrounded. It doesn't own the metrics — the singleton
 * [ExerciseRepository] does — it just guarantees our process stays scheduled and shows
 * the ongoing notification the system requires for long sensor sessions.
 */
class MatchTrackingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repo by lazy { ExerciseRepository.getInstance(this) }
    private val healthConnect by lazy { HealthConnectManager(this) }
    private var sessionStart: Instant? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startedAutomatically = intent.getBooleanExtra(EXTRA_AUTO, false)
                isRunning = true
                sessionStart = Instant.now()
                startAsForeground(auto = startedAutomatically)
                scope.launch { repo.start() }
            }
            ACTION_PAUSE -> scope.launch { repo.pause() }
            ACTION_RESUME -> scope.launch { repo.resume() }
            ACTION_STOP -> {
                scope.launch {
                    repo.stop()
                    delay(1500)            // let Health Services flush final metrics
                    saveToHealthConnect()  // persist regardless of whether the UI is alive
                    stopForegroundCompat()
                    stopSelf()
                }
            }
        }
        // If the system kills us under memory pressure, recreate without a stale intent.
        return START_STICKY
    }

    private suspend fun saveToHealthConnect() {
        val start = sessionStart ?: return
        if (healthConnect.isAvailable() && healthConnect.hasAllPermissions()) {
            runCatching {
                healthConnect.saveMatch(
                    start = start,
                    end = Instant.now(),
                    metrics = repo.metrics.value,
                    heartRateSamples = repo.heartRateSamples(),
                )
            }
        }
        sessionStart = null
    }

    private fun startAsForeground(auto: Boolean) {
        createChannel()
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(if (auto) "Fotbal detectat automat" else "Meci în desfășurare")
            .setContentText("Înregistrez puls, GPS și efort")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(true)
        }
    }

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Sesiune fotbal",
                    NotificationManager.IMPORTANCE_LOW,
                )
            )
        }
    }

    override fun onDestroy() {
        isRunning = false
        startedAutomatically = false
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.footballwatch.START"
        const val ACTION_PAUSE = "com.example.footballwatch.PAUSE"
        const val ACTION_RESUME = "com.example.footballwatch.RESUME"
        const val ACTION_STOP = "com.example.footballwatch.STOP"
        private const val EXTRA_AUTO = "extra_auto"
        private const val CHANNEL_ID = "match_tracking"
        private const val NOTIFICATION_ID = 1

        /** True while a session is active — the detector checks this to avoid double-starts. */
        @Volatile
        var isRunning = false
            private set

        /** True if the running session was auto-detected (so it may also auto-stop). */
        @Volatile
        var startedAutomatically = false
            private set

        fun start(context: Context, auto: Boolean = false) {
            val intent = Intent(context, MatchTrackingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_AUTO, auto)
            context.startForegroundService(intent)
        }

        fun startAuto(context: Context) = start(context, auto = true)

        private fun send(context: Context, action: String) {
            val intent = Intent(context, MatchTrackingService::class.java).setAction(action)
            context.startService(intent)
        }

        fun pause(context: Context) = send(context, ACTION_PAUSE)
        fun resume(context: Context) = send(context, ACTION_RESUME)
        fun stop(context: Context) = send(context, ACTION_STOP)
    }
}
