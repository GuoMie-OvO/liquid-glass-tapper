package com.example.tapper

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

data class OemGuide(
    val name: String,
    val summary: String,
    val steps: List<String>
)

object OemSettingsNavigator {
    fun currentGuide(): OemGuide {
        val maker = manufacturerKey()
        return when {
            maker.contains("xiaomi") || maker.contains("redmi") || maker.contains("poco") -> xiaomiGuide
            maker.contains("oppo") || maker.contains("oneplus") || maker.contains("realme") -> oppoGuide
            maker.contains("vivo") || maker.contains("iqoo") -> vivoGuide
            maker.contains("nubia") || maker.contains("redmagic") || maker.contains("zte") -> nubiaGuide
            else -> genericGuide
        }
    }

    fun tutorialGuides(): List<OemGuide> = listOf(
        xiaomiGuide,
        oppoGuide,
        vivoGuide,
        nubiaGuide,
        genericGuide
    )

    fun openCompatibilitySettings(context: Context): Boolean {
        val intents = oemIntents(context) + standardFallbackIntents(context)
        for (intent in intents) {
            if (tryStart(context, intent)) return true
        }
        return false
    }

    private fun oemIntents(context: Context): List<Intent> {
        val maker = manufacturerKey()
        return when {
            maker.contains("xiaomi") || maker.contains("redmi") || maker.contains("poco") -> listOf(
                Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
                component("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                component("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                    .putExtra("extra_pkgname", context.packageName),
                component("com.miui.securitycenter", "com.miui.powercenter.PowerSettings")
            )

            maker.contains("oppo") || maker.contains("oneplus") || maker.contains("realme") -> listOf(
                component("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                component("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                component("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
                component("com.coloros.oppoguardelf", "com.coloros.powermanager.fuelgaue.PowerUsageModelActivity"),
                component("com.coloros.safecenter", "com.coloros.safecenter.permission.PermissionManagerActivity")
            )

            maker.contains("vivo") || maker.contains("iqoo") -> listOf(
                component("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                component("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
                component("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
                component("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.SoftwareManagerActivity"),
                component("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.PurviewTabActivity")
            )

            maker.contains("nubia") || maker.contains("redmagic") || maker.contains("zte") -> listOf(
                component("cn.nubia.security2", "cn.nubia.security.appmanage.selfstart.ui.SelfStartActivity"),
                component("cn.nubia.security2", "cn.nubia.security.appmanage.ui.AppManageActivity"),
                component("cn.nubia.security", "cn.nubia.security.appmanage.selfstart.ui.SelfStartActivity"),
                component("cn.nubia.security", "cn.nubia.security.appmanage.ui.AppManageActivity")
            )

            else -> emptyList()
        }
    }

    private fun standardFallbackIntents(context: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
        Intent(Settings.ACTION_SETTINGS)
    )

    private fun component(packageName: String, className: String): Intent {
        return Intent().setComponent(ComponentName(packageName, className))
    }

    private fun tryStart(context: Context, source: Intent): Boolean {
        val intent = Intent(source).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun manufacturerKey(): String {
        return listOf(Build.MANUFACTURER, Build.BRAND)
            .joinToString(" ")
            .lowercase()
    }

    private val xiaomiGuide = OemGuide(
        name = "小米 / 红米 / POCO",
        summary = "需要打开自启动、悬浮窗、后台弹出界面，并把省电策略设为无限制。",
        steps = listOf(
            "设置 > 应用设置 > 应用管理 > 连点器 > 自启动：开启。",
            "设置 > 应用设置 > 应用管理 > 连点器 > 权限管理：开启显示悬浮窗、后台弹出界面。",
            "设置 > 应用设置 > 应用管理 > 连点器 > 省电策略：选择无限制。",
            "最近任务里长按连点器卡片并锁定，避免被一键清理。"
        )
    )

    private val oppoGuide = OemGuide(
        name = "OPPO / 一加 / realme",
        summary = "ColorOS 系列重点是悬浮窗、后台弹出界面、允许自启动和后台耗电不限制。",
        steps = listOf(
            "设置 > 应用 > 应用管理 > 连点器 > 权限管理：开启悬浮窗和后台弹出界面。",
            "设置 > 应用 > 应用管理 > 连点器 > 耗电管理：允许自启动、允许关联启动、允许后台活动。",
            "设置 > 电池：关闭睡眠待机优化或把连点器设为不限制。",
            "最近任务里锁定连点器，防止手动清理时把悬浮窗服务关掉。"
        )
    )

    private val vivoGuide = OemGuide(
        name = "vivo / iQOO",
        summary = "OriginOS/Funtouch OS 需要打开自启动、悬浮窗、后台弹出界面和后台高耗电。",
        steps = listOf(
            "设置 > 应用与权限 > 权限管理 > 连点器 > 所有权限：开启自启动、悬浮窗、后台弹出界面。",
            "设置 > 电池 > 后台耗电管理：把连点器设为允许后台高耗电。",
            "如果系统提示侧载应用受限，进入应用信息右上角菜单，选择解除限制后再开无障碍和悬浮窗。",
            "最近任务里下滑或点锁定，把连点器固定在后台。"
        )
    )

    private val nubiaGuide = OemGuide(
        name = "努比亚 / 红魔",
        summary = "需要在手机管家或系统应用管理里允许自启动、后台弹出界面、悬浮窗和无限制省电。",
        steps = listOf(
            "设置 > 应用管理 > 连点器 > 权限管理：开启显示在其他应用上层、后台弹出界面。",
            "手机管家 > 权限管理 > 自启动管理：允许连点器自启动。",
            "设置 > 应用管理 > 连点器 > 电池/省电策略：选择无限制。",
            "最近任务里锁定连点器，避免游戏空间或清理加速关闭悬浮窗。"
        )
    )

    private val genericGuide = OemGuide(
        name = "通用 Android",
        summary = "如果不是以上品牌，至少打开悬浮窗、无障碍，并取消电池优化。",
        steps = listOf(
            "设置 > 应用 > 特殊应用权限 > 显示在其他应用上层：允许连点器。",
            "设置 > 无障碍：开启连点器的无障碍手势服务。",
            "设置 > 电池 > 电池优化：把连点器设为不优化或不限制。",
            "使用时保持连点器通知存在，不要在任务管理器里强行清理。"
        )
    )
}
