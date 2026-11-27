package com.example.tapper

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

internal class LiquidNavMotion(
    private val animationScope: CoroutineScope,
    initialValue: Float,
    private val valueRange: ClosedRange<Float>,
    private val pressedScale: Float,
    private val reduceMotion: Boolean,
    private val onDragStarted: LiquidNavMotion.(position: Offset) -> Unit,
    private val onDragStopped: LiquidNavMotion.(size: IntSize, position: Offset) -> Unit,
    private val onDragCancelled: LiquidNavMotion.() -> Unit,
    private val onDrag: LiquidNavMotion.(size: IntSize, dragAmount: Offset) -> Unit,
    private val onTap: LiquidNavMotion.(size: IntSize, position: Offset) -> Unit = { _, _ -> }
) {
    private val valueAnimationSpec: AnimationSpec<Float> = if (reduceMotion) {
        snap()
    } else {
        spring(dampingRatio = 1f, stiffness = 1000f, visibilityThreshold = 0.001f)
    }
    private val velocityAnimationSpec: AnimationSpec<Float> = if (reduceMotion) {
        snap()
    } else {
        spring(dampingRatio = 0.5f, stiffness = 300f, visibilityThreshold = 0.01f)
    }
    private val pressAnimationSpec: AnimationSpec<Float> = if (reduceMotion) {
        snap()
    } else {
        spring(dampingRatio = 1f, stiffness = 1000f, visibilityThreshold = 0.001f)
    }
    private val scaleXAnimationSpec: AnimationSpec<Float> = if (reduceMotion) {
        snap()
    } else {
        spring(dampingRatio = 0.6f, stiffness = 250f, visibilityThreshold = 0.001f)
    }
    private val scaleYAnimationSpec: AnimationSpec<Float> = if (reduceMotion) {
        snap()
    } else {
        spring(dampingRatio = 0.7f, stiffness = 250f, visibilityThreshold = 0.001f)
    }

    private val valueAnimation = Animatable(initialValue, 0.001f)
    private val velocityAnimation = Animatable(0f, 0.01f)
    private val pressAnimation = Animatable(0f, 0.001f)
    private val scaleXAnimation = Animatable(1f, 0.001f)
    private val scaleYAnimation = Animatable(1f, 0.001f)
    private val mutatorMutex = MutatorMutex()
    private val velocityTracker = VelocityTracker()
    private var onPointerStarted: (Offset) -> Unit = {}
    private var onPointerMoved: (Offset) -> Unit = {}
    private var onPointerFinished: () -> Unit = {}

    /**
     * 按下位置是否落在「液滴/指示器」上。
     *
     * 决定"按下的那一刻要不要立刻放大"：抓住液滴 → 立刻压下去；按在别处 → 先不动，
     * 等手指真的开始拖动时再放大（液滴要鼓着滑过去）。
     * 默认返回 true，保持单独使用时的原行为；底栏与分段控件会各自传入真实判定。
     */
    private var pressSelector: (Offset) -> Boolean = { true }

    val value: Float get() = valueAnimation.value
    val targetValue: Float get() = valueAnimation.targetValue
    val pressProgress: Float get() = pressAnimation.value
    val scaleX: Float get() = scaleXAnimation.value
    val scaleY: Float get() = scaleYAnimation.value
    val velocity: Float get() = velocityAnimation.value

    val modifier: Modifier = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var lastChange = down
            var completed = false
            // 「点的那一刻就放大」：手指一落下就 press()，不等位移。
            // onDragStarted 会先把指示器挪到手指那一格（updateValue(indexAt(position.x))），
            // 于是视觉上是"啪一下跳到这一格并鼓起来"，而不是"滑过去才鼓"。
            onPointerStarted(down.position)
            onDragStarted(down.position)
            press()
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    lastChange = change
                    val dragAmount = change.positionChange()
                    if (dragAmount != Offset.Zero) {
                        onPointerMoved(change.position)
                        onDrag(size, dragAmount)
                        change.consume()
                    }
                    if (!change.pressed) {
                        completed = true
                        break
                    }
                }
            } finally {
                if (completed) {
                    onPointerMoved(lastChange.position)
                    onDragStopped(size, lastChange.position)
                    // release() 内部会等位置动画落定再收回放大：拖动时是"放大着滑到站"，
                    // 点击时是"在原格鼓一下再弹回"。
                    release()
                    onPointerFinished()
                } else {
                    onDragCancelled()
                    release()
                    onPointerFinished()
                }
            }
        }
    }

    fun connectPointerEffects(
        onStart: (Offset) -> Unit,
        onMove: (Offset) -> Unit,
        onFinish: () -> Unit
    ) {
        onPointerStarted = onStart
        onPointerMoved = onMove
        onPointerFinished = onFinish
    }

    /** 由使用方按当前布局给出「这一下算不算抓住了液滴」的判定。 */
    fun connectPressSelector(selector: (Offset) -> Boolean) {
        pressSelector = selector
    }

    fun press() {
        velocityTracker.resetTracking()
        animationScope.launch {
            launch { pressAnimation.animateTo(1f, pressAnimationSpec) }
            launch { scaleXAnimation.animateTo(pressedScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(pressedScale, scaleYAnimationSpec) }
        }
    }

    fun release() {
        animationScope.launch {
            withFrameNanos { }
            if (value != targetValue && !reduceMotion) {
                val threshold = (valueRange.endInclusive - valueRange.start) * 0.025f
                snapshotFlow { valueAnimation.value }
                    .filter { abs(it - valueAnimation.targetValue) < threshold }
                    .first()
            }
            launch { pressAnimation.animateTo(0f, pressAnimationSpec) }
            launch { scaleXAnimation.animateTo(1f, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(1f, scaleYAnimationSpec) }
        }
    }

    fun updateValue(value: Float) {
        val target = value.coerceIn(valueRange)
        animationScope.launch {
            valueAnimation.animateTo(target, valueAnimationSpec) { updateVelocity() }
        }
    }

    fun animateToValue(value: Float, materialize: Boolean = true) {
        animationScope.launch {
            mutatorMutex.mutate {
                if (materialize) press()
                val target = value.coerceIn(valueRange)
                launch { valueAnimation.animateTo(target, valueAnimationSpec) { updateVelocity() } }
                if (velocity != 0f) {
                    launch { velocityAnimation.animateTo(0f, velocityAnimationSpec) }
                }
                if (materialize) release()
            }
        }
    }

    private fun updateVelocity() {
        velocityTracker.addPosition(SystemClock.uptimeMillis(), Offset(value, 0f))
        val span = valueRange.endInclusive - valueRange.start
        if (span > 0f) {
            val targetVelocity = velocityTracker.calculateVelocity().x / span
            animationScope.launch {
                velocityAnimation.animateTo(targetVelocity, velocityAnimationSpec)
            }
        }
    }
}
