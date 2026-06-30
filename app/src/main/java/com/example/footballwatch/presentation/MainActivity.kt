package com.example.footballwatch.presentation

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.example.footballwatch.data.PassiveMonitoringManager
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.TimeText
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MatchViewModel by viewModels()

    // Runtime sensor/location permissions (separate from Health Connect's permission flow).
    private val sensorPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* user choices handled lazily when starting the match */ }

    private val healthConnectPermissions by lazy {
        registerForActivityResult(viewModel.healthConnect.permissionContract()) { /* granted set */ }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        sensorPermissions.launch(
            arrayOf(
                Manifest.permission.BODY_SENSORS,
                Manifest.permission.ACTIVITY_RECOGNITION,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        )

        // Ask for Health Connect write permissions up front if the provider is installed.
        lifecycleScope.launch {
            if (viewModel.healthConnect.isAvailable() &&
                !viewModel.healthConnect.hasAllPermissions()
            ) {
                healthConnectPermissions.launch(viewModel.healthConnect.permissions)
            }
        }

        // Arm always-on auto-detection so the app starts a match on its own when it
        // sees you exercising. Registering again is harmless (idempotent).
        lifecycleScope.launch {
            runCatching { PassiveMonitoringManager(applicationContext).register() }
        }

        setContent {
            MaterialTheme {
                Scaffold(timeText = { TimeText() }) {
                    MatchScreen(viewModel)
                }
            }
        }
    }
}
