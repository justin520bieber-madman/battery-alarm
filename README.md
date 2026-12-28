# 充电管家 Battery Alarm

面向 Android 6.0+ 的简单充电阈值闹钟。默认 80%，仅在充电状态下达到阈值时响铃并持续振动；停止后本轮不重复响，拔掉充电器后重置。

## 构建

本项目使用 Android Gradle Plugin 8.7.3、Gradle 8.9+、JDK 17、Android SDK 35。可用 Android Studio 打开项目并构建 `app` 的 debug APK。

也可以将整个项目推送到 GitHub，在 Actions 中运行 `Build Battery Alarm APK`，下载 `battery-alarm-debug-apk` artifact。

## 首次使用

1. 安装 APK 并打开应用。
2. 允许通知权限。
3. 选择提醒阈值（默认 80%）。
4. 点击“开启 80% 充电提醒”。
5. 保留应用通知，并在 vivo 手机的后台管理/自启动设置中允许本应用后台运行。

## 说明

- 本应用只负责响铃和振动提醒，不会切断充电电流。
- Android 通知权限、通知渠道声音、系统音量、勿扰模式以及厂商后台管理可能影响提醒表现。
- Android 13+ 首次启动需要授予通知权限。请在系统设置中确认“80% 充电闹钟”通知渠道允许声音和振动。
