package com.example.tapper

import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import kotlin.math.roundToInt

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
    // 与主题同一个蓝：之前这里写死 #0088FF / #0091FF，和 primary #007AFF / #409CFF 并存，
    // 一屏里出现两个蓝。
    val accentColor = MaterialTheme.colorScheme.primary
    // 未选中的图标用正文色：之前压到 onSurfaceVariant 想减轻重量，结果整条底栏发灰。
    // 选中态由上面那层 accent 图层负责，未选中就该老老实实读得清。
    val contentColor = MaterialTheme.colorScheme.onSurface
    val solidSurfaceColor = MaterialTheme.colorScheme.surface
    // 通透度标定自酷安真机：把酷安底栏叠在已知底色上取样反解，白色面 ≈ 0.55~0.70，
    // 关键是「选中胶囊比底栏更深」而不是更白。之前这里是 0.58 + 指示器再叠 0.62 白，
    // 两层白叠成 0.84，背景色被冲干净，看起来就是一坨奶白。
    val containerColor = MaterialTheme.colorScheme.surface.copy(
        alpha = if (isLightTheme) 0.52f else 0.60f
    )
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
    // 底栏 32dp 圆角在 64dp 高的容器里正好是半高，端点就是正圆；
    // 液滴用 percent = 50，端点同样是正圆。两条弧同心，贴在一起才是一块玻璃。
    // 试过把两者换成超椭圆（squircle，见 GlassShapes.kt）：端点曲率连续，
    // 但视觉上读成"圆角矩形"，比正圆更硬，已回退。
    val capsule = RoundedCornerShape(UiMetrics.navCorner)
    val indicatorShape = RoundedCornerShape(percent = 50)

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
        val indicatorHeightPx = with(density) { indicatorHeight.toPx() }
        val pressSlopPx = with(density) { 4.dp.toPx() }

        fun indexAt(x: Float): Int {
            return ((x - horizontalOverflowPx - contentInsetPx) / tabWidthPx)
                .fastCoerceIn(0f, items.lastIndex + 0.999f)
                .toInt()
                .coerceIn(0, items.lastIndex)
        }

        // 按下/拖动过程中的「预览」：只把高亮与蓝字挪到这一格，不触发换页与震动。
        // 有了它，手指落下的那一刻液滴跳过去时，蓝字也同时到位，不会出现"胶囊在教程、蓝字还在首页"。
        fun previewSelection(index: Int) {
            pendingIndex.intValue = index.coerceIn(0, items.lastIndex)
        }

        fun commitSelection(index: Int) {
            val target = index.coerceIn(0, items.lastIndex)
            // 比较的对象必须是「页面现在停在哪」，不能是 pendingIndex ——
            // previewSelection 在按下时就把 pendingIndex 挪到目标格了，
            // 拿它做判重会让 commitSelection 永远提前返回：胶囊和蓝字都到位，
            // 页面却纹丝不动（v1.2.2 踩过这个坑）。
            if (target != latestPage.value) {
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
                    val target = indexAt(position.x)
                    updateValue(target.toFloat())
                    previewSelection(target)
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
                    previewSelection(targetValue.roundToInt())
                },
                onTap = { size, position ->
                    val isInside = position.x in 0f..size.width.toFloat() &&
                        position.y in 0f..size.height.toFloat()
                    if (isInside) {
                        val target = indexAt(position.x)
                        animateToValue(target.toFloat(), materialize = false)
                        commitSelection(target)
                    }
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
            // 只有按在液滴本身才放大、才跟随拖动。按到同一行的其它 tab 时，液滴保持
            // 原状，由 selectable 把选中项切过去。
            motion.connectPressSelector { position ->
                val left = horizontalOverflowPx + contentInsetPx + motion.value * tabWidthPx
                val top = verticalOverflowPx + contentInsetPx
                position.x >= left - pressSlopPx &&
                    position.x <= left + tabWidthPx + pressSlopPx &&
                    position.y >= top - pressSlopPx &&
                    position.y <= top + indicatorHeightPx + pressSlopPx
            }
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
                hiddenIndex = currentPage,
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
                                // 照着官方 backdrop / iOS 26 的配方来：blur 只给一点，
                                // 剩下全交给 lens 去「折」。以前这里 blur(22dp) 把背后
                                // 一切平均成一块均色 —— 那就是"奶白塑料板"的根因：
                                // 真玻璃是让内容变形透过来，不是把它抹平。
                                vibrancy()
                                blur(3.dp.toPx())
                                lens(
                                    refractionHeight = 12.dp.toPx(),
                                    refractionAmount = 24.dp.toPx(),
                                    chromaticAberration = true
                                )
                            }
                        },
                        // 边缘高光：玻璃的"棱"要有光才会被读成玻璃，而不是一块色板。
                        highlight = { Highlight.Default },
                        // 酷安底栏浮在内容之上，靠一圈柔和投影分层（而不是靠加白）。
                        shadow = {
                            Shadow(alpha = if (isLightTheme) 0.10f else 0.24f)
                        },
                        innerShadow = {
                            InnerShadow(alpha = if (isLightTheme) 0.06f else 0.12f)
                        },
                        onDrawSurface = {
                            if (reduceTransparency) {
                                drawRect(solidSurfaceColor.copy(alpha = 0.98f))
                            } else {
                                // 玻璃膜本身只用很薄一层白：通透感来自"背后看得见"，
                                // 不是来自把背景刷白。0.54 那版正是被这层白闷住的。
                                // 浅色定成 40% 平涂 —— 与 LiquidTab 的默认底色透明度一致；
                                // 之前上 0.46 / 下 0.20 的渐变会让底边偏清、上沿偏白，滚动时
                                // 两条边界的厚度差看得出来。深色仍是渐变：深底下加白等于加雾，
                                // 下沿必须更薄才透得出来。
                                if (isLightTheme) {
                                    drawRect(
                                        Brush.verticalGradient(
                                            0f to Color.White.copy(alpha = 0.46f),
                                            1f to Color.White.copy(alpha = 0.20f)
                                        )
                                    )
                                } else {
                                    drawRect(
                                        Brush.verticalGradient(
                                            0f to Color.White.copy(alpha = 0.14f),
                                            1f to Color.White.copy(alpha = 0.05f)
                                        )
                                    )
                                }
                            }
                        }
                    )
                    .border(
                        width = 0.6.dp,
                        color = if (isLightTheme) {
                            Color.White.copy(alpha = 0.55f)
                        } else {
                            Color.White.copy(alpha = 0.16f)
                        },
                        shape = capsule
                    )
                    .then(highlight.modifier)
                    .padding(contentInset)
            )

            RiseNavRow(
                items = items,
                selectedPage = currentPage,
                // 采样层用正文色：之前这里刷 accent，玻璃滑到别的 tab 上时会把那格的
                // 图标也染成蓝的、再被白玻璃冲淡，看起来像两个选中项。现在玻璃只
                // 负责「放大镜」，正色只由上面那层钉在原格的清晰图标提供。
                color = contentColor,
                contentScale = lerp(1f, 1.2f, motion.pressProgress),
                interactive = false,
                hiddenIndex = pendingIndex.intValue,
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
                                vibrancy()
                                // 模糊只到"化开"就停：18dp 会把背后的一切抹成一块灰，
                                // 那正是"不够通透"的元凶 —— 看得见内容在动、被折弯，
                                // 才像玻璃；抹平了只剩一块磨砂塑料。
                                blur(3.dp.toPx())
                                lens(
                                    // 曲率必须小：胶囊在拖动时会放大到 1.39 倍，
                                    // 透镜参数会跟着一起放大。10dp/18dp + 色散在放大态下
                                    // 会把整格图标拆成彩虹碎块（这里踩过一次），
                                    // 3dp/7dp 只在边缘留一圈很细的色散。
                                    refractionHeight = 3.dp.toPx(),
                                    refractionAmount = 7.dp.toPx(),
                                    chromaticAberration = true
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
                        shape = { indicatorShape },
                        effects = {
                            if (!reduceTransparency) {
                                // iOS 26 的那颗选中胶囊：不是"盖一层色"，而是一块真透镜 ——
                                // 背景被轻微放大、边缘折出彩虹。曲率取 10dp/18dp 是折中：
                                // 再大就会把滑过去那格的图标搅成彩虹糊（v1.1.2 踩过）。
                                vibrancy()
                                lens(
                                    10.dp.toPx(),
                                    18.dp.toPx(),
                                    chromaticAberration = true
                                )
                            }
                        },
                        highlight = {
                            // 静息态就带边缘高光：玻璃的那道亮边是"形"，不是按下去的反应。
                            // 之前 alpha 跟着 pressProgress 走，松手就彻底熄灭，于是静息时
                            // 只剩一张半透明色卡，怎么调都像塑料。
                            Highlight.Default.copy(
                                alpha = 0.72f + 0.28f * motion.pressProgress
                            )
                        },
                        shadow = {
                            // 静息态给一层极淡的投影：玻璃"浮"在栏上靠下缘这道阴影，
                            // 而不是靠把面压深。浅底上如果不给投影，胶囊会彻底消失。
                            Shadow(
                                alpha = (if (isLightTheme) 0.10f else 0.20f) +
                                    0.10f * motion.pressProgress
                            )
                        },
                        innerShadow = {
                            // 常驻的一道极薄内阴影 = 玻璃的"厚度边"。它不盖内容（只压边缘），
                            // 所以既能让胶囊在白底上被看见，又不会变成一块黑色遮罩。
                            InnerShadow(
                                radius = 3.dp + 5.dp * motion.pressProgress,
                                alpha = 0.12f + 0.20f * motion.pressProgress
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
                                // 用户要的是 iOS 26 那种"清透"：胶囊里不能有黑色遮罩。
                                // 现在只铺一层很薄的白色玻璃膜（上实下清），通透感交给
                                // lens 的弯折 + 边缘高光；背后深色文字由 blur(9dp) 化开，
                                // 不再靠加不透明度去盖。
                                drawRect(
                                    if (isLightTheme) {
                                        Brush.verticalGradient(
                                            0f to Color.White.copy(alpha = 0.30f),
                                            1f to Color.White.copy(alpha = 0.13f)
                                        )
                                    } else {
                                        Brush.verticalGradient(
                                            0f to Color.White.copy(alpha = 0.16f),
                                            1f to Color.White.copy(alpha = 0.07f)
                                        )
                                    }
                                )
                            }
                        }
                    )
                    // 一道极细的白边：玻璃片在浅底上需要边界，否则和白卡片糊在一起。
                    // 既然胶囊改成中性灰，边就再收薄一点，只当“玻璃的棱”。
                    .border(
                        width = 0.6.dp,
                        color = if (isLightTheme) {
                            Color.White.copy(alpha = 0.38f)
                        } else {
                            Color.White.copy(alpha = 0.16f)
                        },
                        shape = indicatorShape
                    )
            )

            // 选中项的正色图标要画在玻璃之上：只靠 layerBackdrop 采样，accent 会被
            // 0.62 的白玻璃洗成一层淡蓝，读起来像禁用态。
            // 位置跟 pendingIndex（目标 tab）而不是 motion.value —— 图标永远钉在自己的格子里，
            // 只有玻璃片在格子之间滑动；按酷安那种做法，滑过去的途中图标不该跟着跑。
            items.getOrNull(pendingIndex.intValue)?.let { selected ->
                Box(
                    modifier = Modifier
                        .clearAndSetSemantics { }
                        .offset {
                            IntOffset(
                                x = (
                                    horizontalOverflowPx +
                                        contentInsetPx +
                                        pendingIndex.intValue * tabWidthPx
                                    ).toInt(),
                                y = (verticalOverflowPx + contentInsetPx).toInt()
                            )
                        }
                        .width(tabWidth)
                        .height(indicatorHeight)
                        .clip(indicatorShape),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.graphicsLayer {
                            val scale = lerp(1f, 1.2f, motion.pressProgress)
                            scaleX = scale
                            scaleY = scale
                        }
                    ) {
                        Icon(
                            imageVector = selected.icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.width(22.dp).height(22.dp)
                        )
                        Text(
                            text = selected.label,
                            color = accentColor,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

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
    modifier: Modifier,
    hiddenIndex: Int = -1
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
            // 被上面那张正色图层顶替的 tab 让出位置但不画内容，避免两层叠出脏边。
            val itemAlpha = if (index == hiddenIndex) 0f else 1f
            Column(
                modifier = itemModifier.graphicsLayer {
                    scaleX = contentScale
                    scaleY = contentScale
                    alpha = itemAlpha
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
