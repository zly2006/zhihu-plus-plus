# Zhihu++ HarmonyOS (OHOS) 构建与接入说明

这个目录用于将 Zhihu++ 主仓库的共享业务、UI 与本地数据库编译链接为 HarmonyOS 动态库（`libkn.so` + `libkn_api.h`），并配套提供可直接用 DevEco Studio 打开的双轨 ArkTS 壳工程 `harmonyApp/`。

## 为什么要做成一个独立的 Gradle 目录？

目前上游 JetBrains 的 Kotlin/Native 与 Compose Multiplatform 还没有原生支持 HarmonyOS（`ohosArm64` / `ohosX64`），编译鸿蒙产物需要依赖 CPF-KMP-CMP 提供的定制工具链与依赖仓库（`maven.eazytec-cloud.com`）。

与此同时，Zhihu++ 还需要持续维护 Android、Desktop、macOS 与 iOS 几个平台。如果直接把仓库根目录的 Kotlin 与 Compose 插件替换成第三方分支，其余所有平台都会跟着绑定到这套工具链上，不仅更新节奏受限，也会增加日常维护和排障的风险。

为了兼顾鸿蒙适配与主线稳定，我们把鸿蒙构建拆成了仓库内的独立 Gradle 工程（不加入仓库根目录的 `settings.gradle.kts`）：

- **其余平台不受影响**：Android、Desktop、macOS、iOS 仍完全使用上游 JetBrains、Google Maven 与 Maven Central 工具链，构建和发布流程保持原样。
- **共享代码只有一份**：本目录通过相对路径直接挂载主仓库的 `shared` 与 `shared-local-db` 源码及 Compose 资源，不需要复制维护两套业务代码。

参与协作时，请将 CPF 仓库地址、插件配置和鸿蒙专用依赖都保留在 `harmony/` 目录内，避免引入到仓库根目录的 Gradle 配置中。

## 双轨沉浸玻璃与原生能力设计

为了在不重写整套客户端的前提下尽量还原鸿蒙原生观感与系统能力，这里采用**双轨并行**设计：

- **轨道 1（鸿蒙原生 HDS / ArkUI 材质 + 系统 Kit）**：
  - `harmonyApp/` 在 API 23+ 上默认启用原生 `ZhihuHdsBottomBar`（以空 `HdsTabs` 承载 `systemMaterialEffect` 沉浸玻璃画布）叠放于全屏 Compose 之上，点击页签和双击回顶经 NAPI 同步到主仓 `ZhihuMain`；同时注册了 CPF 前景互操作视图 `hds_material_canvas`（`InteropContainer.FORE`），便于真机实测原生玻璃画布叠在 Skia 画布上的采样效果。
  - 在 API 26+ 上为原生弹层顶栏按钮启用 `uiMaterial.ImmersiveMaterial`，API 23–25 自动退回 `BlurStyle.COMPONENT_ULTRA_THIN`。
  - 通过线程安全 NAPI 事件桥（`napi_threadsafe_function`）接通智感握姿（`@kit.MultimodalAwarenessKit`）、系统朗读（`@kit.SpeechKit` `TextReader`）、扫码（`@kit.ScanKit`）、相册与文件选择器（`@kit.MediaLibraryKit` / `@kit.CoreFileKit`）、系统分享（`@kit.ShareKit`）、触感反馈（`@kit.SensorServiceKit`）、原生 `ArkWeb` 与 `AVPlayer` 视频播放以及 Deep Link。
- **轨道 2（Skia SkSL 液态玻璃材质）**：
  - `shared-ohos` 基于 `miuix-blur` 与自定义 SkSL 边缘折射着色器（`OhosUiBackdrop.kt`）实现了跨版本的实时模糊、边缘光学折射与高光描边，并按四挡材质等级（自适应 / 精美 / 轻柔 / 流畅）动态调节效果。
  - 在任意 API 版本、模拟器或用户切回纯 Compose 底栏时均可稳定渲染，同时负责全部应用内浮层、顶栏、工具条与控件的玻璃质感。

## 目录与模块说明

- `shared-local-db-ohos`：挂载 `../../shared-local-db`，结合 CPF `room3-runtime`、`sqlite-bundled` 与上游 `room3-compiler` 生成鸿蒙端 Room 3 数据库实现。
- `deps/*`：8 个上游尚未发布 OHOS 构件的纯 Kotlin/KMP 依赖，通过 `deps/extract-sources.gradle.kts` 在构建期从 Maven Central 拉取 `-sources.jar` 编译为 OHOS KLIB，仓库不拷贝第三方源码。
- `shared-ohos`：挂载 `../../shared` 源码与 Compose 资源，补齐鸿蒙 `expect/actual`、SkSL 液态玻璃、纯 Kotlin 二维码生成与 `@CName` NAPI 导出。其中仅在挂载时排除依赖旧版 Material3 内部 API 的 `MyModalBottomSheet.kt` 及 4 个 `nativeMain` 占位文件，由本模块内的鸿蒙实现替代，主仓代码保持零侵入。
- `harmonyApp/`：基于 `@cpf-kmp-cmp/compose` `1.12.0-0.1.0` 的 DevEco Studio ArkTS 壳工程，包含 C++ NAPI 桥接、双轨沉浸玻璃组件与全套系统 Kit 适配。

## 构建与真机调试流程

1. **在 Linux 或 macOS 上编译并发布双架构 `libkn.so` 与 `libkn_api.h`**（首次运行会自动下载 CPF LLVM 与 OHOS sysroot，建议预留 ≥ 15 GiB 磁盘空间）：

   ```bash
   cd harmony

   # 一次性编译 arm64-v8a 与 x86_64 并复制到 harmonyApp/entry
   ./gradlew :shared-ohos:publishDebugBinariesToHarmonyApp
   ```

   如果只需单独构建某一架构：

   ```bash
   ./gradlew :shared-ohos:linkDebugSharedOhosArm64
   ./gradlew :shared-ohos:linkDebugSharedOhosX64
   ```

2. **用 DevEco Studio 打开 `harmony/harmonyApp/`**：
   - 复制 `build-profile.json5.example` 为 `build-profile.json5` 并填入签名配置（或在 DevEco Studio 中一键自动签名）。
   - 执行 `ohpm install` 拉取 `@cpf-kmp-cmp/compose` `1.12.0-0.1.0`，即可编译 HAP 并在 HarmonyOS API 23/26 真机或模拟器上运行验证。
   - 如需对比两种底栏轨迹，可在 `EntryAbility.ets` 或通过 `nativeApi.setNativeHdsBottomBar(false)` / `nativeApi.setArkUIGlassProbe(true)` 切换验证原生 HDS 玻璃与纯 SkSL 液态玻璃在真机上的实际表现。
