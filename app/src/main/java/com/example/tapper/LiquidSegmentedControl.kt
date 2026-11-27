package com.example.tapper

import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.abs

@Composable
internal fun LiquidSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Boolean,
    modifier: Modifier = Modifier,
    enabled: List<Boolean> = List(items.size) { true }
) {
    require(items.isNotEmpty())
    require(enabled.size == items.size)

    val context = LocalContext.current
    val hostView = LocalView.current
    val scope = rememberCoroutineScope()
    val latestSelectedIndex = rememberUpdatedState(selectedIndex.coerceIn(items.indices))
    val latestOnSelect = rememberUpdatedState(onSelect)
    val latestEnabled = rememberUpdatedState(enabled)
    val reduceMotion = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
    val reduceTransparency = remember {
        Settings.Secure.getInt(
            context.contentResolver,
            "high_text_contrast_enabled",
            0
        ) == 1
    }
    val isLightTheme = MaterialTheme.colorScheme.background.red > 0.5f
    // 与底栏同一个形状族：超椭圆胶囊，而不是固定 dp 的圆角矩形。
    val capsule = RoundedCornerShape(UiMetrics.segmentCorner)
    val indicatorShape = RoundedCornerShape(UiMetrics.segmentIndicatorCorner)
    val containerColor = if (isLightTheme) {
        Color(0xFFF4F7FA).copy(alpha = 0.66f)
    } else {
        Color(0xFF111215).copy(alpha = 0.72f)
    }
    val solidSurface = MaterialTheme.colorScheme.surfaceContainerHigh
    val selectedSolidSurface = MaterialTheme.colorScheme.primaryContainer
    val segmentBackdrop = rememberLayerBackdrop()
    // 单色高光边缘：白→分隔线，两个 stop，不跨色相。
    // 之前用蓝/青/奶黄三色 gradient 做 rim，视觉上出现彩边，读起来像 AI 生成的原型。
    val glassRimBrush = if (isLightTheme) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.90f),
                Color(0xFFD0D5DD).copy(alpha = 0.55f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.16f),
                Color(0xFF30333A).copy(alpha = 0.85f)
            )
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        val density = LocalDensity.current
        val contentInset = 4.dp
        val indicatorHeight = 46.dp
        val itemWidth = (maxWidth - contentInset * 2) / items.size
        val itemWidthPx = with(density) { itemWidth.toPx() }
        val contentInsetPx = with(density) { contentInset.toPx() }
        val indicatorHeightPx = with(density) { indicatorHeight.toPx() }
        val pressSlopPx = with(density) { 4.dp.toPx() }

        fun indexAt(x: Float): Int {
            return ((x - contentInsetPx) / itemWidthPx)
                .fastCoerceIn(0f, items.lastIndex + 0.999f)
                .toInt()
                .coerceIn(items.indices)
        }

        val motion = remember(scope, items.size, itemWidthPx, reduceMotion) {
            LiquidNavMotion(
                animationScope = scope,
                initialValue = selectedIndex.coerceIn(items.indices).toFloat(),
                valueRange = 0f..items.lastIndex.toFloat(),
                pressedScale = if (reduceMotion) 1.04f else 1.16f,
                reduceMotion = reduceMotion,
                onDragStarted = { position ->
                    updateValue(indexAt(position.x).toFloat())
                },
                onDragStopped = { size, position ->
                    val isInside = position.x in 0f..size.width.toFloat() &&
                        position.y in 0f..size.height.toFloat()
                    val target = if (isInside) indexAt(position.x) else latestSelectedIndex.value
                    val accepted = isInside && latestEnabled.value[target] && latestOnSelect.value(target)
                    val restingIndex = if (accepted) target else latestSelectedIndex.value
                    animateToValue(restingIndex.toFloat(), materialize = false)
                    if (accepted) {
                        hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                },
                onDragCancelled = {
                    animateToValue(latestSelectedIndex.value.toFloat(), materialize = false)
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / itemWidthPx)
                            .fastCoerceIn(0f, items.lastIndex.toFloat())
                    )
                },
                onTap = { size, position ->
                    val isInside = position.x in 0f..size.width.toFloat() &&
                        position.y in 0f..size.height.toFloat()
                    if (isInside) {
                        val target = indexAt(position.x)
                        val accepted = latestEnabled.value[target] &&
                            latestOnSelect.value(target)
                        animateToValue(
                            (if (accepted) target else latestSelectedIndex.value).toFloat(),
                            materialize = false
                        )
                        if (accepted) {
                            hostView.performHapticFeedback(
                                HapticFeedbackConstants.CLOCK_TICK
                            )
                        }
                    }
                }
            )
        }

        LaunchedEffect(selectedIndex, motion) {
            if (abs(motion.targetValue - selectedIndex) > 0.001f) {
                motion.animateToValue(selectedIndex.toFloat(), materialize = false)
            }
        }

        val highlight = remember(scope, motion, reduceMotion) {
            InteractiveLiquidHighlight(
                animationScope = scope,
                reduceMotion = reduceMotion,
                position = { size, _ ->
                    androidx.compose.ui.geometry.Offset(
                        x = (motion.value + 0.5f) * itemWidthPx + contentInsetPx,
                        y = size.height / 2f
                    )
                }
            )
        }
        SideEffect {
            motion.connectPointerEffects(
                onStart = highlight::start,
                onMove = highlight::move,
                onFinish = highlight::finish
            )
            // 只有抓住指示器才放大或拖动；点在同一条上的其它选项时，指示器保持原状，
            // 由 selectable 直接把选中项切过去。
            motion.connectPressSelector { position ->
                val left = contentInsetPx + motion.value * itemWidthPx
                val top = contentInsetPx
                position.x >= left - pressSlopPx &&
                    position.x <= left + itemWidthPx + pressSlopPx &&
                    position.y >= top - pressSlopPx &&
                    position.y <= top + indicatorHeightPx + pressSlopPx
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(capsule)
                .background(
                    if (reduceTransparency) solidSurface.copy(alpha = 0.98f) else containerColor
                )
                .border(
                    width = 0.75.dp,
                    color = if (isLightTheme) {
                        Color.White.copy(alpha = 0.72f)
                    } else {
                        Color.White.copy(alpha = 0.14f)
                    },
                    shape = capsule
                )
                .then(highlight.modifier)
        )

        // A soft chromatic halo plus a crisp light-catching rim makes the
        // material edge readable without turning it into a flat outline.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = 0.58f + motion.pressProgress * 0.24f
                }
                .border(2.dp, glassRimBrush, capsule)
                .blur(3.dp, BlurredEdgeTreatment.Unbounded)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(1.1.dp, glassRimBrush, capsule)
        )

        // Capture only a non-visible sibling. Capturing an ancestor that also owns the
        // glass consumer creates a cyclic RenderNode graph on some Android renderers.
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentInset)
                .alpha(0f)
                .layerBackdrop(segmentBackdrop),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (contentInsetPx + motion.value * itemWidthPx).toInt(),
                        y = contentInsetPx.toInt()
                    )
                }
                .width(itemWidth)
                .height(indicatorHeight)
                .drawBackdrop(
                    backdrop = segmentBackdrop,
                    shape = { indicatorShape },
                    effects = {
                        if (!reduceTransparency) {
                            val progress = motion.pressProgress
                            vibrancy()
                            blur(6.dp.toPx())
                            lens(
                                12.dp.toPx() + 10.dp.toPx() * progress,
                                16.dp.toPx() + 12.dp.toPx() * progress,
                                chromaticAberration = progress > 0.08f
                            )
                        }
                    },
                    highlight = {
                        Highlight.Default.copy(alpha = 0.3f + 0.7f * motion.pressProgress)
                    },
                    shadow = {
                        Shadow(alpha = 0.18f + 0.48f * motion.pressProgress)
                    },
                    innerShadow = {
                        InnerShadow(
                            radius = 8.dp * (0.55f + 0.65f * motion.pressProgress),
                            alpha = 0.28f + 0.54f * motion.pressProgress
                        )
                    },
                    layerBlock = {
                        scaleX = motion.scaleX
                        scaleY = motion.scaleY
                        if (!reduceMotion) {
                            val velocity = motion.velocity / 10f
                            scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.18f, 0.18f)
                            scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.14f, 0.14f)
                        }
                    },
                    onDrawSurface = {
                        drawRect(
                            if (reduceTransparency) {
                                selectedSolidSurface.copy(alpha = 0.98f)
                            } else if (isLightTheme) {
                                Color.White.copy(alpha = 0.48f)
                            } else {
                                Color.White.copy(alpha = 0.10f)
                            }
                        )
                    }
                )
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentInset)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, label ->
                val proximity = (1f - abs(motion.value - index)).fastCoerceIn(0f, 1f)
                val itemEnabled = enabled[index]
                val baseColor = if (itemEnabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                }
                val selectedColor = if (itemEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    baseColor
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .selectable(
                            selected = selectedIndex == index,
                            enabled = itemEnabled,
                            role = Role.RadioButton,
                            onClick = {
                                val accepted = latestOnSelect.value(index)
                                motion.animateToValue(
                                    if (accepted) index.toFloat() else latestSelectedIndex.value.toFloat()
                                )
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = lerp(baseColor, selectedColor, proximity),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.graphicsLayer {
                            val scale = 1f + proximity * motion.pressProgress * 0.07f
                            scaleX = scale
                            scaleY = scale
                        }
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics { }
                .alpha(0f)
                .then(motion.modifier)
        )
    }
}
