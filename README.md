# 连点器 · Liquid Glass Tapper

一款面向 Android 新手的自动点击工具，使用 Jetpack Compose 构建，并尝试将液态玻璃材质、直接操控和弹性动画带到 Android 连点器中。

> 当前版本：1.0.30  
> 系统要求：Android 10 及以上

## 功能

- 点击、长按和滑动动作
- 顺序执行与多点同时点击
- 支持高速连点，也支持“每几秒执行一次”的慢速点击和滑动
- 可拖动的悬浮控制器与屏幕点位
- 录屏隐藏模式：隐藏悬浮窗和点位后继续执行
- 长按实体音量 `+` 或 `-` 键找回已隐藏的悬浮窗
- 脚本新建、编辑、删除和常用预设
- 跟随系统、浅色和深黑主题
- 液态玻璃底栏与可横滑的玻璃分段选择器
- OPPO、一加、realme、小米、红米和 POCO 等系统的兼容设置提示
- 脚本和设置仅保存在本地，无账号、无云端上传

## 权限说明

应用依赖两项核心权限：

1. **悬浮窗权限**：显示控制器和可拖动点位。
2. **无障碍服务**：在用户主动启动脚本后执行手势。

应用不会上传脚本、屏幕内容或个人数据。请仅在合理、合法且获得授权的场景中使用。

## 构建

需要：

- Android Studio 或 JDK 17
- Android SDK 37
- Android 10（API 29）或更高版本的测试设备

Windows：

```powershell
.\gradlew.bat assembleDebug
```

macOS / Linux：

```bash
./gradlew assembleDebug
```

APK 会生成在 `app/build/outputs/apk/debug/`。仓库不包含作者的发布签名文件；如需发布，请使用自己的 keystore。

## 技术栈

- Kotlin
- Jetpack Compose / Material 3
- Android AccessibilityService / GestureDescription
- [Backdrop](https://github.com/Kyant0/Backdrop) 液态玻璃渲染
- Kotlin Coroutines

## 参与贡献

Issue 和 Pull Request 都欢迎。提交兼容问题时，请附上手机型号、Android/厂商系统版本和复现步骤。

## 许可证

本项目使用 [Apache License 2.0](LICENSE) 开源。

