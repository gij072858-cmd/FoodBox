# 食匣 FoodBox

> 软件工程课程作业

食匣 FoodBox 是面向家庭厨房的应用。应用覆盖库存与采购、菜式筛选与可做推荐、多菜并行排程、开饭扣库结算，以及档案、配餐与食历。

桌面端用 Go 和 MyGo 构建原生界面，通过仓储接口访问本地 SQLite。Android 端用 Kotlin 和 Jetpack Compose 构建原生界面，通过 Room 访问本地 SQLite，并接入系统通知与文件选择。两端独立构建，核心厨房功能支持离线使用，业务数据可通过结构化备份导出和导入。

## 安装与更新

在 [GitHub Releases](https://github.com/azurenigmas/FoodBox/releases/latest) 下载 Windows x64 安装器或 Android 正式签名 APK。首次安装后，应用会自动检查更新，也可以从「设置 → 关于 → 检查更新」手动检查。

Windows 通过 MyGo 校验并安装签名更新。Android 下载并校验 APK 后由系统确认安装。如果之前安装的是不同签名的 Android 调试版，请先在应用内导出备份，再卸载调试版、安装正式版并导入。

## 本地构建与运行

### 桌面端（Windows）

在仓库根目录打开 Git Bash。准备 Go 1.27.3 或兼容工具链，首次构建需要获取 `go.mod` 中的依赖。

```bash
cd FoodBox-Desktop-MyGo
go build -o foodbox.exe .
./foodbox.exe
```

也可以在同一目录用 `go tool mygo dev` 启动带热重启的开发模式。应用首次启动会初始化本地 SQLite 和内置数据。

### Android 端

准备 JDK 17、Android SDK 37.2 和 Android SDK Platform-Tools。设备或模拟器至少需要 Android 13（API 33）。用 Android Studio 打开 `FoodBox-Android-Kotlin`，选择本机 SDK，完成 Gradle 同步后运行 `app`。也可在 Git Bash 中设置当前会话的 `ANDROID_HOME`，然后执行以下命令。

```bash
cd FoodBox-Android-Kotlin
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

安装完成后在设备上打开「食匣」。私厨的在线 AI 配餐需要使用者自行在应用设置中填写密钥，核心功能和本地配餐可直接使用。

## 发布约定

两端版本名与 Release 标签对应，例如 `0.2.0` 对应 `v0.2.0`。每次发布都递增 Android 的 `versionCode`，使用原发布密钥签名，并将 APK 命名为 `foodbox-android-<versionCode>.apk`。

Windows 使用原 MyGo 更新签名密钥运行 `go tool mygo build -platform windows/amd64`。将安装器、`update-windows-amd64.json` 及清单引用的更新包一同上传。两端资产齐备后再将 Release 设为最新版本。
