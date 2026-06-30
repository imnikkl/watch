package com.example.footballwatch.data

import android.content.Context
import android.util.Log
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.PassiveListenerConfig
import com.example.footballwatch.service.FootballDetectionService
import kotlinx.coroutines.guava.await

/**
 * Registers an always-on passive listener with Health Services. The system (not us)
 * keeps it alive cheaply and wakes [FootballDetectionService] when it has new heart-rate
 * data or when it detects the user has started exercising — that's our auto-start signal.
 *
 * Passive monitoring is battery-optimized by the platform, so this can run 24/7.
 */
class PassiveMonitoringManager(context: Context) {

    private val client = HealthServices.getClient(context).passiveMonitoringClient

    private val config = PassiveListenerConfig.builder()
        .setDataTypes(setOf(DataType.HEART_RATE_BPM))
        // Lets the system report UserActivityState (incl. "user started exercising").
        .setShouldUserActivityInfoBeRequested(true)
        .build()

    /** True if the watch supports passive HR — the data type our detection relies on. */
    suspend fun isSupported(): Boolean = try {
        val caps = client.getCapabilitiesAsync().await()
        DataType.HEART_RATE_BPM in caps.supportedDataTypesPassiveMonitoring
    } catch (e: Exception) {
        Log.e(TAG, "Capability check failed", e)
        false
    }

    suspend fun register() {
        try {
            client.setPassiveListenerServiceAsync(
                FootballDetectionService::class.java,
                config,
            ).await()
            Log.d(TAG, "Passive auto-detection registered")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register passive listener", e)
        }
    }

    suspend fun unregister() {
        try {
            client.clearPassiveListenerServiceAsync().await()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear passive listener", e)
        }
    }

    companion object {
        private const val TAG = "PassiveMonitoring"
    }
}
