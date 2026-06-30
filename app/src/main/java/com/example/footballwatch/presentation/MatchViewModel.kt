package com.example.footballwatch.presentation

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.footballwatch.data.ExerciseRepository
import com.example.footballwatch.data.HealthConnectManager
import com.example.footballwatch.data.MatchMetrics
import com.example.footballwatch.data.MatchState
import com.example.footballwatch.service.MatchTrackingService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MatchViewModel(app: Application) : AndroidViewModel(app) {

    // Singleton — same instance the foreground service drives.
    private val repo = ExerciseRepository.getInstance(app)
    val healthConnect = HealthConnectManager(app)

    val metrics: StateFlow<MatchMetrics> =
        repo.metrics.stateIn(viewModelScope, SharingStarted.Eagerly, MatchMetrics())

    val gpsReady: StateFlow<Boolean> =
        repo.gpsReady.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val paused: StateFlow<Boolean> =
        repo.paused.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // If a session is already running (e.g. auto-started in the background), reflect it.
    private val _state = MutableStateFlow(
        if (MatchTrackingService.isRunning) MatchState.ACTIVE else MatchState.IDLE
    )
    val state: StateFlow<MatchState> = _state

    fun startMatch() {
        viewModelScope.launch {
            if (!repo.isSoccerSupported()) return@launch
            // The service owns repo.start() + persistence so the session survives screen-off.
            MatchTrackingService.start(getApplication())
            _state.value = MatchState.ACTIVE
        }
    }

    fun pauseMatch() {
        MatchTrackingService.pause(getApplication())
    }

    fun resumeMatch() {
        MatchTrackingService.resume(getApplication())
    }

    fun stopMatch() {
        // The service handles ending the session AND persisting it to Health Connect,
        // so it works even when this screen isn't open (e.g. an auto-detected match).
        MatchTrackingService.stop(getApplication())
        _state.value = MatchState.ENDED
    }

    fun reset() { _state.value = MatchState.IDLE }
}
