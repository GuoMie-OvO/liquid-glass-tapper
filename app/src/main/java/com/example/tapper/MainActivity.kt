package com.example.tapper

import android.Manifest
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sign

private data class LiquidPressInteraction(
    val scale: Float,
    val interactionSource: MutableInteractionSource
)

internal enum class AppThemePreference(
    val storageValue: String,
    val label: String
) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    BLACK("black", "深黑");

    companion object {
        fun fromStorage(value: String?): AppThemePreference {
            return entries.firstOrNull { it.storageValue == value } ?: SYSTEM
        }
    }
}

internal object AppearanceSettings {
    private const val PREFERENCES_NAME = "appearance_settings"
    private const val THEME_KEY = "theme_preference"

    fun getTheme(context: Context): AppThemePreference {
        val value = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .getString(THEME_KEY, AppThemePreference.SYSTEM.storageValue)
        return AppThemePreference.fromStorage(value)
    }

    fun setTheme(context: Context, preference: AppThemePreference) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(THEME_KEY, preference.storageValue)
            .apply()
    }

    fun isDark(context: Context, preference: AppThemePreference = getTheme(context)): Boolean {
        return when (preference) {
            AppThemePreference.SYSTEM -> {
                context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                    Configuration.UI_MODE_NIGHT_YES
            }
            AppThemePreference.LIGHT -> false
            AppThemePreference.BLACK -> true
        }
    }
}

/** 全局视觉 token：圆角阶梯、间距、控件高度。底栏与分段控件也引用同一套。 */
internal object UiMetrics {
    val screenHorizontalPadding = 20.dp

    /** 圆角阶梯：卡片 24 → 控件 14 → 小件 10，相邻层级差 ≥ 4dp。 */
    val cardCorner = 24.dp
    val controlCorner = 14.dp
    val compactCorner = 10.dp
    val cardPadding = 18.dp

    /** 胶囊族只给底栏与其指示器使用。 */
    val navCorner = 32.dp
    val navSliderCorner = 26.dp

    /**
     * 滑动选择器（分段控件）与底栏同族：半径取各自容器高的一半（54/2=27、46/2=23），
     * 这样它读起来是胶囊，而不是一张方角卡片。
     */
    val segmentCorner = 27.dp
    val segmentIndicatorCorner = 23.dp

    val controlHeight = 48.dp
    val iconButtonSize = 48.dp
    val bottomNavContentInset = 132.dp

    /** 动作间隔 ± 键步进与合法区间。 */
    const val MIN_INTERVAL_MS = 40L
    const val MAX_INTERVAL_MS = 3_600_000L
}

class MainActivity : ComponentActivity() {
    private lateinit var repository: ScriptRepository

    private var scripts by mutableStateOf<List<TapScript>>(emptyList())
    private var activeScriptId by mutableStateOf<String?>(null)
    private var overlayGranted by mutableStateOf(false)
    private var accessibilityGranted by mutableStateOf(false)
    private var editingScript by mutableStateOf<TapScript?>(null)
    private var editingScriptIsNew by mutableStateOf(false)
    private var themePreference by mutableStateOf(AppThemePreference.SYSTEM)
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repository = ScriptRepository(this)
        themePreference = AppearanceSettings.getTheme(this)
        refreshState()

        setContent {
            val darkTheme = when (themePreference) {
                AppThemePreference.SYSTEM -> isSystemInDarkTheme()
                AppThemePreference.LIGHT -> false
                AppThemePreference.BLACK -> true
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            TapperTheme(darkTheme = darkTheme) {
                // 无障碍服务开关在系统设置里，用户切换后本页不会收到回调，
                // 所以轮询一次状态，回到前台就能看到「2/2 已完成」。
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(1_500L)
                        if (!accessibilityGranted) refreshState()
                    }
                }
                val scriptBeingEdited = editingScript
                if (scriptBeingEdited != null) {
                    ScriptEditorScreen(
                        script = scriptBeingEdited,
                        isNewScript = editingScriptIsNew,
                        onBack = {
                            editingScript = null
                            editingScriptIsNew = false
                        },
                        onSave = { updated ->
                            repository.saveScript(updated)
                            repository.setActiveScriptId(updated.id)
                            editingScript = null
                            editingScriptIsNew = false
                            refreshState()
                        }
                    )
                } else {
                    MainTabsScreen(
                        scripts = scripts,
                        activeScriptId = activeScriptId,
                        overlayGranted = overlayGranted,
                        accessibilityGranted = accessibilityGranted,
                        oemGuide = OemSettingsNavigator.currentGuide(),
                        themePreference = themePreference,
                        onThemePreferenceChange = ::updateThemePreference,
                        onOpenOverlayPermission = ::openOverlaySettings,
                        onOpenAccessibilityPermission = ::openAccessibilitySettings,
                        onOpenCompatibilitySettings = ::openCompatibilitySettings,
                        onStartFloating = ::startFloating,
                        onCreateScript = ::createScript,
                        onOpenPreset = ::openPreset,
                        onEditScript = {
                            editingScriptIsNew = false
                            editingScript = it
                        },
                        onSelectScript = ::selectScript,
                        onDeleteScript = ::deleteScript
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::repository.isInitialized) refreshState()
    }

    private fun refreshState() {
        scripts = repository.getScripts()
        activeScriptId = repository.getActiveScript()?.id
        overlayGranted = PermissionUtils.canDrawOverlays(this)
        accessibilityGranted = PermissionUtils.isAccessibilityEnabled(this)
    }

    private fun updateThemePreference(preference: AppThemePreference) {
        themePreference = preference
        AppearanceSettings.setTheme(this, preference)
    }

    private fun openOverlaySettings() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun openCompatibilitySettings() {
        val opened = OemSettingsNavigator.openCompatibilitySettings(this)
        val message = if (opened) {
            "请按教程开启悬浮窗、自启动和后台运行"
        } else {
            "未找到专用设置页，请在系统设置里手动开启权限"
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun startFloating(scriptId: String) {
        if (!PermissionUtils.canDrawOverlays(this)) {
            openOverlaySettings()
            return
        }

        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        repository.setActiveScriptId(scriptId)
        refreshState()
        ContextCompat.startForegroundService(
            this,
            Intent(this, FloatingControlService::class.java)
                .setAction(FloatingControlService.ACTION_SHOW)
                .putExtra(FloatingControlService.EXTRA_SCRIPT_ID, scriptId)
        )
    }

    private fun createScript() {
        val newScript = TapScript(
            name = "新脚本 ${scripts.size + 1}",
            loopCount = 0,
            actions = emptyList()
        )
        editingScriptIsNew = true
        editingScript = newScript
    }

    private fun createPreset(kind: PresetKind): TapScript {
        val preset = repository.saveScript(kind.toScript(scripts.size + 1))
        repository.setActiveScriptId(preset.id)
        refreshState()
        Toast.makeText(this, "已生成预设：${preset.name}", Toast.LENGTH_SHORT).show()
        return preset
    }

    private fun openPreset(kind: PresetKind) {
        val preset = createPreset(kind)
        startFloating(preset.id)
    }

    private fun selectScript(scriptId: String) {
        repository.setActiveScriptId(scriptId)
        refreshState()
    }

    private fun deleteScript(scriptId: String) {
        repository.deleteScript(scriptId)
        refreshState()
    }
}

@Composable
private fun TapperTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val lightColors = lightColorScheme(
        primary = Color(0xFF007AFF),
        onPrimary = Color.White,
        secondary = Color(0xFF0B6B57),
        tertiary = Color(0xFFFF7A45),
        // 页面底色比纯白低一档：白卡片压在 #F5F8FC 上只有 1.06:1，卡片的轮廓读不出来。
        // 换成 #E8EEF6 后与白卡约 1.12:1，配合卡片顶部的 sheen 高光，卡片才会「浮」起来。
        background = Color(0xFFE8EEF6),
        surface = Color.White,
        surfaceVariant = Color(0xFFF0F3F7),
        surfaceDim = Color(0xFFE9EEF5),
        surfaceBright = Color.White,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF9FBFD),
        surfaceContainer = Color(0xFFF4F7FA),
        surfaceContainerHigh = Color(0xFFEFF3F7),
        surfaceContainerHighest = Color(0xFFE8EDF3),
        onSurface = Color(0xFF101828),
        onSurfaceVariant = Color(0xFF667085),
        primaryContainer = Color(0xFFEAF3FF),
        onPrimaryContainer = Color(0xFF0057B8),
        secondaryContainer = Color(0xFFEAF7F2),
        onSecondaryContainer = Color(0xFF0B6B57),
        outline = Color(0xFFD0D5DD),
        outlineVariant = Color(0xFFE3E6EB),
        error = Color(0xFFD92D20),
        onError = Color.White,
        errorContainer = Color(0xFFFEE4E2),
        onErrorContainer = Color(0xFF912018)
    )
    val blackColors = darkColorScheme(
        primary = Color(0xFF409CFF),
        onPrimary = Color(0xFF001C38),
        secondary = Color(0xFF5DD6BC),
        tertiary = Color(0xFFFFA177),
        background = Color.Black,
        surface = Color(0xFF101113),
        surfaceVariant = Color(0xFF191B1F),
        surfaceDim = Color.Black,
        surfaceBright = Color(0xFF303238),
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0A0B0D),
        surfaceContainer = Color(0xFF111215),
        surfaceContainerHigh = Color(0xFF1A1C20),
        surfaceContainerHighest = Color(0xFF24262B),
        onSurface = Color(0xFFF5F7FA),
        onSurfaceVariant = Color(0xFFB8C0CC),
        primaryContainer = Color(0xFF0A3157),
        onPrimaryContainer = Color(0xFFB9DAFF),
        secondaryContainer = Color(0xFF103B33),
        onSecondaryContainer = Color(0xFFA6E8D9),
        outline = Color(0xFF69717D),
        outlineVariant = Color(0xFF30333A),
        error = Color(0xFFFF8A80),
        onError = Color(0xFF5B0000),
        errorContainer = Color(0xFF4D1714),
        onErrorContainer = Color(0xFFFFDAD5)
    )
    MaterialTheme(
        colorScheme = if (darkTheme) blackColors else lightColors,
        content = content
    )
}

