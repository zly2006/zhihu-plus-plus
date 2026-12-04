# iOS 宿主

SwiftUI 嵌入一个 `ComposeUIViewController`，启动页、主题、页面、账号、主栈和分栏均来自共享模块。工程支持 arm64 iOS 与模拟器；Kotlin/Native 2.5.0 的设备和模拟器构建都需要 Apple Silicon Mac，不再使用 Intel 编译宿主。最低系统、平台能力及未验收范围见[平台能力与边界](../docs/platform-capabilities.md#ios)。

## 构建

使用 Apple Silicon macOS、Xcode 27、正式 Temurin JDK 25 和项目要求的 Android SDK；Kotlin 2.5.0 的官方测试基线及仓库较新工具版本的验证边界见[构建环境](../docs/development.md#构建环境)。按[上游补丁维护](../docs/development.md#上游补丁维护)准备工具链，并确保 Xcode Run Script 可访问。直接打开 `ZhihuPlusPlus.xcodeproj`，无需生成工程或安装 CocoaPods。

工程默认 Full；Lite 使用独立应用标识 `com.github.zly2006.zhihu.ios.lite`，不含 NLP。两种包型共用导航、布局和 `miuixThemeMain`，均可切换 Material 3 Expressive / Miuix，默认 Material 3 Expressive。

| 包型 | Scheme | Debug / Release 配置 |
| --- | --- | --- |
| Full | `ZhihuPlusPlus` | `Debug` / `Release` |
| Lite | `ZhihuPlusPlusLite` | `DebugLite` / `ReleaseLite` |

在仓库根目录构建模拟器包（部署目标 iOS 16；无需证书或设备）：

```sh
xcodebuild -project iosApp/ZhihuPlusPlus.xcodeproj -scheme ZhihuPlusPlus \
  -configuration Debug -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO build

xcodebuild -project iosApp/ZhihuPlusPlus.xcodeproj -scheme ZhihuPlusPlusLite \
  -configuration DebugLite -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO build
```

Xcode 配置通过 `ZHIHU_IOS_VARIANT` 向 Gradle 传递 `-PzhihuIosVariant=full|lite`；直接运行 iOS Gradle 任务时可显式指定，缺省为 `full`。Full/Lite 分开构建，不混用框架、资源或应用目录。

检查设备链接时将 destination 换为 `generic/platform=iOS`。Xcode 在编译 Swift 前通过[官方直接集成](https://kotlinlang.org/docs/multiplatform/multiplatform-direct-integration.html)调用 `:shared:embedAndSignAppleFrameworkForXcode`，按 SDK/配置选择 `Shared.framework` 并同步 Compose 资源；该任务依赖 Xcode 环境，不能在 Windows 独立调用。

`ReleaseLite` 用 Kotlin/Native 的 `smallBinary` 编译静态 `Shared.framework`，用 `-Osize` 编译 Swift 宿主。Xcode 在最终链接时移除未引用代码，普通 `build` 与归档都使用应用默认的符号剥离方式。符号化所需的调试信息存于 `ZhihuPlusPlusLite.app.dSYM`。体积优化可能影响运行速度，性能对比应使用同一设备和阅读场景。[Kotlin/Native 二进制选项](https://kotlinlang.org/docs/native-binary-options.html) · [Apple 调试符号说明](https://developer.apple.com/documentation/xcode/building-your-app-to-include-debugging-information)

### 资源与许可

`.app` 应包含 `compose-resources/`（含离线 KaTeX 字体和富文本编辑器）、`misc/emoji_mapping.json`、`misc/emojis/`、分享导出所用的 `export/`、`LICENSE`、`aboutlibraries.json` 和对应的 `licenses/`。许可清单按包型和 SDK 生成：设备使用 `:shared:prepareIosArm64LicenseManifest`，模拟器使用 `:shared:prepareIosSimulatorArm64LicenseManifest`。Full 携带 ONNX Runtime 原始许可及第三方声明；Lite 不混入 Full 清单或运行库。核验实际归档及应用内许可展示。应用使用[仓库 AGPL-3.0-only 许可证](../LICENSE)。

## 手动构建与 CI 验收

[Build Check](../.github/workflows/other-branches-test.yml) 只构建、检查归档并上传 Actions 制品，不启动模拟器、不回归或公开发布：

- `target=ios` / `ios-device`：Full/Lite 的设备 Release unsigned IPA，两个包型串行构建。
- `ios-device-full` / `ios-device-lite`：单一设备包型。

[verify-ios-acceptance.py](../.github/scripts/verify-ios-acceptance.py) 的纯打包入口为 `--stage release`，配合 `--variant full|lite`（默认 `full`）、`--root` 和 `--output`。该脚本限显式选择的 GitHub-hosted Mac runner，输出放 `RUNNER_TEMP` 下独立新目录；本地使用上文 Xcode 命令。它检查应用身份、资源、许可与 ORT 隔离，不执行 XCTest。设备包诊断制品的 `app-size.json` 分别记录可执行文件与 IPA 的字节数，可在相同工具链和配置下对比。Lite 另保存校验过 arm64 UUID 和调试行表的 `ZhihuPlusPlusLite.app.dSYM.zip`，用于对应构建的崩溃符号化。

设备 Release 统一通过 [ios-device-build.yml](../.github/workflows/ios-device-build.yml) 验收，供 Build Check 与发布流程复用：在 Apple Silicon `xcode-27` 链接优化的 `Release` / `ReleaseLite` / `iosArm64`，检查应用身份、arm64、资源及调试协议隔离，生成并校验 unsigned IPA 的结构、CRC 和内容，不在 PR 中重复执行。

设备 Full / Lite 的实际 Gradle 堆分别为 5 / 4 GiB，metaspace 上限 1 GiB；脚本仍严格要求宿主物理内存不小于“堆 + 2 GiB”，即 Full 至少 7 GiB、Lite 至少 6 GiB。每次仅一个 worker，Kotlin JVM 编译限定 `in-process`（含字体自举子构建），CI 的 Xcode Run Script 使用 `--no-daemon`，同步完成 Gradle 后再编译 Swift 与最终链接；本地默认不变。保留单阶段 9000 秒及设备 job 180 分钟超时、GC 日志、profile、timings 和 `host-budget.json`。预算通过不代表编译一定够用，尤其 Full 优化链接和字体自举的额外进程仍可能 OOM；`heapMeasured=false` 表示未实测，需以完整 Apple 构建验证，不降优化级别、跳校验或混用 Full/Lite 产物。

`Pull Request Check` 默认不运行 iOS。`checks=ios` 单独验收 Full 模拟器；`checks=all` 配合 `apple_release` 额外验收 macOS Release 和 iOS Simulator，聚合门禁要求所有已选阶段成功。Apple Silicon `xcode-27` 的构建 job 在临时工程副本生成 XCTest target，执行 Debug `build-for-testing`，按唯一 `.xctestrun` 归档应用、测试宿主和依赖。测试 job 不安装 Gradle/Haxe，以 `test-without-building` 在本任务创建的 Simulator 检查 Full 游客登录说明展开/收起、进入外观及返回；不用真实账号或生产调试协议，结束后删除该 Simulator。CI 不单独打包 Lite 模拟器，Lite 设备交付校验不代表其模拟器行为已通过。

脚本阶段参数为 `--stage release|simulator-build|simulator-test`，模拟器阶段另需 `--handoff`。Simulator 证据位于 Actions 制品 `iOS Acceptance-simulator-build-<attempt>`、`iOS Acceptance-simulator-test-<attempt>`；设备包由调用流程按包型上传 IPA、`SHA256SUMS` 及诊断制品。Simulator 以实际 XCTest 结果为准，失败阶段也可能上传诊断制品。

模拟器交接包 `ios-simulator-products-<run_id>-<attempt>` 仅由成功构建上传；测试按 producer 的不可变 artifact ID 下载，核对 SHA-256、commit、仓库、workflow、run ID、Xcode/SDK 及 arm64。归档保留相对目录、可执行位和内部链接，拒绝越界路径、编译期 framework 外链及依赖构建机临时目录的运行路径。只接受同次 workflow run，失败重跑可复用早先成功的 producer attempt；制品保留 7 天，过期或 Xcode/SDK 变更须重新构建。

**unsigned IPA 不能直接安装**，需合适的证书、描述文件及签名。构建检查和 Full 游客 XCTest 的覆盖边界统一见[验收与发布边界](../docs/platform-capabilities.md#验收与发布边界)。

## 输入与运行边界

SwiftUI `.ignoresSafeArea(.all)` 将窗口交给 Compose；`OnFocusBehavior.DoNothing` 禁止控制器抬升整个窗口。共享页面消费 `WindowInsets` 的安全区及 IME，宿主不另加键盘高度、`imePadding()` 或固定底距。

- 模拟器关闭「I/O → Keyboard → Connect Hardware Keyboard」，用设置搜索检查中文拼音选词、退格、插入点及结果；重连后分别检查硬件键盘输入和方向键。离屏回调、粘贴及截图不代替真实输入。
- 登录、编辑和评论输入须能滚到键盘及候选栏上方。键盘收放、横竖屏切换保留安全区、末行、选区、草稿和阅读位置，不抬升顶栏、裁切正文或重复预留底距。
- 创作和评论使用隔离合成数据，停在提交前；登录页仅输入测试数字，不发验证码或登录。缺少输入环境或合成数据时报告未验证。
- 本地内容及过滤规则使用 Room、`BundledSQLiteDriver` 和共享迁移，存于 Documents 下 `local-content.db`、`content-filter.db`；目录不可用时失败，不回退临时库或空库。
- 朗读、播放与 AAC 录音由音频会话协调占用和中断；WebDAV 使用用户配置服务，AIGC 标记默认关闭，启用前确认独立服务可用。其他功能入口与系统限制见[平台能力](../docs/platform-capabilities.md#ios)。
