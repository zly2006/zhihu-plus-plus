# Zhihu++ HarmonyOS (OHOS) 构建说明

这个目录用于将 Zhihu++ 主仓库的共享业务、UI 与本地数据库代码编译链接为 HarmonyOS 可用的原生动态库（`libkn.so`）与头文件（`libkn_api.h`）。

## 为什么要做成一个独立的 Gradle 目录？

目前上游 JetBrains 的 Kotlin/Native 与 Compose Multiplatform 还没有原生支持 HarmonyOS（`ohosArm64` / `ohosX64`），编译鸿蒙产物需要依赖 CPF-KMP-CMP 提供的定制工具链与依赖仓库（`maven.eazytec-cloud.com`）。

与此同时，Zhihu++ 还需要持续维护 Android、Desktop、macOS 与 iOS 几个平台。如果直接把仓库根目录的 Kotlin 与 Compose 插件替换成第三方分支，其余所有平台都会跟着绑定到这套工具链上，不仅更新节奏受限，也会增加日常维护和排障的风险。

为了兼顾鸿蒙适配与主线稳定，我们把鸿蒙构建拆成了仓库内的独立 Gradle 工程（不加入仓库根目录的 `settings.gradle.kts`）：

- **其余平台不受影响**：Android、Desktop、macOS、iOS 仍完全使用上游 JetBrains、Google Maven 与 Maven Central 工具链，构建和发布流程保持原样。
- **共享代码只有一份**：本目录通过相对路径直接挂载主仓库的 `shared` 与 `shared-local-db` 源码及 Compose 资源，不需要复制维护两套业务代码。

参与协作时，请将 CPF 仓库地址、插件配置和鸿蒙专用依赖都保留在 `harmony/` 目录内，避免引入到仓库根目录的 Gradle 配置中。

## 目录与模块说明

- `shared-local-db-ohos`
  挂载 `../../shared-local-db` 的 `commonMain` 与 `nativeMain` 源码，结合 CPF 的 `androidx.room3:room3-runtime`、`androidx.sqlite:sqlite-bundled` 与上游 `androidx.room3:room3-compiler` 生成鸿蒙端 Room 3 数据库实现。
- `deps/*`
  包含 8 个目前上游尚未发布 OHOS 构件的纯 Kotlin/KMP 依赖（`ksoup-bundle`、`color-core`、`coil3`、`material-icons`、`material-kolor`、`miuix`、`aboutlibraries`、`markdown-stack`）。为了不在仓库里存放大量第三方源码，这里通过 `deps/extract-sources.gradle.kts` 在构建阶段自动从 Maven Central 拉取对应版本的 `-sources.jar` 并编译为 `ohosArm64` / `ohosX64` KLIB，仓库中只保留少量必要的平台适配胶水代码。
- `shared-ohos`
  挂载主仓库 `../../shared/src/commonMain/kotlin`、`../../shared/src/nativeMain/kotlin` 以及 `../../shared/src/commonMain/composeResources`（资源包名为 `zhihu.shared.generated.resources`），补齐鸿蒙端 `expect/actual` 实现并最终链接生成 `libkn.so` 与 `libkn_api.h`。
  其中，`shared` 里的 `MyModalBottomSheet.kt` 依赖了旧版 Material3 的内部实现，而 CPF 所用的 Material3 1.12.0 已经将这些组件开放为公开 API，因此 `shared-ohos` 在挂载时排除了该文件，改由本模块内的 `OhosModalBottomSheet.kt` 提供等价实现，避免为了版本差异去改动主仓 `commonMain`。

## 如何构建

在 Linux 或 macOS 上都可以直接交叉编译并链接鸿蒙动态库，构建机不需要安装 DevEco Studio。首次运行会自动下载 CPF 的 LLVM 工具链与 OHOS sysroot，建议预留至少 15 GiB 可用磁盘空间：

```bash
cd harmony

# 编译并链接真机架构 (arm64-v8a) Debug 动态库
./gradlew :shared-ohos:linkDebugSharedOhosArm64

# 编译并链接模拟器架构 (x86_64) Debug 动态库
./gradlew :shared-ohos:linkDebugSharedOhosX64
```

构建完成后，产物位于：

- 真机（`arm64-v8a`）：`harmony/shared-ohos/build/bin/ohosArm64/debugShared/libkn.so` 与 `libkn_api.h`
- 模拟器（`x86_64`）：`harmony/shared-ohos/build/bin/ohosX64/debugShared/libkn.so` 与 `libkn_api.h`

## 接入 HarmonyOS ArkTS 工程

1. **挂载 ArkUI 入口**
   将对应架构的 `libkn.so` 和 `libkn_api.h` 引入 DevEco Studio 的 ArkTS 工程原生层，参考 CPF 模板通过 NAPI 调用 `MainArkUIViewController(env)` 来挂载 Compose 根界面。
2. **注入宿主能力**
   在应用启动后、首次读写本地配置和数据库之前，可以通过 `libkn_api.h` 导出的接口把系统能力桥接进来：
   - `configureOhosAppDataDirectoryProvider`：传入应用沙箱数据目录（默认值为 `/data/storage/el2/base/files`）。
   - `OhosHostBridge`：绑定 `appVersionName`、`resourceDirectoryPath`、`onOpenUrl`、`onCopyText`、`onShowToast`。
   - `OhosSystemThemeState.isDark`：跟随系统深浅色切换更新主题状态。
3. **待完善的原生适配项**
   目前 `shared-ohos/src/ohosMain` 中还有三项能力暂以占位实现存在，欢迎后续结合 ArkTS 侧能力逐步补齐：
   - 扫码登录二维码生成（`QrLoginBitmap.ohos.kt`）
   - 系统文件选择器（`OhosPlatformBridge.kt` 中的 `rememberFilePicker`）
   - 原生 TTS 朗读（`NativeArticleSpeechController.ohos.kt`）
