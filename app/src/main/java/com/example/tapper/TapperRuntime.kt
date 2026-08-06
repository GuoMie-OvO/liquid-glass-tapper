package com.example.tapper

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object TapperRuntime {
    private val _runnerState = MutableStateFlow(RunnerState.DISCONNECTED)
    val runnerState: StateFlow<RunnerState> = _runnerState

    @Volatile
    var recordingMode: Boolean = false

    var service: TapperAccessibilityService? = null
        set(value) {
            field = value
            _runnerState.value = if (value == null) RunnerState.DISCONNECTED else RunnerState.IDLE
        }

    fun setRunnerState(state: RunnerState) {
        _runnerState.value = state
    }
}
