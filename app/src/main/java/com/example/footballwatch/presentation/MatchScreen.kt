package com.example.footballwatch.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.example.footballwatch.data.MatchMetrics
import com.example.footballwatch.data.MatchState

@Composable
fun MatchScreen(viewModel: MatchViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val metrics by viewModel.metrics.collectAsStateWithLifecycle()
    val gpsReady by viewModel.gpsReady.collectAsStateWithLifecycle()
    val paused by viewModel.paused.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when (state) {
            MatchState.IDLE -> IdleView(onStart = viewModel::startMatch)
            MatchState.ACTIVE -> ActiveView(
                metrics = metrics,
                gpsReady = gpsReady,
                paused = paused,
                onPause = viewModel::pauseMatch,
                onResume = viewModel::resumeMatch,
                onStop = viewModel::stopMatch,
            )
            MatchState.ENDED -> EndedView(metrics, onDone = viewModel::reset)
        }
    }
}

@Composable
private fun IdleView(onStart: () -> Unit) {
    Text("Fotbal", style = MaterialTheme.typography.title2)
    Spacer(Modifier.height(8.dp))
    Button(onClick = onStart) { Text("Start meci") }
}

@Composable
private fun ActiveView(
    metrics: MatchMetrics,
    gpsReady: Boolean,
    paused: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    Text(formatClock(metrics.elapsedSeconds), style = MaterialTheme.typography.title1)
    when {
        paused -> Text("⏸ Pauză", style = MaterialTheme.typography.caption1, textAlign = TextAlign.Center)
        !gpsReady -> Text("Caut GPS…", style = MaterialTheme.typography.caption2, textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(6.dp))
    Metric("❤", "${metrics.heartRateBpm} bpm")
    Metric("📏", "%.2f km".format(metrics.distanceKm))
    Metric("⚡", "%.1f km/h".format(metrics.speedKmh))
    Metric("🏃", "${metrics.sprintCount} sprinturi")
    Metric("💥", "${metrics.accelerations} accel")
    Metric("📊", "%.0f load".format(metrics.playerLoad))
    Metric("🔥", "%.0f kcal".format(metrics.activeCalories))
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = if (paused) onResume else onPause) {
            Text(if (paused) "▶" else "⏸")
        }
        Button(
            onClick = onStop,
            colors = androidx.wear.compose.material.ButtonDefaults.secondaryButtonColors(),
        ) { Text("Stop") }
    }
}

@Composable
private fun EndedView(metrics: MatchMetrics, onDone: () -> Unit) {
    Text("Final", style = MaterialTheme.typography.title2)
    Metric("📏", "%.2f km".format(metrics.distanceKm))
    Metric("❤ max", "${metrics.maxHeartRateBpm} bpm")
    Metric("🏃", "${metrics.sprintCount} sprinturi")
    Metric("💥", "${metrics.accelerations} accel")
    Metric("⚡", "${metrics.highIntensityEfforts} HIE")
    Metric("📊", "%.0f load".format(metrics.playerLoad))
    Text(
        "Salvat în Health Connect → Samsung Health",
        style = MaterialTheme.typography.caption3,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(6.dp))
    Button(onClick = onDone) { Text("OK") }
}

@Composable
private fun Metric(label: String, value: String) {
    Chip(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        onClick = {},
        colors = ChipDefaults.secondaryChipColors(),
        label = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label)
                Text(value)
            }
        },
    )
}

private fun formatClock(totalSeconds: Long): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}