private enum class PresetKind {
    LIVE_LIKE,
    SLOW_TAP,
    SLOW_SWIPE,
    SHORT_VIDEO_SWIPE,
    PULL_REFRESH,
    HORIZONTAL_BROWSE
}

private data class PresetInfo(
    val kind: PresetKind,
    val title: String,
    val summary: String
)

private val presetInfos = listOf(
    PresetInfo(
        kind = PresetKind.LIVE_LIKE,
        title = "直播点赞",
        summary = "1 个点击点 · 每秒 7 次 · 适合直播间点赞"
    ),
    PresetInfo(
        kind = PresetKind.SLOW_TAP,
        title = "慢速点击",
        summary = "1 个点击点 · 每 3 秒 1 次"
    ),
    PresetInfo(
        kind = PresetKind.SLOW_SWIPE,
        title = "慢速滑动",
        summary = "1 个滑动动作 · 每 3 秒 1 次"
    ),
    PresetInfo(
        kind = PresetKind.SHORT_VIDEO_SWIPE,
        title = "短视频自动上滑",
        summary = "1 个滑动动作 · 适合连续刷视频"
    ),
    PresetInfo(
        kind = PresetKind.PULL_REFRESH,
        title = "列表下拉刷新",
        summary = "1 个滑动动作 · 适合刷新列表"
    ),
    PresetInfo(
        kind = PresetKind.HORIZONTAL_BROWSE,
        title = "横向轮播滑动",
        summary = "1 个滑动动作 · 适合横向内容"
    )
)

private data class TutorialTopic(
    val title: String,
    val summary: String,
    val steps: List<String>
)

private fun tutorialTopics(): List<TutorialTopic> {
    val featureTopics = listOf(
        TutorialTopic(
            title = "基础连点",
            summary = "权限、浮窗、点位和开始运行",
            steps = listOf(
                "打开连点器，开启悬浮窗和无障碍手势。",
                "选择脚本，点打开浮窗。",
                "把数字点拖到要点击的位置。",
                "点开始后数字点会隐藏，浮窗会缩到侧边；点小浮标可以展开。"
            )
        ),
        TutorialTopic(
            title = "直播点赞",
            summary = "直播间连续点赞的推荐设置",
            steps = listOf(
                "在预设页选择直播点赞并点使用预设。",
                "打开直播间后展开连点器浮窗。",
                "把 1 号点拖到爱心或点赞区域。",
                "推荐每秒 7 次；如果卡顿，调到每秒 4-5 次。"
            )
        ),
        TutorialTopic(
            title = "点位管理",
            summary = "添加、移动、缩放和删除点位",
            steps = listOf(
                "点加号可以增加一个点击点。",
                "轻点数字点，会显示缩小、放大和删除按钮。",
                "使用减号缩小点位，使用加号放大点位，使用叉号删除当前点。",
                "再次轻点数字点，控制按钮会隐藏。"
            )
        ),
        TutorialTopic(
            title = "多点点击模式",
            summary = "顺序执行和同时点击的区别",
            steps = listOf(
                "连续点加号可以添加多个数字点。",
                "把 1、2、3 等数字点分别拖到需要点击的位置。",
                "顺序执行会按数字顺序循环：1 -> 2 -> 3 -> 1。",
                "同时点击会在每一轮一起触发全部点位，并共用每秒点击次数。",
                "同时点击只支持点击动作，不能添加长按或滑动。"
            )
        ),
        TutorialTopic(
            title = "滑动动作",
            summary = "设置自动上滑、横滑和拖动",
            steps = listOf(
                "在脚本编辑页添加滑动动作，会出现起点和终点。",
                "拖动数字点设置滑动起点，拖动 E 点设置滑动终点。",
                "适合自动上滑、横滑和拖动条等操作。",
                "可以在脚本编辑页调整滑动时长和点位大小。"
            )
        ),
        TutorialTopic(
            title = "慢速执行",
            summary = "每 3 秒或每 1.5 秒点击、滑动一次",
            steps = listOf(
                "进入脚本编辑页，展开需要调整的点击或滑动动作。",
                "在「执行间隔」里直接输入秒数，支持小数，例如 1.5 或 2.5。",
                "也可以用 −/+ 步进，或用下面一排快选：0.2 秒到 5 秒。",
                "例如填 3，这项动作每 3 秒触发一次；点击、长按和滑动都支持。"
            )
        ),
        TutorialTopic(
            title = "录屏模式",
            summary = "隐藏点位和悬浮窗，自动操作继续运行",
            steps = listOf(
                "打开浮窗并展开“更多控制”。",
                "点击“录屏隐藏 · 继续运行”后，先阅读警示并记住实体键恢复方式，再点“继续隐藏并运行”。",
                "录屏期间脚本仍会继续点击或滑动。",
                "长按音量＋或音量－约 0.7 秒，控制器会立即恢复。",
                "也可以从通知栏点“显示控制器”，或回到应用点“打开浮窗”。"
            )
        )
    )
    val deviceTopics = OemSettingsNavigator.tutorialGuides().map { guide ->
        TutorialTopic(
            title = "${guide.name} 适配",
            summary = guide.summary,
            steps = guide.steps
        )
    }
    return featureTopics + deviceTopics
}

private fun PresetKind.toScript(index: Int): TapScript {
    return when (this) {
        PresetKind.LIVE_LIKE -> TapScript.defaultScript().copy(name = "直播点赞 $index")
        PresetKind.SLOW_TAP -> TapScript(
            name = "慢速点击 $index",
            loopCount = 0,
            actions = listOf(
                TapAction(
                    name = "慢速点击",
                    type = ActionType.TAP,
                    durationMs = 45L,
                    delayAfterMs = 3000L,
                    randomOffsetPx = 0,
                    randomDelayMs = 0L,
                    markerSizeDp = 58
                )
            )
        )
        PresetKind.SLOW_SWIPE -> TapScript(
            name = "慢速滑动 $index",
            loopCount = 0,
            actions = listOf(
                TapAction(
                    name = "慢速上滑",
                    type = ActionType.SWIPE,
                    startXRatio = 0.50f,
                    startYRatio = 0.78f,
                    endXRatio = 0.50f,
                    endYRatio = 0.28f,
                    durationMs = 420L,
                    delayAfterMs = 3000L,
                    randomOffsetPx = 0,
                    randomDelayMs = 0L,
                    markerSizeDp = 58
                )
            )
        )
        PresetKind.SHORT_VIDEO_SWIPE -> TapScript(
            name = "短视频上滑 $index",
            loopCount = 0,
            actions = listOf(
                TapAction(
                    name = "上滑",
                    type = ActionType.SWIPE,
                    startXRatio = 0.50f,
                    startYRatio = 0.78f,
                    endXRatio = 0.50f,
                    endYRatio = 0.28f,
                    durationMs = 420L,
                    delayAfterMs = 1200L,
                    randomOffsetPx = 0,
                    randomDelayMs = 120L,
                    markerSizeDp = 58
                )
            )
        )
        PresetKind.PULL_REFRESH -> TapScript(
            name = "下拉刷新 $index",
            loopCount = 0,
            actions = listOf(
                TapAction(
                    name = "下拉",
                    type = ActionType.SWIPE,
                    startXRatio = 0.50f,
                    startYRatio = 0.24f,
                    endXRatio = 0.50f,
                    endYRatio = 0.68f,
                    durationMs = 520L,
                    delayAfterMs = 1800L,
                    randomOffsetPx = 0,
                    randomDelayMs = 150L,
                    markerSizeDp = 58
                )
            )
        )
        PresetKind.HORIZONTAL_BROWSE -> TapScript(
            name = "横向轮播 $index",
            loopCount = 0,
            actions = listOf(
                TapAction(
                    name = "左滑",
                    type = ActionType.SWIPE,
                    startXRatio = 0.78f,
                    startYRatio = 0.56f,
                    endXRatio = 0.22f,
                    endYRatio = 0.56f,
                    durationMs = 380L,
                    delayAfterMs = 1300L,
                    randomOffsetPx = 0,
                    randomDelayMs = 120L,
                    markerSizeDp = 58
                )
            )
        )
    }
}

