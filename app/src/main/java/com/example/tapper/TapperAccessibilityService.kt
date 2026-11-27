package com.example.tapper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Point
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.random.Random

class TapperAccessibilityService : AccessibilityService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var runnerJob: Job? = null
    private var paused = false
    private val keyHandler = Handler(Looper.getMainLooper())
    private var activeVolumeKey: Int? = null
    private var volumeLongPressTriggered = false
    private val volumeLongPressAction = Runnable {
        if (activeVolumeKey != null && TapperRuntime.recordingMode) {
            volumeLongPressTriggered = true
            revealFloatingController()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        TapperRuntime.service = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val isVolumeKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if (!isVolumeKey) return super.onKeyEvent(event)

        val isActiveKey = activeVolumeKey == event.keyCode
        val isRecordingScriptActive = TapperRuntime.recordingMode &&
            TapperRuntime.runnerState.value in setOf(RunnerState.RUNNING, RunnerState.PAUSED)
        if (!isActiveKey && !isRecordingScriptActive) return super.onKeyEvent(event)

        if (activeVolumeKey != null && !isActiveKey) {
            return true
        }

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (activeVolumeKey == null) {
                    activeVolumeKey = event.keyCode
                    volumeLongPressTriggered = false
                    keyHandler.postDelayed(volumeLongPressAction, VOLUME_LONG_PRESS_MS)
                }
                return true
            }

            KeyEvent.ACTION_UP -> {
                if (isActiveKey) {
                    keyHandler.removeCallbacks(volumeLongPressAction)
                    if (!volumeLongPressTriggered) {
                        adjustMediaVolume(event.keyCode)
                    }
                    activeVolumeKey = null
                    volumeLongPressTriggered = false
                    return true
                }
            }
        }

        return isActiveKey
    }

    override fun onInterrupt() {
        stopScript()
    }

    override fun onDestroy() {
        keyHandler.removeCallbacks(volumeLongPressAction)
        activeVolumeKey = null
        runnerJob?.cancel()
        serviceScope.cancel()
        if (TapperRuntime.service === this) {
            TapperRuntime.service = null
        }
        super.onDestroy()
    }

    private fun revealFloatingController() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, FloatingControlService::class.java)
                .setAction(FloatingControlService.ACTION_REVEAL)
        )
    }

    private fun adjustMediaVolume(keyCode: Int) {
        val direction = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            AudioManager.ADJUST_RAISE
        } else {
            AudioManager.ADJUST_LOWER
        }
        getSystemService(AudioManager::class.java).adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            direction,
            AudioManager.FLAG_SHOW_UI
        )
    }

    fun startScript(script: TapScript) {
        runnerJob?.cancel()
        paused = false

        runnerJob = serviceScope.launch {
            TapperRuntime.setRunnerState(RunnerState.RUNNING)
            try {
                runScript(script)
            } catch (_: CancellationException) {
                // Expected when the user stops or restarts a script.
            } finally {
                if (isActive) {
                    TapperRuntime.setRunnerState(RunnerState.IDLE)
                }
            }
        }
    }

    fun togglePause() {
        val currentState = TapperRuntime.runnerState.value
        if (currentState == RunnerState.RUNNING) {
            paused = true
            TapperRuntime.setRunnerState(RunnerState.PAUSED)
        } else if (currentState == RunnerState.PAUSED) {
            paused = false
            TapperRuntime.setRunnerState(RunnerState.RUNNING)
        }
    }

    fun stopScript() {
        runnerJob?.cancel()
        runnerJob = null
        paused = false
        TapperRuntime.setRunnerState(RunnerState.IDLE)
    }

    private suspend fun runScript(script: TapScript) {
        if (script.actions.isEmpty()) return

        val infinite = script.loopCount <= 0
        var completedLoops = 0
        val coroutineContext = currentCoroutineContext()
        val simultaneous = script.executionMode == ExecutionMode.SIMULTANEOUS &&
            script.actions.all { it.type == ActionType.TAP } &&
            script.actions.size <= GestureDescription.getMaxStrokeCount()

        while (coroutineContext.isActive && (infinite || completedLoops < script.loopCount)) {
            if (simultaneous) {
                waitIfPaused()
                if (!coroutineContext.isActive) return
                performSimultaneousClick(script.actions, script.simultaneousRate)
            } else {
                for (action in script.actions) {
                    waitIfPaused()
                    if (!coroutineContext.isActive) return
                    performAction(action)
                }
            }
            completedLoops += 1
            if (infinite || completedLoops < script.loopCount) {
                delay(script.loopIntervalMs)
            }
        }
    }

    private suspend fun waitIfPaused() {
        val coroutineContext = currentCoroutineContext()
        while (paused && coroutineContext.isActive) {
            delay(80L)
        }
    }

    private suspend fun performAction(action: TapAction) {
        val coroutineContext = currentCoroutineContext()
        val times = action.repeatCount.coerceAtLeast(1)
        repeat(times) {
            waitIfPaused()
            if (!coroutineContext.isActive) return

            val cycleStartedAt = SystemClock.elapsedRealtime()
            val dispatched = dispatch(action)
            if (!dispatched) {
                delay(120L)
            }

            val randomDelay = if (action.randomDelayMs > 0L) {
                Random.nextLong(0L, action.randomDelayMs + 1L)
            } else {
                0L
            }
            val elapsedMs = SystemClock.elapsedRealtime() - cycleStartedAt
            val intervalMs = (action.delayAfterMs + randomDelay).coerceAtLeast(0L)
            delay((intervalMs - elapsedMs).coerceAtLeast(0L))
        }
    }

    private suspend fun performSimultaneousClick(actions: List<TapAction>, clicksPerSecond: Int) {
        val cycleStartedAt = SystemClock.elapsedRealtime()
        val intervalMs = 1000L / clicksPerSecond.coerceIn(1, TapScript.MAX_SIMULTANEOUS_RATE)
        dispatchSimultaneous(actions, intervalMs)
        val elapsedMs = SystemClock.elapsedRealtime() - cycleStartedAt
        delay((intervalMs - elapsedMs).coerceAtLeast(0L))
    }

    private suspend fun dispatchSimultaneous(actions: List<TapAction>, intervalMs: Long): Boolean {
        if (actions.isEmpty() || actions.any { it.type != ActionType.TAP }) return false
        if (actions.size > GestureDescription.getMaxStrokeCount()) return false

        val size = getScreenSize()
        val builder = GestureDescription.Builder()

        actions.forEach { action ->
            val randomOffset = action.randomOffsetPx.coerceAtLeast(0)
            fun coordinate(ratio: Float, maximum: Int): Float {
                val base = ratio.coerceIn(0f, 1f) * maximum
                val offset = if (randomOffset > 0) {
                    Random.nextInt(-randomOffset, randomOffset + 1)
                } else {
                    0
                }
                return (base + offset).coerceIn(1f, (maximum - 1).toFloat())
            }

            val path = Path().apply {
                moveTo(
                    coordinate(action.startXRatio, size.x),
                    coordinate(action.startYRatio, size.y)
                )
            }
            builder.addStroke(
                GestureDescription.StrokeDescription(
                    path,
                    0L,
                    // A simultaneous tap must finish within its configured period.
                    max(40L, action.durationMs).coerceAtMost(intervalMs)
                )
            )
        }

        return dispatchAndAwait(builder.build())
    }

    private suspend fun dispatch(action: TapAction): Boolean {
        val size = getScreenSize()
        val randomOffset = action.randomOffsetPx.coerceAtLeast(0)

        fun ratioToX(ratio: Float): Float {
            val base = ratio.coerceIn(0f, 1f) * size.x
            val offset = if (randomOffset > 0) Random.nextInt(-randomOffset, randomOffset + 1) else 0
            return (base + offset).coerceIn(1f, (size.x - 1).toFloat())
        }

        fun ratioToY(ratio: Float): Float {
            val base = ratio.coerceIn(0f, 1f) * size.y
            val offset = if (randomOffset > 0) Random.nextInt(-randomOffset, randomOffset + 1) else 0
            return (base + offset).coerceIn(1f, (size.y - 1).toFloat())
        }

        val path = Path()
        val duration = when (action.type) {
            ActionType.TAP -> max(40L, action.durationMs)
            ActionType.LONG_PRESS -> max(250L, action.durationMs)
            ActionType.SWIPE -> max(120L, action.durationMs)
        }

        when (action.type) {
            ActionType.TAP,
            ActionType.LONG_PRESS -> {
                path.moveTo(ratioToX(action.startXRatio), ratioToY(action.startYRatio))
            }

            ActionType.SWIPE -> {
                path.moveTo(ratioToX(action.startXRatio), ratioToY(action.startYRatio))
                path.lineTo(ratioToX(action.endXRatio), ratioToY(action.endYRatio))
            }
        }

        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, duration))
            .build()

        return dispatchAndAwait(gesture)
    }

    private suspend fun dispatchAndAwait(gesture: GestureDescription): Boolean {
        return suspendCancellableCoroutine { continuation ->
            val callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (continuation.isActive) continuation.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (continuation.isActive) continuation.resume(false)
                }
            }

            val accepted = dispatchGesture(gesture, callback, null)
            if (!accepted && continuation.isActive) {
                continuation.resume(false)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getScreenSize(): Point {
        val windowManager = getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            Point().also { point ->
                windowManager.defaultDisplay.getRealSize(point)
            }
        }
    }

    private companion object {
        const val VOLUME_LONG_PRESS_MS = 700L
    }
}
