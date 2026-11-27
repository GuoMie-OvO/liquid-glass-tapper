package com.example.tapper

import android.accessibilityservice.GestureDescription
import android.app.AlertDialog
import android.app.Service
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import java.util.Locale

class FloatingControlService : Service() {
    private lateinit var repository: ScriptRepository
    private lateinit var windowManager: WindowManager
    private lateinit var script: TapScript

    private var controllerView: LinearLayout? = null
    private var controllerParams: WindowManager.LayoutParams? = null
    private val markerBindings = mutableListOf<MarkerBinding>()
    private val visibleMarkerControlKeys = mutableSetOf<String>()
    private var markersVisible = true
    private var expanded = false
    private var controllerCollapsed = false
    private var recordingMode = false
    private var recordingConfirmationDialog: AlertDialog? = null
    private val overlayPreferences by lazy {
        getSharedPreferences("floating_ui", MODE_PRIVATE)
    }

    override fun onCreate() {
        super.onCreate()
        repository = ScriptRepository(this)
        windowManager = getSystemService(WindowManager::class.java)
        startAsForegroundService()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_RUNNING || intent?.action == ACTION_HIDE) {
            TapperRuntime.service?.stopScript()
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "需要先打开悬浮窗权限", Toast.LENGTH_SHORT).show()
            stopSelf()
            return START_NOT_STICKY
        }

        val scriptId = intent?.getStringExtra(EXTRA_SCRIPT_ID)
        if (!::script.isInitialized || scriptId != null) {
            script = scriptId?.let { repository.getScript(it) }
                ?: repository.getActiveScript()
                ?: repository.saveScript(TapScript.defaultScript())
        }
        repository.setActiveScriptId(script.id)

        when (intent?.action) {
            ACTION_RECORDING_HIDE -> {
                showRecordingModeConfirmation()
                return START_STICKY
            }

            ACTION_REVEAL -> {
                revealController()
                return START_STICKY
            }
        }

        recordingMode = false
        TapperRuntime.recordingMode = false
        controllerCollapsed = false

        showController()
        refreshMarkers()
        updateNotification()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        recordingConfirmationDialog?.dismiss()
        recordingConfirmationDialog = null
        TapperRuntime.recordingMode = false
        TapperRuntime.service?.stopScript()
        removeMarkers()
        controllerView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        controllerView = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun startAsForegroundService() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "连点器运行状态",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "保持连点器悬浮控制器运行"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val notification = buildNotification()

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun buildNotification(): android.app.Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val launchPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val visibilityAction = if (recordingMode) ACTION_REVEAL else ACTION_RECORDING_HIDE
        val visibilityLabel = if (recordingMode) "显示控制器" else "录屏隐藏"
        val visibilityPendingIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingControlService::class.java).setAction(visibilityAction),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPendingIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, FloatingControlService::class.java).setAction(ACTION_STOP_RUNNING),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (recordingMode) "连点器 · 录屏模式" else "连点器正在运行")
            .setContentText(
                if (recordingMode) "点位与控制器已隐藏，自动操作继续运行" else "悬浮控制器已开启"
            )
            .setContentIntent(launchPendingIntent)
            .addAction(R.drawable.ic_notification, visibilityLabel, visibilityPendingIntent)
            .addAction(R.drawable.ic_notification, "停止", stopPendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    private fun showController() {
        if (controllerView == null) {
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
                clipToPadding = false
                setPadding(8.dp(), 8.dp(), 8.dp(), 10.dp())
                background = liquidGlassBackground(28.dp())
                elevation = 18f
            }

            val params = overlayParams(
                width = WindowManager.LayoutParams.WRAP_CONTENT,
                height = WindowManager.LayoutParams.WRAP_CONTENT
            ).apply {
                val screen = getScreenSize()
                val expandedWidth = 292.dp()
                val rightSide = overlayPreferences.getBoolean("right_side", false)
                gravity = Gravity.TOP or Gravity.START
                x = if (rightSide) {
                    (screen.x - expandedWidth - 12.dp()).coerceAtLeast(0)
                } else {
                    12.dp()
                }
                y = overlayPreferences.getInt("y", 120.dp())
                    .coerceIn(72.dp(), (screen.y - 190.dp()).coerceAtLeast(72.dp()))
            }

            controllerView = root
            controllerParams = params
            windowManager.addView(root, params)
        }

        rebuildController()
    }

    private fun rebuildController() {
        val root = controllerView ?: return
        root.removeAllViews()

        if (controllerCollapsed) {
            buildCollapsedController(root)
            return
        }

        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.NO_GRAVITY
        root.clipChildren = false
        root.clipToPadding = false
        root.setPadding(8.dp(), 8.dp(), 8.dp(), 10.dp())
        root.background = liquidGlassBackground(28.dp())
        root.elevation = 18f

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val header = TextView(this).apply {
            text = "连点器 · ${runnerText()}"
            setTextColor(textPrimary())
            typeface = Typeface.DEFAULT_BOLD
            textSize = 14f
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = true
            setPadding(10.dp(), 7.dp(), 10.dp(), 7.dp())
            background = glassPillBackground()
        }
        attachControllerDrag(header)
        headerRow.addView(
            header,
            LinearLayout.LayoutParams(0, 38.dp(), 1f).apply {
                setMargins(0, 0, 2.dp(), 0)
            }
        )
        headerRow.addView(
            makeHeaderActionButton(R.drawable.ic_tapper_minus, "收起到侧边") { collapseControllerToEdge() }
        )
        headerRow.addView(
            makeHeaderActionButton(R.drawable.ic_tapper_close, "关闭悬浮窗", danger = true) { stopSelf() }
        )
        root.addView(headerRow, LinearLayout.LayoutParams(276.dp(), 42.dp()))

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        topRow.addView(makeControlButton(runButtonIconRes(), runButtonText(), primary = true) { handleRunButton() })
        topRow.addView(makeControlButton(R.drawable.ic_tapper_stop, "停止") {
            TapperRuntime.service?.stopScript()
            markersVisible = true
            refreshMarkers()
            rebuildController()
        })
        topRow.addView(makeControlButton(R.drawable.ic_tapper_add, "添加点击点") { addAction(ActionType.TAP) })
        topRow.addView(makeControlButton(R.drawable.ic_tapper_more, "更多控制") {
            expanded = !expanded
            rebuildController()
        })
        root.addView(topRow, LinearLayout.LayoutParams(276.dp(), LinearLayout.LayoutParams.WRAP_CONTENT))

        // 节奏（慢 / 数值 / 快）是这个版本的主功能，不再藏在「更多」后面 —— 展开与否都要能一键调间隔。
        val tip = TextView(this).apply {
            text = if (script.executionMode == ExecutionMode.SIMULTANEOUS) {
                "同时点击 · 全部点位共用 ${script.simultaneousRate} 次/秒"
            } else {
                "当前节奏：${currentTimingText()} · 在脚本编辑页可精确调整"
            }
            setTextColor(textSecondary())
            textSize = 12f
            setPadding(8.dp(), 8.dp(), 8.dp(), 6.dp())
        }
        root.addView(tip, LinearLayout.LayoutParams(276.dp(), LinearLayout.LayoutParams.WRAP_CONTENT))

        val intervalRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        intervalRow.addView(makeButton("慢", description = "间隔变慢") { adjustTiming(-1) })
        intervalRow.addView(TextView(this).apply {
            text = currentTimingText()
            setTextColor(textStrong())
            typeface = Typeface.DEFAULT_BOLD
            textSize = 14f
            gravity = Gravity.CENTER
            includeFontPadding = true
            background = glassPillBackground()
        }, LinearLayout.LayoutParams(62.dp(), 48.dp()).apply {
            setMargins(3.dp(), 6.dp(), 3.dp(), 5.dp())
        })
        intervalRow.addView(makeButton("快", description = "间隔变快") { adjustTiming(1) })
        root.addView(intervalRow)

        if (!expanded) return

        val moreRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val sequentialMode = script.executionMode == ExecutionMode.SEQUENTIAL
        moreRow.addView(makeButton("长按", enabled = sequentialMode) { addAction(ActionType.LONG_PRESS) })
        moreRow.addView(makeButton("滑动", enabled = sequentialMode) { addAction(ActionType.SWIPE) })
        moreRow.addView(makeButton(if (markersVisible) "隐藏点" else "显示点") {
            markersVisible = !markersVisible
            refreshMarkers()
            rebuildController()
        })
        moreRow.addView(makeButton("删末点") { deleteLastAction() })
        moreRow.addView(makeButton("保存") {
            saveScript()
            Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show()
        })
        root.addView(moreRow)

        root.addView(
            makeFullWidthButton("录屏隐藏 · 继续运行") {
                showRecordingModeConfirmation()
            }
        )

    }

    private fun runnerText(): String = when (TapperRuntime.runnerState.value) {
        RunnerState.RUNNING -> "运行中"
        RunnerState.PAUSED -> "已暂停"
        RunnerState.IDLE -> "待命"
        RunnerState.DISCONNECTED -> "无障碍未连接"
    }

    private fun runButtonText(): String = when (TapperRuntime.runnerState.value) {
        RunnerState.RUNNING -> "暂停"
        RunnerState.PAUSED -> "继续"
        else -> "开始"
    }

    private fun runButtonIconRes(): Int = when (TapperRuntime.runnerState.value) {
        RunnerState.RUNNING -> R.drawable.ic_tapper_pause
        else -> R.drawable.ic_tapper_play
    }

    private fun handleRunButton() {
        var shouldCollapse = false
        when (TapperRuntime.runnerState.value) {
            RunnerState.RUNNING,
            RunnerState.PAUSED -> {
                val service = TapperRuntime.service
                if (service == null) {
                    Toast.makeText(this, "请先开启无障碍服务", Toast.LENGTH_SHORT).show()
                } else if (TapperRuntime.runnerState.value == RunnerState.RUNNING) {
                    service.togglePause()
                    markersVisible = true
                    refreshMarkers()
                } else {
                    markersVisible = false
                    refreshMarkers()
                    service.togglePause()
                    shouldCollapse = true
                }
            }

            else -> startCurrentScript()
        }

        if (shouldCollapse) {
            collapseControllerToEdge()
        } else if (TapperRuntime.runnerState.value != RunnerState.IDLE) {
            rebuildController()
        }
    }

    private fun startCurrentScript() {
        saveScript()
        markersVisible = false
        refreshMarkers()
        val service = TapperRuntime.service
        var started = false
        if (service == null) {
            // 之前只弹一句"请先开启无障碍服务"，点完没有任何去处。
            Toast.makeText(this, "请先开启无障碍服务", Toast.LENGTH_SHORT).show()
            openAccessibilitySettings()
            markersVisible = true
            refreshMarkers()
        } else {
            service.startScript(script)
            Toast.makeText(this, "开始连点", Toast.LENGTH_SHORT).show()
            started = true
        }
        if (started) {
            collapseControllerToEdge()
        } else {
            rebuildController()
        }
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }
    }

    private fun showRecordingModeConfirmation() {
        if (recordingMode || recordingConfirmationDialog?.isShowing == true) return

        recordingConfirmationDialog = AlertDialog.Builder(this)
            .setTitle("隐藏前请确认")
            .setMessage(
                "隐藏后，悬浮窗和全部点位会从屏幕消失，但自动点击或滑动仍会继续。\n\n" +
                    "找回悬浮窗：长按手机音量＋或音量－约 0.7 秒。恢复后即可暂停或停止。"
            )
            .setNegativeButton("取消", null)
            .setPositiveButton("继续隐藏并运行") { _, _ ->
                enterRecordingMode()
            }
            .create()
            .also { dialog ->
                dialog.setOnDismissListener {
                    if (recordingConfirmationDialog === dialog) {
                        recordingConfirmationDialog = null
                    }
                }
                dialog.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
                dialog.show()
            }
    }

    private fun enterRecordingMode() {
        val accessibilityService = TapperRuntime.service
        if (accessibilityService == null) {
            Toast.makeText(this, "请先开启无障碍服务", Toast.LENGTH_SHORT).show()
            return
        }

        saveScript()
        when (TapperRuntime.runnerState.value) {
            RunnerState.RUNNING -> Unit
            RunnerState.PAUSED -> accessibilityService.togglePause()
            RunnerState.IDLE,
            RunnerState.DISCONNECTED -> accessibilityService.startScript(script)
        }

        markersVisible = false
        removeMarkers()
        expanded = false
        controllerCollapsed = false
        recordingMode = true
        TapperRuntime.recordingMode = true
        removeControllerView()
        updateNotification()
        Toast.makeText(this, "录屏模式已开启，自动操作继续运行", Toast.LENGTH_SHORT).show()
    }

    private fun revealController() {
        recordingMode = false
        TapperRuntime.recordingMode = false
        controllerCollapsed = false
        markersVisible = TapperRuntime.runnerState.value !in setOf(
            RunnerState.RUNNING,
            RunnerState.PAUSED
        )
        showController()
        refreshMarkers()
        updateNotification()
        Toast.makeText(this, "控制器已显示", Toast.LENGTH_SHORT).show()
    }

    private fun removeControllerView() {
        controllerView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        controllerView = null
        controllerParams = null
    }

    private fun currentTapRate(): Int {
        if (script.executionMode == ExecutionMode.SIMULTANEOUS) {
            return script.simultaneousRate.coerceIn(1, MAX_TIMING_RATE)
        }
        return delayToRate(currentIntervalMs())
    }

    private fun currentIntervalMs(): Long =
        script.actions.firstOrNull()?.delayAfterMs ?: DEFAULT_INTERVAL_MS

    private fun currentTimingText(): String {
        if (script.executionMode == ExecutionMode.SIMULTANEOUS) {
            return "${script.simultaneousRate.coerceIn(1, MAX_TIMING_RATE)}次/秒"
        }
        if (script.actions.isEmpty()) return "无动作"
        return intervalLabel(currentIntervalMs())
    }

    /**
     * 浮窗的 − + 改的是整条脚本的节奏，不是单个动作：
     * 之前"秒级"分支只改 actions.first()，多动作脚本会各跑各的间隔。
     */
    private fun adjustTiming(delta: Int) {
        if (script.actions.isEmpty()) {
            addAction(ActionType.TAP)
            return
        }

        script = if (script.executionMode == ExecutionMode.SIMULTANEOUS) {
            script.copy(
                simultaneousRate = (script.simultaneousRate + delta).coerceIn(1, MAX_TIMING_RATE)
            )
        } else {
            val nextInterval = stepIntervalMs(currentIntervalMs(), delta)
            script.copy(
                actions = script.actions.map { action ->
                    action.copy(delayAfterMs = nextInterval)
                }
            )
        }
        saveScript()
        rebuildController()
    }

    private fun addAction(type: ActionType) {
        if (script.executionMode == ExecutionMode.SIMULTANEOUS && type != ActionType.TAP) {
            Toast.makeText(this, "同时点击只支持点击动作", Toast.LENGTH_SHORT).show()
            return
        }
        if (
            script.executionMode == ExecutionMode.SIMULTANEOUS &&
            script.actions.size >= GestureDescription.getMaxStrokeCount()
        ) {
            Toast.makeText(
                this,
                "同时点击最多支持 ${GestureDescription.getMaxStrokeCount()} 个点位",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val index = script.actions.size
        val offset = ((index % 5) - 2) * 0.06f
        val duration = when (type) {
            ActionType.TAP -> 45L
            ActionType.LONG_PRESS -> 650L
            ActionType.SWIPE -> 350L
        }

        val action = TapAction(
            name = when (type) {
                ActionType.TAP -> "点击 ${index + 1}"
                ActionType.LONG_PRESS -> "长按 ${index + 1}"
                ActionType.SWIPE -> "滑动 ${index + 1}"
            },
            type = type,
            startXRatio = (0.5f + offset).coerceIn(0.08f, 0.92f),
            startYRatio = (0.5f + offset).coerceIn(0.08f, 0.92f),
            endXRatio = (0.66f + offset).coerceIn(0.08f, 0.92f),
            endYRatio = (0.5f + offset).coerceIn(0.08f, 0.92f),
            durationMs = duration,
            delayAfterMs = if (type == ActionType.TAP) 150L else 500L,
            randomOffsetPx = if (type == ActionType.TAP) 4 else 0,
            randomDelayMs = if (type == ActionType.TAP) 50L else 0L,
            markerSizeDp = if (type == ActionType.TAP) 58 else 54
        )

        script = script.copy(actions = script.actions + action)
        saveScript()
        markersVisible = true
        refreshMarkers()
        Toast.makeText(this, "已添加，可拖动标记", Toast.LENGTH_SHORT).show()
    }

    private fun deleteLastAction() {
        val last = script.actions.lastOrNull()
        if (last == null) {
            Toast.makeText(this, "没有可删除的点", Toast.LENGTH_SHORT).show()
            return
        }
        deleteAction(last.id)
    }

    private fun deleteAction(actionId: Long) {
        visibleMarkerControlKeys.remove(markerKey(actionId, MarkerRole.START))
        visibleMarkerControlKeys.remove(markerKey(actionId, MarkerRole.END))
        script = script.copy(actions = script.actions.filterNot { it.id == actionId })
        saveScript()
        refreshMarkers()
        Toast.makeText(this, "已删除点位", Toast.LENGTH_SHORT).show()
    }

    private fun resizeActionMarker(actionId: Long, deltaDp: Int) {
        script = script.copy(
            actions = script.actions.map { action ->
                if (action.id == actionId) {
                    action.copy(markerSizeDp = (action.markerSizeDp + deltaDp).coerceIn(38, 88))
                } else {
                    action
                }
            }
        )
        saveScript()
        refreshMarkers()
    }

    private fun saveScript() {
        script = repository.saveScript(script)
    }

    private fun refreshMarkers() {
        removeMarkers()
        if (!markersVisible) return

        script.actions.forEachIndexed { index, action ->
            addMarker(action, index, MarkerRole.START)
            if (action.type == ActionType.SWIPE) {
                addMarker(action, index, MarkerRole.END)
            }
        }
    }

    private fun delayToRate(delayMs: Long): Int =
        (1000f / delayMs.coerceAtLeast(1L)).roundToInt().coerceIn(1, MAX_TIMING_RATE)

    private fun rateToDelay(rate: Int): Long = 1000L / rate.coerceIn(1, MAX_TIMING_RATE)

    /** 与编辑页一致的步进：100ms / 500ms / 1s，随量级自适应。 */
    private fun stepIntervalMs(intervalMs: Long, direction: Int): Long {
        val step = when {
            intervalMs < 1000L -> 100L
            intervalMs < 10_000L -> 500L
            else -> 1_000L
        }
        return (intervalMs + direction * step).coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
    }

    private fun intervalLabel(intervalMs: Long): String {
        val safeInterval = intervalMs.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
        return if (safeInterval < 1000L) {
            val rate = 1000f / safeInterval
            val text = if (rate >= 10f) {
                String.format(Locale.US, "%.0f", rate)
            } else {
                String.format(Locale.US, "%.1f", rate)
            }
            "${text}次/秒"
        } else {
            val seconds = if (safeInterval % 1000L == 0L) {
                (safeInterval / 1000L).toString()
            } else {
                String.format(Locale.US, "%.1f", safeInterval / 1000f)
            }
            "${seconds}秒/次"
        }
    }

    private fun removeMarkers() {
        markerBindings.forEach { binding ->
            runCatching { windowManager.removeView(binding.view) }
        }
        markerBindings.clear()
    }

    private fun addMarker(action: TapAction, index: Int, role: MarkerRole) {
        val controlsVisible = markerKey(action.id, role) in visibleMarkerControlKeys
        val markerSize = action.markerSizeDp.coerceIn(38, 88).dp()
        val controlHeight = 40.dp()
        val markerGap = if (controlsVisible) 6.dp() else 0
        val markerTopOffset = if (controlsVisible) controlHeight + markerGap else 0
        val rootWidth = if (controlsVisible) max(markerSize + 52.dp(), 116.dp()) else markerSize
        val rootHeight = markerTopOffset + markerSize
        val screen = getScreenSize()
        val xRatio = if (role == MarkerRole.END) action.endXRatio else action.startXRatio
        val yRatio = if (role == MarkerRole.END) action.endYRatio else action.startYRatio

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 0, 0, 0)
        }

        val controlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = liquidGlassBackground(18.dp())
            elevation = 10f
        }
        controlRow.addView(markerMiniButton(R.drawable.ic_tapper_minus) { resizeActionMarker(action.id, -4) })
        controlRow.addView(markerMiniButton(R.drawable.ic_tapper_add) { resizeActionMarker(action.id, 4) })
        controlRow.addView(markerMiniButton(R.drawable.ic_tapper_close, danger = true) { deleteAction(action.id) })
        if (controlsVisible) {
            root.addView(controlRow, LinearLayout.LayoutParams(rootWidth, controlHeight))
        }

        val marker = TextView(this).apply {
            text = if (role == MarkerRole.END) "E${index + 1}" else "${index + 1}"
            setTextColor(Color.WHITE)
            textSize = (action.markerSizeDp.coerceIn(38, 88) / 3.7f).coerceIn(12f, 22f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = markerGlassBackground(
                if (role == MarkerRole.END) Color.rgb(64, 120, 172) else Color.rgb(0, 122, 255)
            )
            elevation = 12f
        }
        root.addView(marker, LinearLayout.LayoutParams(markerSize, markerSize).apply {
            topMargin = markerGap
        })

        val params = overlayParams(rootWidth, rootHeight).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ((xRatio.coerceIn(0f, 1f) * screen.x) - rootWidth / 2f).roundToInt()
            y = ((yRatio.coerceIn(0f, 1f) * screen.y) - markerTopOffset - markerSize / 2f).roundToInt()
        }

        attachMarkerDrag(marker, root, params, action.id, role, rootWidth, markerTopOffset, markerSize)
        windowManager.addView(root, params)
        markerBindings.add(MarkerBinding(root, params, action.id, role))
    }

    private fun buildCollapsedController(root: LinearLayout) {
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.setPadding(6.dp(), 6.dp(), 6.dp(), 6.dp())
        root.background = collapsedBubbleBackground()
        root.elevation = 20f

        val bubble = TextView(this).apply {
            text = if (TapperRuntime.runnerState.value == RunnerState.RUNNING) "Ⅱ" else "▶"
            contentDescription = when (TapperRuntime.runnerState.value) {
                RunnerState.RUNNING -> "连点器正在运行，点按展开"
                RunnerState.PAUSED -> "连点器已暂停，点按展开"
                RunnerState.DISCONNECTED -> "连点器未连接无障碍，点按展开"
                RunnerState.IDLE -> "连点器待命，点按展开"
            }
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = collapsedBubbleFaceBackground()
        }
        attachCollapsedControllerDrag(bubble)
        root.addView(bubble, LinearLayout.LayoutParams(32.dp(), 32.dp()))
    }

    private fun collapseControllerToEdge() {
        val root = controllerView ?: return
        val params = controllerParams ?: return
        controllerCollapsed = true
        expanded = false

        val screen = getScreenSize()
        val bubbleSize = 44.dp()
        val edgeInset = 10.dp()
        val currentWidth = if (root.width > 0) root.width else 292.dp()
        val centerX = params.x + currentWidth / 2
        params.x = if (centerX < screen.x / 2) {
            -edgeInset
        } else {
            (screen.x - bubbleSize + edgeInset).coerceAtLeast(0)
        }
        val minY = 72.dp()
        val maxY = (screen.y - bubbleSize - minY).coerceAtLeast(minY)
        params.y = params.y.coerceIn(minY, maxY)

        rebuildController()
        windowManager.updateViewLayout(root, params)
    }

    private fun expandControllerFromBubble() {
        val root = controllerView ?: return
        val params = controllerParams ?: return
        controllerCollapsed = false

        val screen = getScreenSize()
        val expandedWidth = 292.dp()
        params.x = if (params.x > screen.x / 2) {
            (screen.x - expandedWidth - 12.dp()).coerceAtLeast(0)
        } else {
            12.dp()
        }
        val minY = 72.dp()
        val maxY = (screen.y - 190.dp()).coerceAtLeast(minY)
        params.y = params.y.coerceIn(minY, maxY)

        rebuildController()
        windowManager.updateViewLayout(root, params)
    }

    private fun snapCollapsedControllerToEdge() {
        val root = controllerView ?: return
        val params = controllerParams ?: return
        val screen = getScreenSize()
        val width = if (root.width > 0) root.width else 44.dp()
        val height = if (root.height > 0) root.height else 44.dp()
        val edgeInset = 10.dp()

        params.x = if (params.x + width / 2 < screen.x / 2) {
            -edgeInset
        } else {
            (screen.x - width + edgeInset).coerceAtLeast(0)
        }
        val minY = 72.dp()
        val maxY = (screen.y - height - minY).coerceAtLeast(minY)
        params.y = params.y.coerceIn(minY, maxY)
        windowManager.updateViewLayout(root, params)
        saveControllerPlacement(params)
    }

    private fun attachCollapsedControllerDrag(handle: View) {
        val params = controllerParams ?: return
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        val tapSlop = 8.dp()

        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragged = false
                    handle.animatePressDown()
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragged && (abs(dx) > tapSlop || abs(dy) > tapSlop)) {
                        dragged = true
                    }
                    if (dragged) {
                        params.x = startX + dx.roundToInt()
                        params.y = startY + dy.roundToInt()
                        controllerView?.let { windowManager.updateViewLayout(it, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    handle.animatePressRelease()
                    if (dragged) {
                        snapCollapsedControllerToEdge()
                    } else {
                        expandControllerFromBubble()
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    handle.animatePressRelease()
                    snapCollapsedControllerToEdge()
                    true
                }

                else -> true
            }
        }
    }

    private fun attachControllerDrag(handle: View) {
        val params = controllerParams ?: return
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0

        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - downRawX).roundToInt()
                    params.y = startY + (event.rawY - downRawY).roundToInt()
                    controllerView?.let { windowManager.updateViewLayout(it, params) }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    saveControllerPlacement(params)
                    true
                }

                else -> true
            }
        }
    }

    private fun saveControllerPlacement(params: WindowManager.LayoutParams) {
        val screen = getScreenSize()
        val width = controllerView?.width?.takeIf { it > 0 } ?: 292.dp()
        overlayPreferences.edit()
            .putBoolean("right_side", params.x + width / 2 > screen.x / 2)
            .putInt("y", params.y)
            .apply()
    }

    private fun attachMarkerDrag(
        dragHandle: View,
        root: View,
        params: WindowManager.LayoutParams,
        actionId: Long,
        role: MarkerRole,
        rootWidth: Int,
        markerTopOffset: Int,
        markerSize: Int
    ) {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        val tapSlop = 8.dp()

        dragHandle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragged = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragged && (abs(dx) > tapSlop || abs(dy) > tapSlop)) {
                        dragged = true
                    }
                    if (dragged) {
                        params.x = startX + dx.roundToInt()
                        params.y = startY + dy.roundToInt()
                        windowManager.updateViewLayout(root, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (dragged) {
                        updateActionPosition(actionId, role, params, rootWidth, markerTopOffset, markerSize)
                    } else {
                        toggleMarkerControls(actionId, role)
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    true
                }

                else -> true
            }
        }
    }

    private fun toggleMarkerControls(actionId: Long, role: MarkerRole) {
        val key = markerKey(actionId, role)
        if (!visibleMarkerControlKeys.add(key)) {
            visibleMarkerControlKeys.remove(key)
        }
        refreshMarkers()
    }

    private fun markerKey(actionId: Long, role: MarkerRole): String = "$actionId:${role.name}"

    private fun updateActionPosition(
        actionId: Long,
        role: MarkerRole,
        params: WindowManager.LayoutParams,
        rootWidth: Int,
        markerTopOffset: Int,
        markerSize: Int
    ) {
        val screen = getScreenSize()
        val centerX = (params.x + rootWidth / 2f).coerceIn(0f, screen.x.toFloat())
        val centerY = (params.y + markerTopOffset + markerSize / 2f).coerceIn(0f, screen.y.toFloat())
        val xRatio = centerX / screen.x.coerceAtLeast(1)
        val yRatio = centerY / screen.y.coerceAtLeast(1)

        script = script.copy(
            actions = script.actions.map { action ->
                if (action.id != actionId) {
                    action
                } else if (role == MarkerRole.END) {
                    action.copy(endXRatio = xRatio, endYRatio = yRatio)
                } else {
                    action.copy(startXRatio = xRatio, startYRatio = yRatio)
                }
            }
        )
        saveScript()
    }

    private fun makeButton(
        label: String,
        description: String? = null,
        primary: Boolean = false,
        enabled: Boolean = true,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            if (description != null) {
                contentDescription = description
            }
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = true
            setTextColor(
                when {
                    !enabled -> textDisabled()
                    primary -> Color.WHITE
                    else -> textStrong()
                }
            )
            background = if (primary) floatingPrimaryButtonBackground() else floatingGlassButtonBackground()
            minWidth = 42.dp()
            setPadding(8.dp(), 0, 8.dp(), 2.dp())
            if (enabled) {
                applyPressAnimation(onClick)
            } else {
                isEnabled = false
                alpha = 0.62f
            }
            layoutParams = LinearLayout.LayoutParams(
                62.dp(),
                48.dp()
            ).apply {
                setMargins(3.dp(), 6.dp(), 3.dp(), 5.dp())
            }
        }
    }

    /**
     * 悬浮窗图标按钮：用矢量图而不是 "▶ ■ ＋ ⋯ ×" 这类字形。
     * 字形在不同厂商字体里宽度、基线、粗细都不一样，深色下还会显得脏；
     * 矢量图 + 统一 tint 才能和整体玻璃外观对齐。
     */
    private fun makeIconView(
        iconRes: Int,
        description: String,
        tintColor: Int,
        widthDp: Int,
        heightDp: Int,
        paddingDp: Int,
        backgroundDrawable: android.graphics.drawable.Drawable,
        margins: IntArray,
        onClick: () -> Unit
    ): ImageView {
        return ImageView(this).apply {
            setImageResource(iconRes)
            contentDescription = description
            scaleType = ImageView.ScaleType.FIT_CENTER
            imageTintList = ColorStateList.valueOf(tintColor)
            setPadding(paddingDp.dp(), paddingDp.dp(), paddingDp.dp(), paddingDp.dp())
            background = backgroundDrawable
            applyPressAnimation(onClick)
            layoutParams = LinearLayout.LayoutParams(widthDp.dp(), heightDp.dp()).apply {
                setMargins(margins[0].dp(), margins[1].dp(), margins[2].dp(), margins[3].dp())
            }
        }
    }

    private fun makeHeaderActionButton(
        iconRes: Int,
        description: String,
        danger: Boolean = false,
        onClick: () -> Unit
    ): ImageView {
        return makeIconView(
            iconRes = iconRes,
            description = description,
            tintColor = if (danger) dangerText() else textStrong(),
            widthDp = 36,
            heightDp = 34,
            paddingDp = 9,
            backgroundDrawable = if (danger) floatingDangerButtonBackground() else floatingGlassButtonBackground(),
            margins = intArrayOf(2, 2, 0, 2),
            onClick = onClick
        )
    }

    private fun makeControlButton(
        iconRes: Int,
        description: String,
        primary: Boolean = false,
        danger: Boolean = false,
        onClick: () -> Unit
    ): ImageView {
        return makeIconView(
            iconRes = iconRes,
            description = description,
            tintColor = when {
                primary -> Color.WHITE
                danger -> dangerText()
                else -> textStrong()
            },
            widthDp = 65,
            heightDp = 44,
            paddingDp = 12,
            backgroundDrawable = when {
                primary -> floatingPrimaryButtonBackground()
                danger -> floatingDangerButtonBackground()
                else -> floatingGlassButtonBackground()
            },
            margins = intArrayOf(2, 6, 2, 4),
            onClick = onClick
        )
    }

    private fun makeFullWidthButton(
        label: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            contentDescription = label
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = true
            setTextColor(Color.WHITE)
            background = floatingPrimaryButtonBackground()
            applyPressAnimation(onClick)
            layoutParams = LinearLayout.LayoutParams(272.dp(), 44.dp()).apply {
                setMargins(2.dp(), 5.dp(), 2.dp(), 3.dp())
            }
        }
    }

    private fun overlayParams(width: Int, height: Int): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        )
    }

    private fun markerMiniButton(iconRes: Int, danger: Boolean = false, onClick: () -> Unit): ImageView {
        return makeIconView(
            iconRes = iconRes,
            description = if (danger) "删除该点位" else "调整点位大小",
            tintColor = if (danger) dangerText() else textStrong(),
            widthDp = 32,
            heightDp = 32,
            paddingDp = 8,
            backgroundDrawable = if (danger) {
                ovalBackground(pillFill())
            } else {
                roundedBackground(pillFill(), 16.dp(), pillStroke(), 1.dp())
            },
            margins = intArrayOf(2, 2, 2, 2),
            onClick = onClick
        )
    }

    private fun View.applyPressAnimation(onClick: () -> Unit) {
        isClickable = true
        val tapSlop = 8.dp()
        setOnTouchListener { view, event ->
            val inside = event.x >= -tapSlop &&
                event.x <= view.width + tapSlop &&
                event.y >= -tapSlop &&
                event.y <= view.height + tapSlop
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.isPressed = true
                    view.animatePressDown()
                }

                MotionEvent.ACTION_MOVE -> {
                    if (view.isPressed != inside) {
                        view.isPressed = inside
                        if (inside) view.animatePressDown() else view.animatePressRelease()
                    }
                }

                MotionEvent.ACTION_UP -> {
                    val commit = view.isPressed && inside
                    view.isPressed = false
                    if (commit) {
                        view.performClick()
                        onClick()
                    }
                    view.animatePressRelease()
                }

                MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    view.animatePressRelease()
                }
            }
            true
        }
    }

    private fun View.animatePressDown() {
        animate().cancel()
        animate()
            .scaleX(0.94f)
            .scaleY(0.94f)
            .setDuration(65L)
            .start()
    }

    private fun View.animatePressRelease(after: (() -> Unit)? = null) {
        animate().cancel()
        animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(120L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction { after?.invoke() }
            .start()
    }

    private fun roundedBackground(
        fillColor: Int,
        radius: Int,
        strokeColor: Int,
        strokeWidth: Int
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = radius.toFloat()
            if (strokeWidth > 0) {
                setStroke(strokeWidth, strokeColor)
            }
        }
    }

    private fun ovalBackground(fillColor: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            setStroke(2.dp(), Color.WHITE)
        }
    }

    /**
     * 浮窗运行在独立的 Window 里，拿不到 Compose 的 colorScheme，
     * 只能自己按 uiMode 选一套配色：之前 41 处颜色全写死，深色模式下面板仍然是白色玻璃。
     */
    private val nightMode: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun textPrimary(): Int =
        if (nightMode) Color.rgb(236, 241, 248) else Color.rgb(20, 28, 35)

    private fun textSecondary(): Int =
        if (nightMode) Color.rgb(166, 178, 194) else Color.rgb(71, 84, 103)

    private fun textStrong(): Int =
        if (nightMode) Color.rgb(244, 247, 251) else Color.rgb(16, 24, 40)

    private fun textDisabled(): Int =
        if (nightMode) Color.rgb(108, 118, 132) else Color.rgb(152, 162, 179)

    private fun dangerText(): Int =
        if (nightMode) Color.rgb(255, 138, 128) else Color.rgb(210, 38, 38)

    private fun pillFill(): Int =
        if (nightMode) Color.argb(150, 42, 48, 57) else Color.argb(132, 255, 255, 255)

    private fun pillStroke(): Int =
        if (nightMode) Color.argb(140, 92, 102, 116) else Color.argb(145, 255, 255, 255)

    private fun liquidGlassBackground(radius: Int): GradientDrawable {
        val colors = if (nightMode) {
            intArrayOf(
                Color.argb(236, 30, 35, 42),
                Color.argb(214, 20, 24, 30),
                Color.argb(230, 26, 31, 38)
            )
        } else {
            intArrayOf(
                Color.argb(238, 255, 255, 255),
                Color.argb(218, 235, 245, 252),
                Color.argb(232, 255, 255, 255)
            )
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius.toFloat()
            setStroke(
                1.dp(),
                if (nightMode) Color.argb(150, 96, 106, 120) else Color.argb(150, 190, 204, 217)
            )
        }
    }

    private fun floatingGlassButtonBackground(): GradientDrawable {
        val colors = if (nightMode) {
            intArrayOf(
                Color.argb(216, 42, 49, 58),
                Color.argb(184, 27, 33, 40),
                Color.argb(206, 38, 45, 54)
            )
        } else {
            intArrayOf(
                Color.argb(224, 255, 255, 255),
                Color.argb(190, 235, 243, 249),
                Color.argb(218, 255, 255, 255)
            )
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18.dp().toFloat()
            setStroke(
                1.dp(),
                if (nightMode) Color.argb(150, 100, 110, 124) else Color.argb(150, 198, 208, 218)
            )
        }
    }

    private fun floatingPrimaryButtonBackground(): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.rgb(0, 122, 255),
                Color.rgb(0, 93, 221)
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18.dp().toFloat()
        }
    }

    private fun floatingDangerButtonBackground(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (nightMode) Color.argb(214, 60, 27, 27) else Color.argb(224, 255, 248, 247))
            cornerRadius = 18.dp().toFloat()
            setStroke(
                1.dp(),
                if (nightMode) Color.argb(180, 126, 62, 60) else Color.argb(180, 239, 190, 185)
            )
        }
    }

    private fun collapsedBubbleBackground(): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.rgb(0, 122, 255),
                Color.rgb(0, 91, 214)
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999.dp().toFloat()
        }
    }

    private fun collapsedBubbleFaceBackground(): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.argb(92, 255, 255, 255),
                Color.argb(32, 255, 255, 255)
            )
        ).apply {
            shape = GradientDrawable.OVAL
        }
    }

    private fun glassPillBackground(): GradientDrawable {
        val colors = if (nightMode) {
            intArrayOf(
                Color.argb(206, 40, 47, 56),
                Color.argb(176, 26, 32, 39),
                Color.argb(198, 35, 41, 49)
            )
        } else {
            intArrayOf(
                Color.argb(216, 255, 255, 255),
                Color.argb(184, 236, 244, 250),
                Color.argb(208, 255, 255, 255)
            )
        }
        return GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 20.dp().toFloat()
            setStroke(
                1.dp(),
                if (nightMode) Color.argb(130, 96, 106, 120) else Color.argb(130, 194, 207, 219)
            )
        }
    }

    private fun markerGlassBackground(fillColor: Int): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.argb(245, Color.red(fillColor), Color.green(fillColor), Color.blue(fillColor)),
                Color.argb(232, 0, 108, 232)
            )
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(2.dp(), Color.argb(235, 255, 255, 255))
        }
    }

    @Suppress("DEPRECATION")
    private fun getScreenSize(): Point {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            Point().also { point ->
                windowManager.defaultDisplay.getRealSize(point)
            }
        }
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).roundToInt()

    private data class MarkerBinding(
        val view: View,
        val params: WindowManager.LayoutParams,
        val actionId: Long,
        val role: MarkerRole
    )

    private enum class MarkerRole {
        START,
        END
    }

    companion object {
        const val ACTION_SHOW = "com.example.tapper.action.SHOW_FLOATING"
        const val ACTION_HIDE = "com.example.tapper.action.HIDE_FLOATING"
        const val ACTION_RECORDING_HIDE = "com.example.tapper.action.RECORDING_HIDE"
        const val ACTION_REVEAL = "com.example.tapper.action.REVEAL_FLOATING"
        const val ACTION_STOP_RUNNING = "com.example.tapper.action.STOP_RUNNING"
        const val EXTRA_SCRIPT_ID = "script_id"
        private const val NOTIFICATION_CHANNEL_ID = "tap_floating_controller"
        private const val NOTIFICATION_ID = 1207
        private const val DEFAULT_INTERVAL_MS = 200L
        private const val MIN_INTERVAL_MS = 40L
        private const val MAX_INTERVAL_MS = 3_600_000L
        private const val MAX_TIMING_RATE = TapScript.MAX_SIMULTANEOUS_RATE
    }
}