@Composable
private fun rememberPredictiveBackProgress(onBack: () -> Unit): Float {
    var backProgress by remember { mutableStateOf(0f) }

    PredictiveBackHandler(enabled = true) { progress ->
        try {
            progress.collect { event ->
                backProgress = event.progress
            }
            backProgress = 0f
            onBack()
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    return backProgress
}

@Composable
private fun predictiveBackPageModifier(progress: Float): Modifier {
    val density = LocalDensity.current
    return Modifier.graphicsLayer {
        translationX = with(density) { 58.dp.toPx() } * progress
        alpha = 1f - (progress * 0.08f)
        scaleX = 1f - (progress * 0.015f)
        scaleY = 1f - (progress * 0.015f)
    }
}

@Composable
private fun Modifier.screenContentPadding(): Modifier {
    return this
        .padding(WindowInsets.safeDrawing.asPaddingValues())
        .padding(horizontal = UiMetrics.screenHorizontalPadding)
        .padding(top = 20.dp)
}

@Composable
private fun MainTabsScreen(
    scripts: List<TapScript>,
    activeScriptId: String?,
    overlayGranted: Boolean,
    accessibilityGranted: Boolean,
    oemGuide: OemGuide,
    themePreference: AppThemePreference,
    onThemePreferenceChange: (AppThemePreference) -> Unit,
    onOpenOverlayPermission: () -> Unit,
    onOpenAccessibilityPermission: () -> Unit,
    onOpenCompatibilitySettings: () -> Unit,
    onStartFloating: (String) -> Unit,
    onCreateScript: () -> Unit,
    onOpenPreset: (PresetKind) -> Unit,
    onEditScript: (TapScript) -> Unit,
    onSelectScript: (String) -> Unit,
    onDeleteScript: (String) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()
    var privacyVisible by remember { mutableStateOf(false) }
    var tutorialTopic by remember { mutableStateOf<TutorialTopic?>(null) }
    val backgroundColor = MaterialTheme.colorScheme.background
    // 页面底色改成极缓的竖向渐变。原因很实际：底栏是液态玻璃，全靠"背后有东西"才成立；
    // 之前底色是一块死平的 #E8EEF6，白卡片又全是 255，玻璃后面永远是同一个色，
    // 于是不管参数怎么调都读成一块塑料板。给底色一点上下明暗差，玻璃才有可折射的层次。
    val isLightTheme = backgroundColor.luminance() > 0.5f
    // 底部 28% 是纯色平台：底栏上方那条边缘渐隐带（GlassEdgeFade）用一个固定色把内容化掉，
    // 如果它落在一段还在变化的渐变上，两者永远差几个色阶，屏幕上就会看见一条横着的浅色板子。
    // 让渐变提前到底、并在底部保持不变，渐隐带才能真正隐形。
    val backgroundTop = if (isLightTheme) Color(0xFFF4F8FD) else Color(0xFF0B0C0E)
    val backgroundBottom = if (isLightTheme) Color(0xFFDCE5F3) else Color(0xFF16191F)
    val backgroundBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0f to backgroundTop,
            0.72f to backgroundBottom,
            1f to backgroundBottom
        )
    )
    val backdrop = rememberLayerBackdrop {
        drawRect(backgroundBrush)
        drawContent()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        when {
            privacyVisible -> PrivacyPolicyScreen(onBack = { privacyVisible = false })
            tutorialTopic != null -> TutorialDetailScreen(
                topic = tutorialTopic!!,
                onBack = { tutorialTopic = null }
            )
            else -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> HomeScreen(
                            scripts = scripts,
                            activeScriptId = activeScriptId,
                            overlayGranted = overlayGranted,
                            accessibilityGranted = accessibilityGranted,
                            onOpenOverlayPermission = onOpenOverlayPermission,
                            onOpenAccessibilityPermission = onOpenAccessibilityPermission,
                            onStartFloating = onStartFloating,
                            onCreateScript = onCreateScript,
                            onEditScript = onEditScript,
                            onSelectScript = onSelectScript,
                            onDeleteScript = onDeleteScript
                        )

                        1 -> PresetScreen(onOpenPreset = onOpenPreset)

                        2 -> TutorialScreen(onOpenTopic = { tutorialTopic = it })

                        3 -> SettingsScreen(
                            themePreference = themePreference,
                            onThemePreferenceChange = onThemePreferenceChange,
                            oemGuide = oemGuide,
                            onOpenCompatibilitySettings = onOpenCompatibilitySettings,
                            onOpenPrivacy = { privacyVisible = true }
                        )
                    }
                }

            }

            // 曾经在这里叠过一条「内容渐隐带」(GlassEdgeFade)：用一个固定底色把接近底栏的内容
            // 化掉。问题是底色是紧的、卡片投影是渗出来的，两者永远差几个色阶，屏幕上就多出
            // 一条横着的浅色板子 —— 比硬切更难看。内容直接滑到底栏玻璃底下已经是干净的做法。

            LiquidBottomNav(
                currentPage = pagerState.settledPage,
                backdrop = backdrop,
                onSelect = { page -> scope.launch { pagerState.scrollToPage(page) } },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    scripts: List<TapScript>,
    activeScriptId: String?,
    overlayGranted: Boolean,
    accessibilityGranted: Boolean,
    onOpenOverlayPermission: () -> Unit,
    onOpenAccessibilityPermission: () -> Unit,
    onStartFloating: (String) -> Unit,
    onCreateScript: () -> Unit,
    onEditScript: (TapScript) -> Unit,
    onSelectScript: (String) -> Unit,
    onDeleteScript: (String) -> Unit
) {
    val activeScript = scripts.firstOrNull { it.id == activeScriptId } ?: scripts.firstOrNull()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .screenContentPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "首页",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        RunPreparationCard(
            overlayGranted = overlayGranted,
            accessibilityGranted = accessibilityGranted,
            onOpenOverlayPermission = onOpenOverlayPermission,
            onOpenAccessibilityPermission = onOpenAccessibilityPermission
        )

        HomeQuickLaunchCard(
            script = activeScript,
            onStart = { activeScript?.let { onStartFloating(it.id) } },
            onCreate = onCreateScript
        )

        // 这里不再额外加 16dp 横向内边距：外层已经用 screenContentPadding 对齐到 20dp，
        // 再缩一次会让按钮比上下卡片各窄 4dp，边界看不齐。
        LiquidButton(
            label = "新建脚本",
            leadingIcon = Icons.Filled.Add,
            modifier = Modifier.fillMaxWidth(),
            onClick = onCreateScript
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("我的脚本", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text("${scripts.size} 个", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (scripts.isEmpty()) {
            LiquidCard {
                Text("还没有脚本", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "新建脚本或从预设开始",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        scripts.forEach { script ->
            ScriptRow(
                script = script,
                active = script.id == activeScriptId,
                onSelect = { onSelectScript(script.id) },
                onStart = { onStartFloating(script.id) },
                onEdit = { onEditScript(script) },
                onDelete = { onDeleteScript(script.id) }
            )
        }
        Spacer(Modifier.height(UiMetrics.bottomNavContentInset))
    }
}

@Composable
private fun HomeQuickLaunchCard(
    script: TapScript?,
    onStart: () -> Unit,
    onCreate: () -> Unit
) {
    LiquidCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "快速开始",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (script != null) StatusPill("当前脚本")
        }
        Text(
            text = script?.name ?: "创建第一个自动任务",
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 10.dp)
        )
        Text(
            text = if (script == null) {
                "可设置点击、长按、滑动和任意执行间隔"
            } else {
                "${script.actions.size} 个动作 · ${executionModeText(script.executionMode)} · ${primaryRateText(script)}"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
        )
        LiquidButton(
            label = if (script == null) "创建脚本" else "打开浮窗",
            primary = true,
            leadingIcon = if (script == null) Icons.Filled.Add else Icons.Filled.PlayArrow,
            modifier = Modifier.fillMaxWidth(),
            onClick = if (script == null) onCreate else onStart
        )
    }
}

@Composable
private fun PresetScreen(
    onOpenPreset: (PresetKind) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .screenContentPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "预设",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Text(
            text = "慢速执行",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        presetInfos.filter { it.kind == PresetKind.SLOW_TAP || it.kind == PresetKind.SLOW_SWIPE }
            .forEach { preset ->
                PresetCard(
                    preset = preset,
                    onUse = { onOpenPreset(preset.kind) }
                )
            }

        Text(
            text = "常用预设",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 4.dp)
        )

        presetInfos.filterNot { it.kind == PresetKind.SLOW_TAP || it.kind == PresetKind.SLOW_SWIPE }
            .forEach { preset ->
                PresetCard(
                    preset = preset,
                    onUse = { onOpenPreset(preset.kind) }
                )
            }
        Spacer(Modifier.height(UiMetrics.bottomNavContentInset))
    }
}

@Composable
private fun PresetCard(
    preset: PresetInfo,
    onUse: () -> Unit
) {
    val pressInteraction = rememberLiquidPressInteraction()
    val shape = RoundedCornerShape(UiMetrics.cardCorner)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 92.dp)
            .graphicsLayer {
                scaleX = pressInteraction.scale
                scaleY = pressInteraction.scale
            }
            .clickable(
                interactionSource = pressInteraction.interactionSource,
                indication = null,
                onClick = onUse
            ),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    preset.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = preset.summary,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "使用${preset.title}",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(22.dp)
            )
        }
    }
}

