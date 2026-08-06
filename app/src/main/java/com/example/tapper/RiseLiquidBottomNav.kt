package com.example.tapper

import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.abs

private data class RiseNavItem(val label: String, val icon: ImageVector)

@Composable
internal fun LiquidBottomNav(
    currentPage: Int,
    backdrop: Backdrop,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = remember {
        listOf(
            RiseNavItem("首页", Icons.Filled.Home),
            RiseNavItem("预设", Icons.AutoMirrored.Filled.List),
            RiseNavItem("教程", Icons.Filled.Info),
            RiseNavItem("设置", Icons.Filled.SettingsIcon)
        )
    }
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val accentColor = if (isLightTheme) Color(0xFF0088FF) else Color(0xFF0091FF)
    val contentColor = if (isLightTheme) Color.Black else Color.White
    val solidSurfaceColor = MaterialTheme.colorScheme.surface
    val containerColor = if (isLightTheme) {
        Color(0xFFFAFAFA).copy(alpha = 0.4f)
    } else {
        Color(0xFF121212).copy(alpha = 0.4f)
    }
    val context = LocalContext.current
    val hostView = LocalView.current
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
    val latestPage = rememberUpdatedState(currentPage)
    val latestOnSelect = rememberUpdatedState(onSelect)
    val pendingIndex = remember { mutableIntStateOf(currentPage) }
    val scope = rememberCoroutineScope()
    val tabsBackdrop = rememberLayerBackdrop()
    val capsule = RoundedCornerShape(50)

    LaunchedEffect(currentPage) {
        pendingIndex.intValue = currentPage
    }

    BoxWithConstraints(
        modifier = modifier
            .navigationBarsPadding()
            .fillMaxWidth(),
        contentAlignment = Alignment.TopStart
    ) {
        val density = LocalDensity.current
        val horizontalOverflow = 28.dp
        val verticalOverflow = 12.dp
        val contentInset = 4.dp
        val containerHeight = 64.dp
        val indicatorHeight = 56.dp
        val interactionHeight = containerHeight + verticalOverflow * 2
        val visualWidth = maxWidth - horizontalOverflow * 2
        val tabWidth = (visualWidth - contentInset * 2) / items.size
        val tabWidthPx = with(density) { tabWidth.toPx() }
        val horizontalOverflowPx = with(density) { horizontalOverflow.toPx() }
        val verticalOverflowPx = with(density) { verticalOverflow.toPx() }
        val contentInsetPx = with(density) { contentInset.toPx() }

        fun indexAt(x: Float): Int {
            return ((x - horizontalOverflowPx - contentInsetPx) / tabWidthPx)
                .fastCoerceIn(0f, items.lastIndex + 0.999f)
                .toInt()
                .coerceIn(0, items.lastIndex)
        }

        fun commitSelection(index: Int) {
            val target = index.coerceIn(0, items.lastIndex)
            if (target != pendingIndex.intValue) {
                pendingIndex.intValue = target
                hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                latestOnSelect.value(target)
            }
        }

        val gestureStartIndex = remember { mutableIntStateOf(currentPage) }
        val motion = remember(scope, tabWidthPx, reduceMotion) {
            LiquidNavMotion(
                animationScope = scope,
                initialValue = currentPage.toFloat(),
                valueRange = 0f..items.lastIndex.toFloat(),
                pressedScale = if (reduceMotion) 1.08f else 78f / 56f,
                reduceMotion = reduceMotion,
                onDragStarted = { position ->
                    gestureStartIndex.intValue = latestPage.value
                    updateValue(indexAt(position.x).toFloat())
                },
                onDragStopped = { size, position ->
                    val isInside = position.x in 0f..size.width.toFloat() &&
                        position.y in 0f..size.height.toFloat()
                    val target = if (isInside) {
                        indexAt(position.x)
                    } else {
                        gestureStartIndex.intValue
                    }
                    animateToValue(target.toFloat(), materialize = false)
                    if (isInside) commitSelection(target)
                },
                onDragCancelled = {
                    animateToValue(gestureStartIndex.intValue.toFloat(), materialize = false)
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidthPx)
                            .fastCoerceIn(0f, items.lastIndex.toFloat())
                    )
                }
            )
        }

        LaunchedEffect(currentPage, motion) {
            if (abs(motion.targetValue - currentPage) > 0.001f) {
                motion.animateToValue(currentPage.toFloat(), materialize = false)
            }
        }

        val highlight = remember(scope, motion, reduceMotion) {
            InteractiveLiquidHighlight(
                animationScope = scope,
                reduceMotion = reduceMotion,
                position = { size, _ ->
                    androidx.compose.ui.geometry.Offset(
                        x = (motion.value + 0.5f) * tabWidthPx + contentInsetPx,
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
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(interactionHeight)
        ) {
            RiseNavRow(
                items = items,
                selectedPage = currentPage,
                color = contentColor,
                contentScale = 1f,
                interactive = true,
                onSelect = { index ->
                    motion.animateToValue(index.toFloat())
                    commitSelection(index)
                },
                modifier = Modifier
                    .offset(x = horizontalOverflow, y = verticalOverflow)
                    .width(visualWidth)
                    .height(containerHeight)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { capsule },
                        effects = {
                            if (!reduceTransparency) {
                                vibrancy()
                                blur(8.dp.toPx())
                                lens(24.dp.toPx(), 24.dp.toPx())
                            }
                        },
                        onDrawSurface = {
                            drawRect(
                                if (reduceTransparency) {
                                    solidSurfaceColor.copy(alpha = 0.98f)
                                } else {
                                    containerColor
                                }
                            )
                        }
                    )
                    .then(highlight.modifier)
                    .padding(contentInset)
            )

            RiseNavRow(
                items = items,
                selectedPage = currentPage,
                color = accentColor,
                contentScale = lerp(1f, 1.2f, motion.pressProgress),
                interactive = false,
                onSelect = {},
                modifier = Modifier
                    .clearAndSetSemantics { }
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .offset(
                        x = horizontalOverflow,
                        y = verticalOverflow + contentInset
                    )
                    .width(visualWidth)
                    .height(indicatorHeight)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { capsule },
                        effects = {
                            if (!reduceTransparency) {
                                val progress = motion.pressProgress
                                vibrancy()
                                blur(8.dp.toPx())
                                lens(
                                    24.dp.toPx() * progress,
                                    24.dp.toPx() * progress
                                )
                            }
                        },
                        highlight = {
                            Highlight.Default.copy(alpha = motion.pressProgress)
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    )
                    .then(highlight.modifier)
                    .padding(horizontal = contentInset)
            )

            val combinedBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (
                                horizontalOverflowPx +
                                    contentInsetPx +
                                    motion.value * tabWidthPx
                                ).toInt(),
                            y = (verticalOverflowPx + contentInsetPx).toInt()
                        )
                    }
                    .width(tabWidth)
                    .height(indicatorHeight)
                    .drawBackdrop(
                        backdrop = combinedBackdrop,
                        shape = { capsule },
                        effects = {
                            if (!reduceTransparency) {
                                val progress = motion.pressProgress
                                lens(
                                    10.dp.toPx() * progress,
                                    14.dp.toPx() * progress,
                                    chromaticAberration = true
                                )
                            }
                        },
                        highlight = {
                            Highlight.Default.copy(alpha = motion.pressProgress)
                        },
                        shadow = {
                            Shadow(alpha = motion.pressProgress)
                        },
                        innerShadow = {
                            InnerShadow(
                                radius = 8.dp * motion.pressProgress,
                                alpha = motion.pressProgress
                            )
                        },
                        layerBlock = {
                            scaleX = motion.scaleX
                            scaleY = motion.scaleY
                            if (!reduceMotion) {
                                val velocity = motion.velocity / 10f
                                scaleX /= 1f - (velocity * 0.75f)
                                    .fastCoerceIn(-0.2f, 0.2f)
                                scaleY *= 1f - (velocity * 0.25f)
                                    .fastCoerceIn(-0.2f, 0.2f)
                            }
                        },
                        onDrawSurface = {
                            if (reduceTransparency) {
                                drawRect(solidSurfaceColor.copy(alpha = 0.96f))
                            } else {
                                drawRect(
                                    if (isLightTheme) {
                                        Color.Black.copy(alpha = 0.1f)
                                    } else {
                                        Color.White.copy(alpha = 0.1f)
                                    },
                                    alpha = 1f - motion.pressProgress
                                )
                                drawRect(
                                    Color.Black.copy(
                                        alpha = 0.03f * motion.pressProgress
                                    )
                                )
                            }
                        }
                    )
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(motion.modifier)
            )
        }
    }
}

@Composable
private fun RiseNavRow(
    items: List<RiseNavItem>,
    selectedPage: Int,
    color: Color,
    contentScale: Float,
    interactive: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier
) {
    Row(
        modifier = modifier.then(if (interactive) Modifier.selectableGroup() else Modifier),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val itemModifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .then(
                    if (interactive) {
                        Modifier.selectable(
                            selected = selectedPage == index,
                            role = Role.Tab,
                            onClick = { onSelect(index) }
                        )
                    } else {
                        Modifier
                    }
                )
            Column(
                modifier = itemModifier.graphicsLayer {
                    scaleX = contentScale
                    scaleY = contentScale
                },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = if (interactive) item.label else null,
                    tint = color,
                    modifier = Modifier.width(22.dp).height(22.dp)
                )
                Text(
                    text = item.label,
                    color = color,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}
