package com.example.tapper

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

object PermissionUtils {
    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    /**
     * 判断无障碍服务是否真的可用。
     *
     * 只看 Settings.Secure 里的字符串不够：部分 OEM（实测 ColorOS）会在后台把这一项
     * 重写或清空，字符串与实际绑定状态可能不一致；反过来，系统也可能用简短写法
     * （`pkg/.Service`）保存，与 [ComponentName.flattenToString] 的长写法不同。
     * 所以这里三条都查：运行中的服务实例 → 系统已启用的服务列表 → 设置里的原始字符串。
     */
    fun isAccessibilityEnabled(context: Context): Boolean {
        if (TapperRuntime.service != null) return true

        val component = ComponentName(context, TapperAccessibilityService::class.java)

        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val inSystemList = manager?.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        )?.any { info ->
            val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
            ComponentName(serviceInfo.packageName, serviceInfo.name) == component
        } == true
        if (inSystemList) return true

        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val shortName = "${component.packageName}/${component.className}"
        val relativeName = "${component.packageName}/.${component.className.removePrefix(component.packageName + ".")}"
        return enabledServices.split(':').any { raw ->
            val serviceName = raw.trim()
            serviceName.equals(shortName, ignoreCase = true) ||
                serviceName.equals(relativeName, ignoreCase = true)
        }
    }
}