@Composable
private fun TutorialScreen(onOpenTopic: (TutorialTopic) -> Unit) {
    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .screenContentPadding()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("教程", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            tutorialTopics().forEach { topic ->
                TutorialRow(topic = topic, onClick = { onOpenTopic(topic) })
            }
            Spacer(Modifier.height(UiMetrics.bottomNavContentInset))
        }
    }
}

@Composable
private fun TutorialRow(topic: TutorialTopic, onClick: () -> Unit) {
    val pressInteraction = rememberLiquidPressInteraction()
    val shape = RoundedCornerShape(UiMetrics.cardCorner)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 82.dp)
            .graphicsLayer {
                scaleX = pressInteraction.scale
                scaleY = pressInteraction.scale
            }
            .clickable(
                interactionSource = pressInteraction.interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = topic.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = topic.summary,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "进入${topic.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun TutorialDetailScreen(topic: TutorialTopic, onBack: () -> Unit) {
    val backProgress = rememberPredictiveBackProgress(onBack)
    AppBackground(modifier = predictiveBackPageModifier(backProgress)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .screenContentPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BackArrowButton(onClick = onBack)
                Text(
                    text = topic.title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            LiquidCard {
                Text(
                    text = topic.summary,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp
                )
                topic.steps.forEachIndexed { index, step ->
                    GuideLine("${index + 1}", step)
                }
            }
        }
    }
}

@Composable
private fun RunPreparationCard(
    overlayGranted: Boolean,
    accessibilityGranted: Boolean,
    onOpenOverlayPermission: () -> Unit,
    onOpenAccessibilityPermission: () -> Unit
) {
    LiquidCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    "运行准备",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            StatusPill("${listOf(overlayGranted, accessibilityGranted).count { it }}/2 已完成")
        }
        Text(
            text = if (overlayGranted && accessibilityGranted) {
                "已具备运行条件"
            } else {
                "开启两项权限后即可正常运行"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
        )
        PermissionRow("悬浮窗权限", overlayGranted, "开启浮窗", onOpenOverlayPermission)
        PermissionRow("无障碍服务", accessibilityGranted, "开启服务", onOpenAccessibilityPermission)
    }
}

