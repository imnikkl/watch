package com.example.footballwatch.service

import android.util.Log
import androidx.health.services.client.PassiveListenerService
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.UserActivityInfo
import androidx.health.services.client.data.UserActivityState

/**
 * Always-on listener the system wakes with passive data. We can't detect "football"
 * specifically — no platform API does — so the heuristic is:
 *
 *   the system reports the user STARTED EXERCISING  +  heart rate is elevated
 *        → auto-start a match session (labelled as football)
 *
 *   the system reports the user is no longer exercising, and the running session was
 *   auto-started → auto-stop it.
 *
 * A manually started match is never auto-stopped. The user can stop an auto session
 * from the watch at any time.
 */
class FootballDetectionService : PassiveListenerService() {

    @Volatile
    private var lastHr = 0.0

    override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
        dataPoints.getData(DataType.HEART_RATE_BPM).lastOrNull()?.let { lastHr = it.value }
    }

    override fun onUserActivityInfoReceived(info: UserActivityInfo) {
        val exercising = info.userActivityState == UserActivityState.USER_ACTIVITY_EXERCISE

        if (exercising && !MatchTrackingService.isRunning) {
            // HR gate cuts false starts on a brisk walk. If we have no recent HR yet,
            // trust the platform's exercise detection alone.
            if (lastHr == 0.0 || lastHr >= AUTO_START_HR) {
                Log.d(TAG, "Auto-starting match (hr=$lastHr)")
                MatchTrackingService.startAuto(this)
            }
        } else if (!exercising &&
            MatchTrackingService.isRunning &&
            MatchTrackingService.startedAutomatically
        ) {
            Log.d(TAG, "Activity ended — auto-stopping match")
            MatchTrackingService.stop(this)
        }
    }

    companion object {
        private const val TAG = "FootballDetection"
        // bpm threshold above which we treat detected exercise as match-intensity
        private const val AUTO_START_HR = 120.0
    }
}