@Composable
private fun SettingsScreen(
    themePreference: AppThemePreference,
    onThemePreferenceChange: (AppThemePreference) -> Unit,
    oemGuide: OemGuide,
    onOpenCompatibilitySettings: () -> Unit,
    onOpenPrivacy: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .screenContentPadding()
            .verticalScroll(rememberScrollState())
            // 与首页/预设一致：留出底栏高度，否则最后一张卡会被玻璃底栏盖住、点击也被吞掉。
            .padding(bottom = UiMetrics.bottomNavContentInset),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "设置",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        ThemeSettingsCard(
            themePreference = themePreference,
            onThemePreferenceChange = onThemePreferenceChange
        )

        CompatibilityCard(oemGuide, onOpenCompatibilitySettings)

        LiquidCard(modifier = Modifier.clickable(onClick = onOpenPrivacy)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 不再加前置图标：同一列卡片里只有它带图标，标题会比上下两行右移，看起来像没对齐。
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "隐私政策",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "本地保存 · 无账号 · 无数据上传",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ThemeSettingsCard(
    themePreference: AppThemePreference,
    onThemePreferenceChange: (AppThemePreference) -> Unit
) {
    LiquidCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "主题",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "当前：${themePreference.label}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        }

        LiquidSegmentedControl(
            items = AppThemePreference.entries.map { it.label },
            selectedIndex = AppThemePreference.entries.indexOf(themePreference),
            onSelect = { index ->
                onThemePreferenceChange(AppThemePreference.entries[index])
                true
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
        )
    }
}

@Composable
private fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val backProgress = rememberPredictiveBackProgress(onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(predictiveBackPageModifier(backProgress))
            .screenContentPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BackArrowButton(onClick = onBack)
            Text(
                text = "隐私政策",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        LiquidCard {
            Text("隐私政策", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "生效日期：2026-07-09",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            GuideLine("1", "本应用用于用户主动创建并启动的重复点击、长按和滑动操作。")
            GuideLine("2", "当前版本不需要账号登录，不接入广告、统计、支付或推送 SDK。")
            GuideLine("3", "当前版本不收集、不上传、不出售个人信息。")
            GuideLine("4", "脚本、点位、频率等设置仅保存在本机应用数据中。")
        }

        LiquidCard {
            Text("权限说明", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            GuideLine("1", "悬浮窗权限：用于显示浮窗控制器和可拖动点位。")
            GuideLine("2", "无障碍服务：仅用于执行你主动开始的点击、长按和滑动手势。")
            GuideLine("3", "前台服务：用于在浮窗运行时保持控制器可见，并显示运行通知。")
            GuideLine("4", "本应用不会通过无障碍服务读取、记录或上传屏幕文字、密码、聊天内容。")
        }

        LiquidCard {
            Text("数据保存", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            GuideLine("1", "保存内容包括脚本名称、动作类型、点位坐标比例、点击频率和循环次数。")
            GuideLine("2", "这些数据只保存在手机本地，卸载应用后会随应用数据一起删除。")
            GuideLine("3", "你可以在脚本列表中删除脚本，也可以在系统设置中清除应用数据。")
            GuideLine("4", "当前版本没有云同步功能，不会把脚本上传到服务器。")
        }

        LiquidCard {
            Text("撤回授权", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            GuideLine("1", "关闭悬浮窗：系统设置 > 应用 > 连点器 > 显示在其他应用上层。")
            GuideLine("2", "关闭无障碍：系统设置 > 无障碍 > 连点器。")
            GuideLine("3", "关闭后台运行：系统设置 > 应用 > 连点器 > 电池或耗电管理。")
            GuideLine("4", "撤回权限后，浮窗和自动手势功能将无法继续使用。")
        }

        LiquidCard {
            Text("使用边界", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            GuideLine("1", "请勿将本应用用于违反第三方平台规则、刷量、作弊或影响他人服务的行为。")
            GuideLine("2", "使用本应用产生的第三方平台账号风险，由用户自行判断和承担。")
            GuideLine("3", "如应用商店页面提供开发者联系方式，可通过该入口反馈隐私和权限问题。")
        }
    }
}

@Composable
private fun AppBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val backgroundColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        content()
    }
}

@Composable
private fun LegacyLiquidBottomNav(
    currentPage: Int,
    backdrop: Backdrop,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val items = listOf(
        "首页" to Icons.Filled.Home,
        "预设" to Icons.AutoMirrored.Filled.List,
        "教程" to Icons.Filled.Info
    )
    val containerShape = RoundedCornerShape(UiMetrics.navCorner)
    val sliderShape = RoundedCornerShape(30.dp)
    var sliderTarget by remember { mutableFloatStateOf(currentPage.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var momentumRelease by remember { mutableStateOf(false) }
    var dragDirection by remember { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    val hostView = LocalView.current
    val latestCurrentPage by rememberUpdatedState(currentPage)
    val latestOnSelect by rememberUpdatedState(onSelect)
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
    val sliderPosition by animateFloatAsState(
        targetValue = sliderTarget,
        animationSpec = when {
            dragging || reduceMotion -> snap()
            momentumRelease -> spring(
                dampingRatio = 0.82f,
                stiffness = 440f,
                visibilityThreshold = 0.001f
            )
            else -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 440f,
                visibilityThreshold = 0.001f
            )
        },
        label = "liquid-nav-position"
    )
    val pressProgress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = if (pressed) 900f else 520f,
                visibilityThreshold = 0.001f
            )
        },
        label = "liquid-nav-press"
    )

    LaunchedEffect(currentPage) {
        if (!pressed && !dragging) sliderTarget = currentPage.toFloat()
    }

    BoxWithConstraints(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 6.dp)
            .padding(bottom = 2.dp)
            .fillMaxWidth()
    ) {
        val density = LocalDensity.current
        val interactionHorizontalOverflow = 12.dp
        val interactionVerticalOverflow = 10.dp
        val contentInset = 5.dp
        val visualWidth = maxWidth - interactionHorizontalOverflow * 2
        val itemWidth = (visualWidth - contentInset * 2) / items.size
        val itemWidthPx = with(density) { itemWidth.toPx() }
        val insetPx = with(density) { contentInset.toPx() }
        val horizontalOverflowPx = with(density) { interactionHorizontalOverflow.toPx() }
        val verticalOverflowPx = with(density) { interactionVerticalOverflow.toPx() }
        val hitSlopPx = with(density) { 10.dp.toPx() }
        val containerHeight = 70.dp
        val interactionHeight = containerHeight + interactionVerticalOverflow * 2
        val sliderHeight = 60.dp

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(interactionHeight)
        ) {
        Box(
            modifier = Modifier
                .offset(
                    x = interactionHorizontalOverflow,
                    y = interactionVerticalOverflow
                )
                .width(visualWidth)
                .height(containerHeight)
                .clip(containerShape)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { containerShape },
                    effects = {
                        vibrancy()
                        blur(12.dp.toPx())
                        lens(24.dp.toPx(), 30.dp.toPx())
                    },
                    onDrawSurface = {
                        drawRect(
                            colorScheme.surface.copy(
                                alpha = if (reduceTransparency) 0.98f else 0.72f
                            )
                        )
                    }
                )
        )

        val distanceFromCenter = abs(sliderPosition - sliderPosition.roundToInt())
            .coerceIn(0f, 0.5f)
        val horizontalBulge = pressProgress * 0.26f + distanceFromCenter * 0.12f
        val verticalBulge = pressProgress * 0.22f - distanceFromCenter * 0.015f

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (
                            horizontalOverflowPx +
                                insetPx +
                                sliderPosition * itemWidthPx
                            ).roundToInt(),
                        y = (verticalOverflowPx + insetPx).roundToInt()
                    )
                }
                .width(itemWidth)
                .height(sliderHeight)
                .padding(horizontal = 1.dp)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { sliderShape },
                    effects = {
                        vibrancy()
                        blur(5.dp.toPx())
                        lens(
                            (13.dp.toPx() + 8.dp.toPx() * pressProgress),
                            (20.dp.toPx() + 10.dp.toPx() * pressProgress),
                            chromaticAberration = pressProgress > 0.08f
                        )
                    },
                    highlight = {
                        Highlight.Default.copy(alpha = 0.34f + 0.56f * pressProgress)
                    },
                    shadow = {
                        Shadow(alpha = 0.18f + 0.30f * pressProgress)
                    },
                    innerShadow = {
                        InnerShadow(
                            radius = 8.dp * (0.55f + 0.65f * pressProgress),
                            alpha = 0.28f + 0.54f * pressProgress
                        )
                    },
                    layerBlock = {
                        scaleX = 1f + horizontalBulge
                        scaleY = 1f + verticalBulge
                        translationX = dragDirection * 3.dp.toPx() * pressProgress
                        translationY = 3.dp.toPx() * pressProgress
                    },
                    onDrawSurface = {
                        drawRect(
                            colorScheme.surface.copy(
                                alpha = if (reduceTransparency) {
                                    0.96f
                                } else {
                                    0.28f + 0.10f * pressProgress
                                }
                            )
                        )
                        drawRect(Color.White.copy(alpha = 0.04f + 0.07f * pressProgress))
                    }
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(containerHeight)
                .offset(y = interactionVerticalOverflow)
                .padding(
                    horizontal = interactionHorizontalOverflow + contentInset,
                    vertical = contentInset
                ),
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                LiquidNavItem(
                    label = item.first,
                    icon = item.second,
                    index = index,
                    sliderPosition = sliderPosition,
                    pressProgress = pressProgress,
                    selected = currentPage == index,
                    onClick = {
                        momentumRelease = false
                        sliderTarget = index.toFloat()
                        if (index != currentPage) {
                            hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSelect(index)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(interactionHeight)
                .pointerInput(itemWidthPx, horizontalOverflowPx, verticalOverflowPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pointerId = down.id
                        val startIndex = latestCurrentPage
                        val downX = down.position.x
                        val downIndex = floor(
                            ((downX - horizontalOverflowPx - insetPx) / itemWidthPx)
                                .coerceIn(0f, items.lastIndex + 0.999f)
                        ).toInt().coerceIn(0, items.lastIndex)
                        var totalDx = 0f
                        var dragged = false
                        var cancelled = false
                        var pointerInside = true

                        pressed = true
                        momentumRelease = false
                        dragDirection = (downIndex - startIndex).sign.toFloat()
                        sliderTarget = downIndex.toFloat()

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                if (change == null) {
                                    cancelled = true
                                    break
                                }
                                pointerInside =
                                    change.position.x in -hitSlopPx..(size.width + hitSlopPx) &&
                                        change.position.y in -hitSlopPx..(size.height + hitSlopPx)
                                if (!change.pressed) {
                                    cancelled = !pointerInside
                                    break
                                }

                                val dx = change.positionChange().x
                                totalDx += dx
                                if (!dragged && abs(totalDx) > viewConfiguration.touchSlop) {
                                    dragged = true
                                    dragging = true
                                }
                                if (dragged) {
                                    change.consume()
                                    dragDirection = totalDx.sign
                                    sliderTarget = (downIndex + totalDx / itemWidthPx)
                                        .coerceIn(0f, items.lastIndex.toFloat())
                                }
                            }

                            momentumRelease = dragged

                            val targetIndex = if (cancelled) {
                                startIndex
                            } else if (dragged) {
                                val nearest = sliderTarget.roundToInt()
                                    .coerceIn(0, items.lastIndex)
                                val enteredTargetCenter = nearest != startIndex &&
                                    abs(sliderTarget - nearest) <= 0.25f
                                if (enteredTargetCenter) nearest else startIndex
                            } else {
                                downIndex
                            }

                            sliderTarget = targetIndex.toFloat()
                            dragDirection = (targetIndex - startIndex).sign.toFloat()
                            if (targetIndex != startIndex) {
                                hostView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                latestOnSelect(targetIndex)
                            }
                        } finally {
                            pressed = false
                            dragging = false
                        }
                    }
                }
        )
        }
    }
}

@Composable
private fun LiquidNavItem(
    label: String,
    icon: ImageVector,
    index: Int,
    sliderPosition: Float,
    pressProgress: Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val proximity = (1f - abs(sliderPosition - index)).coerceIn(0f, 1f)
    val contentColor = lerp(Color(0xFF475467), MaterialTheme.colorScheme.primary, proximity)
    val distance = abs(sliderPosition - index)
    val neighborPressure = (1f - abs(distance - 1f)).coerceIn(0f, 1f) * pressProgress
    val scale = 1f + proximity * 0.04f + proximity * pressProgress * 0.07f -
        neighborPressure * 0.02f
    val neighborDirection = (index - sliderPosition).sign

    Surface(
        modifier = modifier
            .height(60.dp)
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = neighborDirection * neighborPressure * 3.dp.toPx()
                translationY = proximity * pressProgress * 2.dp.toPx()
            },
        shape = RoundedCornerShape(UiMetrics.navSliderCorner),
        color = Color.Transparent,
        border = null
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(21.dp)
            )
            Text(
                text = label,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun BackArrowButton(onClick: () -> Unit) {
    val pressInteraction = rememberLiquidPressInteraction()

    Surface(
        modifier = Modifier
            .padding(end = 12.dp)
            .size(UiMetrics.iconButtonSize)
            .graphicsLayer {
                scaleX = pressInteraction.scale
                scaleY = pressInteraction.scale
            }
            .clickable(
                interactionSource = pressInteraction.interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun IconActionButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val pressInteraction = rememberLiquidPressInteraction()
    val contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier
            .size(UiMetrics.iconButtonSize)
            .graphicsLayer {
                scaleX = pressInteraction.scale
                scaleY = pressInteraction.scale
            }
            .then(if (danger) Modifier else Modifier.glassSurface(RoundedCornerShape(UiMetrics.controlCorner), baseAlpha = 0.7f))
            .clickable(
                interactionSource = pressInteraction.interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(UiMetrics.controlCorner),
        color = if (danger) MaterialTheme.colorScheme.errorContainer else Color.Transparent,
        border = if (danger) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
        } else {
            null
        }
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun rememberLiquidPressInteraction(
    enabled: Boolean = true
): LiquidPressInteraction {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    var wasPressed by remember { mutableStateOf(false) }
    val reduceMotion = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }

    LaunchedEffect(pressed, enabled, reduceMotion) {
        if (!enabled) {
            scale.snapTo(1f)
            wasPressed = false
            return@LaunchedEffect
        }

        scale.stop()
        if (reduceMotion) {
            scale.snapTo(if (pressed) 0.985f else 1f)
            wasPressed = pressed
            return@LaunchedEffect
        }
        if (pressed) {
            wasPressed = true
            scale.animateTo(
                targetValue = 0.97f,
                animationSpec = tween(durationMillis = 70)
            )
        } else if (wasPressed) {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    return LiquidPressInteraction(
        scale = scale.value,
        interactionSource = interactionSource
    )
}

@Composable
private fun LiquidButton(
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit
) {
    val pressInteraction = rememberLiquidPressInteraction(enabled = enabled)
    val shape = RoundedCornerShape(UiMetrics.controlCorner)
    val backgroundColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant
        primary -> MaterialTheme.colorScheme.primary
        danger -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        primary -> MaterialTheme.colorScheme.onPrimary
        danger -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        primary -> MaterialTheme.colorScheme.primary
        danger -> MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    // 一屏只留一个实心 primary（主 CTA）。次级按钮走玻璃面，避免整页都是实心色块。
    val glass = enabled && !primary && !danger

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressInteraction.scale
                scaleY = pressInteraction.scale
            }
            .defaultMinSize(minHeight = UiMetrics.controlHeight)
            .then(if (glass) Modifier.glassSurface(shape, baseAlpha = 0.7f) else Modifier)
            .clickable(
                enabled = enabled,
                interactionSource = pressInteraction.interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = shape,
        color = if (glass) Color.Transparent else backgroundColor,
        border = if (glass) null else BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier
                        .size(19.dp)
                        .padding(end = 3.dp)
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(label, color = textColor, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * 玻璃表面：半透明底 + 顶部高光 + 由亮到暗的单色描边。
 *
 * 这里不做真实折射 —— 那需要 backdrop 采样，只有浮在滚动内容之上的元素（底栏、分段控件）
 * 才付得起这个开销。卡片和按钮用「透一点的底 + 一道顶部高光 + 一道单色边」就足以读成玻璃，
 * 而且不会像多色渐变描边那样显脏。
 */
@Composable
private fun Modifier.glassSurface(
    shape: Shape,
    baseAlpha: Float = 0.82f,
    sheenScale: Float = 1f
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.surface.luminance() > 0.5f
    val base = scheme.surface.copy(alpha = if (isLight) baseAlpha else baseAlpha * 0.88f)
    val sheen = listOf(
        Color.White.copy(alpha = (if (isLight) 0.52f else 0.10f) * sheenScale),
        Color.White.copy(alpha = (if (isLight) 0.04f else 0.01f) * sheenScale)
    )
    val rim = listOf(
        Color.White.copy(alpha = if (isLight) 0.95f else 0.20f),
        scheme.outlineVariant.copy(alpha = if (isLight) 0.85f else 0.62f)
    )
    return this
        .clip(shape)
        .drawBehind { drawRect(base) }
        .background(Brush.verticalGradient(sheen), shape)
        .border(BorderStroke(1.dp, Brush.verticalGradient(rim)), shape)
}

@Composable
private fun LiquidCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(UiMetrics.cardCorner)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(shape)
            .padding(UiMetrics.cardPadding),
        content = content
    )
}

@Composable
private fun PermissionRow(
    title: String,
    enabled: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Icon(
                    imageVector = if (enabled) Icons.Filled.Check else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (enabled) "已开启" else "未开启",
                    color = if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
        if (!enabled) {
            LiquidButton(actionLabel, modifier = Modifier.width(108.dp), onClick = onClick)
        }
    }
}

@Composable
private fun CompatibilityCard(
    guide: OemGuide,
    onClick: () -> Unit
) {
    LiquidCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "品牌兼容设置", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = "${guide.name} · 后台运行与省电",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "查看${guide.name}兼容设置",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun GuideLine(number: String, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(28.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            modifier = Modifier
                .padding(start = 10.dp)
                .weight(1f)
        )
    }
}

@Composable
private fun ScriptRow(
    script: TapScript,
    active: Boolean,
    onSelect: () -> Unit,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    LiquidCard(modifier = Modifier.clickable(onClick = onSelect)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(script.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = "${script.actions.size} 个动作 · ${executionModeText(script.executionMode)} · ${primaryRateText(script)} · ${loopText(script.loopCount)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 3.dp)
                )
            }
            if (active) StatusPill("当前", accent = true)
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 每张脚本卡都放实心 primary 会让首页出现一列蓝按钮，主次关系消失。
            // 列表里用玻璃面按钮，整页只保留「快速开始」那一颗实心主 CTA。
            LiquidButton(
                label = "打开浮窗",
                leadingIcon = Icons.Filled.PlayArrow,
                modifier = Modifier.weight(1f),
                onClick = onStart
            )
            IconActionButton(
                icon = Icons.Filled.Edit,
                contentDescription = "编辑脚本",
                onClick = onEdit
            )
            Box {
                IconActionButton(
                    icon = Icons.Filled.MoreVert,
                    contentDescription = "更多操作",
                    onClick = { menuExpanded = true }
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.width(176.dp),
                    shape = RoundedCornerShape(UiMetrics.controlCorner),
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    DropdownMenuItem(
                        text = { Text("删除脚本", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            showDeleteConfirmation = true
                        }
                    )
                }
            }
        }
    }

    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            shape = RoundedCornerShape(UiMetrics.cardCorner),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("删除脚本？", fontWeight = FontWeight.SemiBold) },
            text = { Text("确定删除“${script.name}”吗？删除后无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmation = false
                        onDelete()
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) {
                    Text("取消")
                }
            }
        )
    }
}

/**
 * 状态胶囊。
 *
 * 整页只留一个强调色：默认用中性底，只有真正表达「这是当前选中」时才用 primary 淡底。
 * 之前所有胶囊都用 secondaryContainer（淡绿），一个屏幕上同时出现蓝 CTA 和绿胶囊，
 * 读起来像两套主题拼在一起。
 */
@Composable
private fun StatusPill(text: String, accent: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(UiMetrics.compactCorner),
        color = if (accent) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    ) {
        Text(
            text = text,
            color = if (accent) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun ScriptEditorScreen(
    script: TapScript,
    isNewScript: Boolean,
    onBack: () -> Unit,
    onSave: (TapScript) -> Unit
) {
    val context = LocalContext.current
    val maxSimultaneousPoints = remember { GestureDescription.getMaxStrokeCount() }
    var name by remember(script.id) { mutableStateOf(script.name) }
    var loopCount by remember(script.id) { mutableStateOf(script.loopCount.toString()) }
    var loopIntervalSeconds by remember(script.id) {
        mutableStateOf(if (script.loopIntervalMs <= 0L) "" else secondsText(script.loopIntervalMs))
    }
    var executionMode by remember(script.id) { mutableStateOf(script.executionMode) }
    var simultaneousRate by remember(script.id) { mutableStateOf(script.simultaneousRate.toString()) }
    var actions by remember(script.id) { mutableStateOf(script.actions) }
    var addActionIndex by remember(script.id) { mutableStateOf(0) }
    var expandedActionId by remember(script.id) { mutableStateOf<Long?>(null) }
    var showExitConfirmation by remember(script.id) { mutableStateOf(false) }

    fun editedScript(): TapScript = script.copy(
        name = name.ifBlank { "未命名脚本" },
        loopCount = loopCount.toIntOrNull()?.coerceAtLeast(0) ?: 0,
        loopIntervalMs = if (loopIntervalSeconds.isBlank()) {
            0L
        } else {
            parseIntervalMs(loopIntervalSeconds, script.loopIntervalMs, minimumMs = 0L)
        },
        executionMode = executionMode,
        simultaneousRate = simultaneousRate.toIntOrNull()
            ?.coerceIn(1, TapScript.MAX_SIMULTANEOUS_RATE) ?: script.simultaneousRate,
        actions = actions
    )

    fun requestExit() {
        if (isNewScript || editedScript() != script) {
            showExitConfirmation = true
        } else {
            onBack()
        }
    }

    val backProgress = rememberPredictiveBackProgress(::requestExit)
    AppBackground(modifier = predictiveBackPageModifier(backProgress)) {
        Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .screenContentPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BackArrowButton(onClick = ::requestExit)
                Text("编辑脚本", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }

            LiquidCard {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("脚本名称") },
                    singleLine = true,
                    shape = RoundedCornerShape(UiMetrics.controlCorner),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("无限循环", fontWeight = FontWeight.SemiBold)
                        Text(
                            "关闭后可设置执行次数",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Switch(
                        checked = loopCount == "0",
                        onCheckedChange = { infinite -> loopCount = if (infinite) "0" else "1" }
                    )
                }
                if (loopCount != "0") {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = loopCount,
                        onValueChange = { loopCount = it.filter(Char::isDigit) },
                        label = { Text("执行次数") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(UiMetrics.controlCorner),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = loopIntervalSeconds,
                    onValueChange = { loopIntervalSeconds = filterDecimalInput(it) },
                    label = { Text("每轮间隔（秒）") },
                    placeholder = { Text("留空表示不等待") },
                    supportingText = { Text("每轮动作全部跑完后再等这么久，支持小数") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(UiMetrics.controlCorner),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(14.dp))
                Text("执行方式", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                LiquidSegmentedControl(
                    items = listOf("顺序执行", "同时点击"),
                    selectedIndex = if (executionMode == ExecutionMode.SEQUENTIAL) 0 else 1,
                    onSelect = { index ->
                        if (index == 0) {
                            executionMode = ExecutionMode.SEQUENTIAL
                            true
                        } else {
                            when {
                                actions.any { it.type != ActionType.TAP } -> {
                                    Toast.makeText(context, "请先删除长按和滑动动作", Toast.LENGTH_SHORT).show()
                                    false
                                }
                                actions.size > maxSimultaneousPoints -> {
                                    Toast.makeText(
                                        context,
                                        "同时点击最多支持 $maxSimultaneousPoints 个点位",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    false
                                }
                                else -> {
                                    executionMode = ExecutionMode.SIMULTANEOUS
                                    addActionIndex = 0
                                    true
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (executionMode == ExecutionMode.SIMULTANEOUS) {
                    Spacer(Modifier.height(10.dp))
                    NumberField(
                        label = "频率（次/秒）",
                        value = simultaneousRate,
                        modifier = Modifier.fillMaxWidth(),
                        onChange = { simultaneousRate = it }
                    )
                }
            }

            LiquidCard {
                Text("添加动作", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Spacer(Modifier.height(10.dp))
                LiquidSegmentedControl(
                    items = listOf("点击", "长按", "滑动"),
                    selectedIndex = addActionIndex,
                    enabled = listOf(
                        executionMode != ExecutionMode.SIMULTANEOUS || actions.size < maxSimultaneousPoints,
                        executionMode == ExecutionMode.SEQUENTIAL,
                        executionMode == ExecutionMode.SEQUENTIAL
                    ),
                    onSelect = { index ->
                        val type = when (index) {
                            1 -> ActionType.LONG_PRESS
                            2 -> ActionType.SWIPE
                            else -> ActionType.TAP
                        }
                        val title = when (type) {
                            ActionType.TAP -> "点击"
                            ActionType.LONG_PRESS -> "长按"
                            ActionType.SWIPE -> "滑动"
                        }
                        val newAction = TapAction(
                            name = "$title ${actions.size + 1}",
                            type = type,
                            durationMs = when (type) {
                                ActionType.TAP -> 45L
                                ActionType.LONG_PRESS -> 650L
                                ActionType.SWIPE -> 350L
                            }
                        )
                        addActionIndex = index
                        actions = actions + newAction
                        expandedActionId = newAction.id
                        true
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            actions.forEachIndexed { index, action ->
                ActionEditor(
                    index = index,
                    action = action,
                    simultaneousMode = executionMode == ExecutionMode.SIMULTANEOUS,
                    expanded = expandedActionId == action.id,
                    onExpandedChange = { expanded ->
                        expandedActionId = if (expanded) action.id else null
                    },
                    onChange = { updated -> actions = actions.map { if (it.id == updated.id) updated else it } },
                    onDelete = {
                        actions = actions.filterNot { it.id == action.id }
                        if (expandedActionId == action.id) expandedActionId = null
                    }
                )
            }

            Spacer(Modifier.height(12.dp))
        }

        LiquidButton(
            label = "保存脚本",
            primary = true,
            // imePadding：键盘弹出时把主 CTA 顶到键盘上方。之前它被键盘盖住，
            // 用户填完间隔要按返回键收键盘才点得到「保存脚本」。
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = UiMetrics.screenHorizontalPadding, vertical = 12.dp)
                .fillMaxWidth(),
            onClick = { onSave(editedScript()) }
        )
        }
    }

    if (showExitConfirmation) {
        AlertDialog(
            onDismissRequest = { showExitConfirmation = false },
            shape = RoundedCornerShape(UiMetrics.cardCorner),
            title = { Text("退出编辑？", fontWeight = FontWeight.SemiBold) },
            text = { Text("本次修改尚未保存。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitConfirmation = false
                        onBack()
                    }
                ) {
                    Text("放弃修改", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirmation = false }) {
                    Text("继续编辑")
                }
            }
        )
    }
}

@Composable
private fun ActionEditor(
    index: Int,
    action: TapAction,
    simultaneousMode: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onChange: (TapAction) -> Unit,
    onDelete: () -> Unit
) {
    var showAdvanced by remember(action.id) { mutableStateOf(false) }
    val actionType = when (action.type) {
        ActionType.TAP -> "点击"
        ActionType.LONG_PRESS -> "长按"
        ActionType.SWIPE -> "滑动"
    }
    val position = if (action.type == ActionType.SWIPE) {
        "起点 ${percentText(action.startXRatio)}, ${percentText(action.startYRatio)} → 终点 ${percentText(action.endXRatio)}, ${percentText(action.endYRatio)}"
    } else {
        "${percentText(action.startXRatio)}·${percentText(action.startYRatio)}"
    }
    val rate = if (simultaneousMode) "共用脚本频率" else intervalText(action.delayAfterMs)

    LiquidCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(action.displayName(index), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "$actionType · $rate · $position",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            TextButton(onClick = { onExpandedChange(!expanded) }) {
                Text(if (expanded) "收起" else "编辑")
            }
            ActionDeleteButton(onClick = onDelete)
        }

        if (expanded) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TypeButton("点击", action.type == ActionType.TAP) {
                    onChange(action.copy(type = ActionType.TAP, durationMs = 45L))
                }
                TypeButton("长按", action.type == ActionType.LONG_PRESS, enabled = !simultaneousMode) {
                    onChange(action.copy(type = ActionType.LONG_PRESS, durationMs = 650L))
                }
                TypeButton("滑动", action.type == ActionType.SWIPE, enabled = !simultaneousMode) {
                    onChange(action.copy(type = ActionType.SWIPE, durationMs = 350L))
                }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = action.name,
                onValueChange = { onChange(action.copy(name = it)) },
                label = { Text("动作名称") },
                singleLine = true,
                shape = RoundedCornerShape(UiMetrics.controlCorner),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))
            NumberField(
                label = "动作时长（ms）",
                value = action.durationMs.toString(),
                modifier = Modifier.fillMaxWidth(),
                onChange = { onChange(action.copy(durationMs = it.toLongOrNull() ?: action.durationMs)) }
            )

            if (!simultaneousMode) {
                Spacer(Modifier.height(12.dp))
                ActionIntervalEditor(action = action, onChange = onChange)
            }

            if (!simultaneousMode) {
                Spacer(Modifier.height(8.dp))
                NumberField(
                    label = "重复次数",
                    value = action.repeatCount.toString(),
                    modifier = Modifier.fillMaxWidth(),
                    onChange = { onChange(action.copy(repeatCount = it.toIntOrNull()?.coerceAtLeast(1) ?: action.repeatCount)) }
                )
            }

            TextButton(onClick = { showAdvanced = !showAdvanced }) {
                Text(if (showAdvanced) "收起高级设置" else "高级设置")
            }

            if (showAdvanced) {
                NumberField(
                    label = "点位大小（dp，建议 54–64）",
                    value = action.markerSizeDp.toString(),
                    modifier = Modifier.fillMaxWidth(),
                    onChange = {
                        onChange(
                            action.copy(
                                markerSizeDp = it.toIntOrNull()?.coerceIn(38, 88) ?: action.markerSizeDp
                            )
                        )
                    }
                )
                Spacer(Modifier.height(8.dp))
                NumberField(
                    label = "随机偏移（px）",
                    value = action.randomOffsetPx.toString(),
                    modifier = Modifier.fillMaxWidth(),
                    onChange = {
                        onChange(
                            action.copy(
                                randomOffsetPx = it.toIntOrNull()?.coerceAtLeast(0) ?: action.randomOffsetPx
                            )
                        )
                    }
                )
                if (!simultaneousMode) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("随机延迟", fontWeight = FontWeight.SemiBold)
                            Text(
                                "降低重复操作过于机械的感觉",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                        Switch(
                            checked = action.randomDelayMs > 0L,
                            onCheckedChange = { enabled ->
                                onChange(action.copy(randomDelayMs = if (enabled) 50L else 0L))
                            }
                        )
                    }
                }
            }

            Text(
                position,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun ActionIntervalEditor(
    action: TapAction,
    onChange: (TapAction) -> Unit
) {
    val intervalMs = action.delayAfterMs
        .coerceIn(UiMetrics.MIN_INTERVAL_MS, UiMetrics.MAX_INTERVAL_MS)
    // 保留正在输入的文本，例如 "0" 和 "0."，即使当前值受最小间隔限制。
    var rawText by remember(action.id) { mutableStateOf(secondsText(intervalMs)) }
    var submittedInterval by remember(action.id) { mutableLongStateOf(intervalMs) }
    LaunchedEffect(intervalMs) {
        if (submittedInterval != intervalMs) {
            rawText = secondsText(intervalMs)
            submittedInterval = intervalMs
        }
    }

    fun selectInterval(value: Long) {
        rawText = secondsText(value)
        submittedInterval = value
        onChange(action.copy(delayAfterMs = value))
    }

    Text(
        text = "执行间隔",
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        color = MaterialTheme.colorScheme.onSurface
    )
    Text(
        text = "两次之间的等待，可填小数",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = rawText,
            onValueChange = { raw ->
                val cleaned = filterDecimalInput(raw)
                rawText = cleaned
                submittedInterval = parseIntervalMs(cleaned, intervalMs)
                onChange(action.copy(delayAfterMs = submittedInterval))
            },
            label = { Text("间隔") },
            suffix = { Text("秒") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(UiMetrics.controlCorner),
            modifier = Modifier.weight(1f)
        )
        StepButton(text = "−") {
            selectInterval(stepInterval(intervalMs, -1))
        }
        StepButton(text = "+") {
            selectInterval(stepInterval(intervalMs, 1))
        }
    }

    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        INTERVAL_PRESETS_MS.forEach { preset ->
            SelectChip(
                label = presetLabel(preset),
                selected = absDiff(intervalMs, preset) < 25L,
                modifier = Modifier.weight(1f),
                onClick = { selectInterval(preset) }
            )
        }
    }

    Text(
        text = "当前：${intervalText(intervalMs)}",
        color = MaterialTheme.colorScheme.primary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 8.dp)
    )
}

/** 方形步进键：44dp 命中区，视觉与输入框同高。 */
@Composable
private fun StepButton(text: String, onClick: () -> Unit) {
    val pressInteraction = rememberLiquidPressInteraction()
    Surface(
        modifier = Modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = pressInteraction.scale
                scaleY = pressInteraction.scale
            }
            .clickable(
                interactionSource = pressInteraction.interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(UiMetrics.controlCorner),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ActionDeleteButton(onClick: () -> Unit) {
    val pressInteraction = rememberLiquidPressInteraction()
    Surface(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = pressInteraction.scale
                scaleY = pressInteraction.scale
            }
            .clickable(
                interactionSource = pressInteraction.interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.28f))
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "删除动作",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun RowScope.TypeButton(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    SelectChip(
        label = label,
        selected = selected,
        enabled = enabled,
        modifier = Modifier.weight(1f),
        onClick = onClick
    )
}

/**
 * 可选中标签：选中态是"primary 12% 的玻璃底 + primary 文字"，
 * 不再复用实心主色按钮 —— 一屏只留一个实心 primary（主 CTA）。
 */
@Composable
private fun SelectChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val pressInteraction = rememberLiquidPressInteraction(enabled = enabled)
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressInteraction.scale
                scaleY = pressInteraction.scale
            }
            .defaultMinSize(minHeight = 44.dp)
            .clickable(
                enabled = enabled,
                interactionSource = pressInteraction.interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(UiMetrics.controlCorner),
        color = when {
            !enabled -> colors.surfaceVariant.copy(alpha = 0.5f)
            selected -> colors.primary.copy(alpha = 0.12f)
            else -> colors.surface
        },
        border = BorderStroke(
            1.dp,
            when {
                !enabled -> colors.outlineVariant.copy(alpha = 0.5f)
                selected -> colors.primary.copy(alpha = 0.32f)
                else -> colors.outlineVariant
            }
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = when {
                    !enabled -> colors.onSurfaceVariant.copy(alpha = 0.45f)
                    selected -> colors.primary
                    else -> colors.onSurfaceVariant
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(UiMetrics.controlCorner),
        modifier = modifier
    )
}

private val INTERVAL_PRESETS_MS = longArrayOf(200L, 500L, 1_000L, 3_000L, 5_000L)

private fun absDiff(a: Long, b: Long): Long = if (a > b) a - b else b - a

/** 毫秒转秒文本，保留可往返解析的精度。 */
private fun secondsText(intervalMs: Long): String {
    val wholeSeconds = intervalMs / 1000L
    val remainderMs = intervalMs % 1000L
    if (remainderMs == 0L) return wholeSeconds.toString()
    return "$wholeSeconds.${remainderMs.toString().padStart(3, '0').trimEnd('0')}"
}

private fun presetLabel(intervalMs: Long): String =
    if (intervalMs % 1000L == 0L) {
        "${intervalMs / 1000L}秒"
    } else {
        String.format(Locale.US, "%.1f秒", intervalMs / 1000f)
    }

/** 只保留数字与一个小数点，逗号也当小数点，避免中文输入法打不出句点。 */
private fun filterDecimalInput(raw: String): String {
    val builder = StringBuilder()
    var hasDot = false
    raw.forEach { char ->
        when {
            char.isDigit() -> builder.append(char)
            (char == '.' || char == ',') && !hasDot -> {
                hasDot = true
                builder.append('.')
            }
        }
    }
    return builder.toString()
}

/** 允许小数点的秒数输入；空串保留上一次的合法值，避免输入过程被打断。 */
private fun parseIntervalMs(raw: String, fallbackMs: Long, minimumMs: Long = UiMetrics.MIN_INTERVAL_MS): Long {
    val seconds = filterDecimalInput(raw).toDoubleOrNull() ?: return fallbackMs
    return (seconds * 1000).roundToLong().coerceIn(minimumMs, UiMetrics.MAX_INTERVAL_MS)
}

/** 步进随量级自适应：100ms / 500ms / 1s，尽量让 ± 一次跨过"整数秒"。 */
private fun stepInterval(intervalMs: Long, direction: Int): Long {
    val step = when {
        intervalMs < 1000L -> 100L
        intervalMs < 10_000L -> 500L
        else -> 1_000L
    }
    return (intervalMs + direction * step)
        .coerceIn(UiMetrics.MIN_INTERVAL_MS, UiMetrics.MAX_INTERVAL_MS)
}

private fun loopText(loopCount: Int): String = if (loopCount <= 0) "无限循环" else "循环 $loopCount 次"

private fun primaryRateText(script: TapScript): String {
    if (script.executionMode == ExecutionMode.SIMULTANEOUS) {
        return "每秒 ${script.simultaneousRate.coerceIn(1, TapScript.MAX_SIMULTANEOUS_RATE)} 次"
    }
    val action = script.actions.firstOrNull()
    return if (action == null) "暂无动作" else intervalText(action.delayAfterMs)
}

private fun executionModeText(mode: ExecutionMode): String = when (mode) {
    ExecutionMode.SEQUENTIAL -> "顺序执行"
    ExecutionMode.SIMULTANEOUS -> "同时点击"
}

private fun delayToRate(delayMs: Long): Int =
    (1000f / delayMs.coerceAtLeast(1L)).roundToInt().coerceIn(1, 30)

private fun rateToDelay(rate: Int): Long = (1000L / rate.coerceIn(1, 30))

private fun formatDecimal(value: Float): String =
    if (value >= 10f) {
        String.format(Locale.US, "%.0f", value)
    } else {
        String.format(Locale.US, "%.1f", value)
    }

private fun intervalText(intervalMs: Long): String {
    val safeInterval = intervalMs.coerceIn(UiMetrics.MIN_INTERVAL_MS, UiMetrics.MAX_INTERVAL_MS)
    if (safeInterval < 1000L) {
        return "每秒 ${formatDecimal(1000f / safeInterval)} 次"
    }
    return "每 ${secondsText(safeInterval)} 秒 1 次"
}

private fun ratioText(value: Float): String = String.format(Locale.US, "%.3f", value)

/** 用户可见的位置文案用百分比，不暴露内部比例浮点。 */
private fun percentText(value: Float): String =
    "${(value.coerceIn(0f, 1f) * 100f).roundToInt()}%"
