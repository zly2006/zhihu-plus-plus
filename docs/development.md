# 开发与维护

## 构建环境

- 使用正式版 Eclipse Temurin JDK 25，`JAVA_HOME` 与 IDE 的 Gradle JDK 指向同一完整安装。
  [Daemon 配置](../gradle/gradle-daemon-jvm.properties)固定主版本 25，不自动下载；Java/Kotlin 工具链及 JVM 字节码目标由[版本目录](../gradle/libs.versions.toml)的 `jvm` 统一为 25。
- Android 仍由 D8/R8 转为 DEX，JDK 升级不改变 `minSdk`，也不表示 Android 提供全部 Java 25 API。
  JVM 桌面运行、JNI 编译和 Compose 打包使用 daemon 所在 JDK；JVM 包携带裁剪后的 Java 25 运行时，用户无需另装 Java。macOS 正式发布使用 Native 应用包。
- 打包另需 Python 3.11+、Git 和可用的上游输入。Android 需项目指定 SDK，Full 另需 NDK 与 Rust；Web 使用 Node.js 24（含 npm），Apple 目标需 macOS 与兼容的 Xcode。
- Kotlin 固定正式版 2.5.0；主工程、`build-logic`、`buildSrc`、Compose 编译插件及 serialization 编译插件共用版本目录，提椠源码构建由准备程序对齐同版编译器。
  当前使用 Compose Multiplatform 1.13.0、KSP 2.3.15、kotlinx.serialization 1.13.0；[Compose 兼容规则](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html#kotlin-compatibility)要求编译插件与 Kotlin 同版，不要求运行库跟随编号。
  KSP 2 使用独立分析实现，不能按编号推断兼容；升级仍须实际编译 Room 生成代码及各端 serialization 消费者。
- [Kotlin 2.5.0 官方兼容表](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html#version-compatibility)列 Gradle 8.14–9.8.1、AGP 8.8.2–9.4.1、Xcode 27.0。
  仓库保持 Gradle 9.9.3、AGP 9.5.3，runner 当前 Xcode 27.1 高于表中测试版本，需实际构建验证，不视为官方已保证，也不隐式降级。
- Maven 与 npm 依赖版本只固定在版本目录，构建脚本引用别名，不写版本字面量；最终解析用目标变体的 `dependencyInsight` 核对，不互换 JetBrains 与 AndroidX 版本号。
  应用版本、独立脚本和平台目标不是依赖，版本留在各自所有者；settings 的工具链解析插件在目录装载前解析，版本写在 `settings.gradle.kts`。
  具体工具版本和 CI 参数以[构建工作流](../.github/workflows/other-branches-test.yml)为准。

## 本地入口

在仓库根目录执行；Windows 将 `./gradlew` 换为 `gradlew.bat`，桌面包在对应操作系统上构建。

| 目标 | 入口 |
| --- | --- |
| Android Lite / Full | 分别执行 `./gradlew :app:assembleLiteDebug`、`./gradlew :app:assembleFullDebug`，不得合成一次调用 |
| JVM 桌面应用目录 | `./gradlew :desktopApp:createDistributable`；Windows MSI 输入用 `:desktopApp:createReleaseDistributable -PzhihuUpstreamPatches=true` |
| macOS 原生 Debug 应用 | `./gradlew :macosApp:packageDebugMacosApp` |
| Web / iOS | [Web 启动与分发](../webApp/README.md#启动)、[iOS Xcode 工程与构建](../iosApp/README.md#构建) |

Windows MSI 使用[仓库脚本](../.github/scripts/package-windows-msi.ps1)与 WiX 3，需同版、同系统与架构的官方 JMOD；CI 使用 `jdk+jmods`，普通 `packageMsi` 不代替 per-user 通知注册。
MSIX 的 JNI 工具与签名条件见 [Windows 说明](../desktopApp/windows/README.md)。Linux 用 [AppImage 脚本](../.github/scripts/package-linux-appimage.py)打包 JRE、朗读客户端依赖和许可证，不安装或启动宿主语音服务。
Android 静态协议取证可用 [H.d 字符串解码器](../tools/decode_zhihu_strings.py)：`python -I tools/decode_zhihu_strings.py <完整字面量>`，`--self-test` 运行离线自检；不执行 APK、不读取登录数据，适用版本见脚本。

## 依赖与所有权

- 宿主或页面入口装配依赖，业务对象接收实际使用的能力；不在业务深处重新取得默认账号或存储。现有手动注入足以表达的依赖不再套容器或转发层。
- 实现包体现模块所有权：`shared-runtime` 使用 `com.github.zly2006.zhihu.runtime` 下的 `account`、`data`、`environment`、`platform`、`storage.filter`、`storage.local`；`shared-export` 的实现统一在 `com.github.zly2006.zhihu.export`。领域契约、持久化模型及共享协议不跟随实现迁包，跨模块使用显式 import，不借同包省略依赖或保留旧包转发。序列化路由、Room 生成类型、JNI/反射绑定与资源路径保持稳定。
- `shared-domain/platform` 保留平台事实、业务能力契约及设置存储实现；`UserMessageSink`、URL/剪贴板接口不依赖窗口装配。URL 打开和剪贴板的 Compose 工厂归 `shared-ui-components/ui/platform`，内嵌网页导航与系统浏览器仍走各自原入口。窗口消息、保留型消息绑定、底层剪贴板操作和 `rememberSettingsStore` 归 `shared-runtime`，页面环境和 UI 共用，不能让 runtime 反向依赖 UI。非 Android 的两组消息 Compose actual 由 `nonAndroidMain` 共用；Android 的 Context、主线程 Toast 回退和关闭语义独立保留，各端设置与剪贴板的真实差异不强行合并。
- 文件导入与各端选择器由 `shared-runtime` 整体持有，编辑器复用同一入口；数据源仍延迟打开，大小限制、后台读取/关闭与取消反馈保持一致。设置 Compose 入口调用原平台存储工厂，保留 Context、`remember` 键和实例寿命，不复制存储或迁移文件格式。
- `shared-storage-api` 定义存储模型与 DAO，`shared-local-db` 实现 Room / IndexedDB 并提供显式打开工厂；`shared-runtime` 持有默认路径、实例与页面环境装配。`shared-domain` 只依赖存储契约，业务和宿主不直接取得后端实现。
- `shared-design-system` 不接入账号、数据库或设置存储；`shared-ui-components` 绑定账号展示投影、主题、访问导航和平台 UI，`shared-ui-base` 提供正文渲染及共享页面组件。页面与通知环境的跨端工厂均由 `shared-runtime` 装配，基础 UI 不实例化平台业务环境。评论界面、编辑和线程草稿由 `shared-feature-comments` 持有，编辑器专用查询不向其它功能暴露，`shared` 提供原位组合实现。通知和朗读复用评论协议，不依赖评论 UI 或其 ViewModel。domain 只导出业务转换所需的 Markdown parser/AST，渲染库由 UI 消费者直接声明；HTML 转换上下文按文档独立持有。
- 首页状态所有者接收同一份 `SettingsStore` 与 `ContentFilterDatabase`，过滤读取、规则变化及远端历史同步复用它们。规则读取和观察的表范围由 `ContentFilterExtensions` 维护；页面仅按可见性与 `RESUMED` 生命周期订阅冷流，构造 ViewModel 不启动订阅。
- 主 tab、启动目的地和导航偏好的读取由 `shared` 的 `ZhihuMainPreferences` 持有，设置退出时原地重读，分栏偏好即时更新，不重建已加载导航状态。屏蔽规则导入／导出的 common 与平台 UI 接线属于 `shared-feature-settings` 内部能力；备份编解码和通用文件交付仍由底层共享，不把具体设置功能放进基础 UI。
- 分页模型独占可写列表，消费者取得只读快照。`PaginationViewModel` 管任务和提交边界，不要求初始 URL；`JsonPaginationViewModel` 和 `RemoteFeedViewModel` 接入单来源网络协议。本地历史、本地推荐与混合首页只复用实际需要的列表状态；在线历史直接投影自身卡片结构，不先尝试 Feed 解码。通用任务以发起时的账号客户端和分页代次校验失效，不强取默认 Web 传输。标准 JSON 解码接收已确定的序列化器，坏条目不丢掉同页其他条目，取消保持传播。自动解码日志只写数据形状和异常类型；启用首页诊断的入口从当前 ViewModel 复制最多 100 条、总计不超过 1 MiB 的已脱敏 JSON，不持久化原始响应。
- 作者屏蔽写入通过 `ContentBlocklistEnvironment`；存储能力必须显式实现，持久化成功后才通知规则失效，不以默认空集合或空写入掩盖漏接依赖。分页展示设置来自 `FeedDisplayEnvironment`，本地推荐 DAO 和阅读队列已读查询从入口注入；取消继续传播。
- 详情内存缓存归请求客户端持有，关闭客户端时失效并释放；不会通过全局 Map 保留旧客户端或账号关系。只读缓存查询不伪装成返回空值的加载请求，过期按单调时钟计算。
- 自己创建子 ViewModel 的业务所有者使用独立 `ViewModelStore` 完整清理；只取消 `viewModelScope` 不能替代 `onCleared` 和 closeable 释放。借入的访问状态不归账号子 store 销毁。
- 内容详情通过 `ContentOpenEnvironment` 记录可回访历史及开阅事件。`LocalHistoryStorage` 显式接收文件与设置，runtime 装配默认实例，详情和历史页面复用同一来源；`LocalHistoryStorage.recordVisit` 在同一容错范围内取得存储并写入；初始化或保存失败不替换已加载正文，取消不吞掉。白名单、禁用记录与懒清理仍由历史存储负责，导航入口不代替详情成功时机。
- 页面与导出环境绑定创建时的非空 client，游客也使用明确的 client，不用可空账号加裸 HTTP 后备路径。普通请求走账号请求入口，长流在所属 client 的操作范围内消费；切号取消旧任务，写请求不重放。文章导出由 `shared-export` 的 `rememberArticleExportEnvironment` 装配独立能力，收藏夹导出工厂和模板资源同属该模块；平台只借用 client，不复制账号或关闭借用客户端。可选 PDF/NLP 后端按现有平台源集隔离，独立替换或裁剪有实际消费者时再拆制品，不把依赖改为 `compileOnly` 转嫁缺失。
- `AppLog` 统一承担诊断输出的异常边界，平台只实现日志出口；普通输出失败不改变业务结果，致命错误不吞掉，也不递归记录日志自身的失败。业务调用方不再嵌套防御日志异常。
- 回答切换状态与 AIGC 传输由 `shared-runtime` 按客户端共享，随旧客户端释放；账号子 store 在 UI 主线程清理，不再为失效客户端装配业务模型。回答切换提交前核对当前客户端、来源和访问条目。
- Android、JVM 与 Apple 使用 Room 3 和 SQLite 2.7 的异步连接及迁移 API，保留原数据库路径，通过版本迁移保留 Room 2 数据；Android 使用系统 `AndroidSQLiteDriver`，JVM / Apple 使用 `BundledSQLiteDriver`。Web 继续使用 IndexedDB：当前官方 SQLite Web 驱动的 Long 精度及 OPFS 部署要求尚不满足现有 ID 与 Pages 环境，不引入私有补丁，也不为未上线 Web 保留历史兼容层。本地内容数据库通过 `LocalDatabaseInitializationException` 区分初始化和业务读取失败，不匹配 Room 的错误文案。
- 长连接响应在 Ktor `prepare…().execute {}` 范围内消费，不用普通请求先缓存全文再伪流式读取。显式 `Accept` 通过 `ContentTypeMergeStrategy.SkipIfPresent` 保留；摘要的内容与失败反馈均核对任务及账号归属，取消释放响应。
- 收藏夹导出独立读取完整列表，自持游标、标题快照与条目，不驱动 UI 分页或修改刷新、随机浏览状态；循环游标或非终页缺失 next 时停止，不交付半份列表。同一页面只运行一个导出任务，取消后不接收旧进度，并复位自己的未完成状态。它不保证服务器并发增删下的强一致快照。
- 图片保存／分享的接口、`expect/actual` 和 Compose 装配位于 `shared-ui-components/ui/platform`；入口显式传入 Client，独立图片窗口继续传递同一 Client，异步流程不重新读取 Store。Android WebView 图片菜单复用组合绑定的回调，不启动全局图片任务。文件获取、权限和交付属于原 Client 的操作范围；取消不显示成普通失败，系统交付前核对归属，Web 在面板最终点击时再次核对。
- Android MediaStore/缓存交付、Apple 文件宿主与临时目录、Web 文件运行时由 `shared-runtime` 提供，普通图片与文章导出复用；`shared-export` 持有文章渲染与导出编排，不反向依赖 UI 组件。Android 的 WebView 准备、位图捕获、保存与清理由 `shared-export/androidMain` 内部实现，使用具体 `Bitmap` 和准备对象；domain 只暴露高层 `exportImage`，不传递 `Any` 位图或 Android 渲染器。桌面图片交付及文本分享/配色 JNI 桥归 UI 组件，原生类名和符号保持稳定。图片站点的无凭据下载、文件类型/预算校验及各平台文件保留策略不因模块迁移改变；账号操作只借用传输与共享引擎。
- 图片与语音上传直接共用 `shared-editor/commonMain` 协议实现，整条申请、OSS 上传与轮询属于发起时的账号操作范围；平台差异只留在选图、录音和传输层。想法的话题推荐、远端草稿保存与发布由绑定原 Client 的 `ZhihuPinApi` 持有，wire DTO 与解析不向页面公开；页面只负责编辑快照、本地草稿、查询节流、反馈及导航，不增加写请求重试。
- 剪贴板导出等待平台确认写入，再反馈成功与关闭弹层；失败保留原界面，取消不作为导出失败。朗读宿主只装配控制器，首次播放才初始化引擎；Apple 语音查询不占用主线程，播放器控制与回调仍串行执行。
- macOS 正式及离屏宿主各自导出依赖清单，`buildSrc` 的 `registerMacosLicenseManifest` 统一合并、完整目录输出及 ORT/HanLP 原许可要求；打包使用携带生产任务依赖的目录，不跨宿主借用清单。

### 账号域职责

账号业务在 `shared-domain/account` 内按状态不变量和生命周期分工；账号 Compose 注入归 `shared-runtime`，业务对象不读取组合树。不为文件拆分新增 Gradle 模块或通用服务层。

| 所有者 / 边界 | 职责 |
| --- | --- |
| `ZhihuAccountStore` | 应用级账号选择、客户端替换、登录结果提交、存储观察和共享引擎寿命；Cookie 与移动端登录共用提交路径 |
| `ZhihuAccountState` | 内部唯一持久状态；接收新会话时建立自有快照，使用同一账号事务，先写存储再发布只读 `StateFlow`，冲突交回 Store 重载 |
| `ZhihuAccountClient` | 当前客户端的有效性、请求和长操作范围、关闭订阅、会话刷新与登录/过期提示 |
| `ZhihuAccountTransports` | 内部 Web/Mobile/无登录凭据传输、签名插件、Cookie 工作集和匿名初始化；不暴露可写 Cookie Map，不关闭借用引擎 |
| `ZhihuRequestIdentity` / `ZhihuRequestProtocol` | 在途凭据归属与发送边界；凭据不进入身份对象的 `toString`，不可信目标、图片 API 和无授权路径不能取得当前 Bearer |
| `ZhihuIdentityProtocol` | 候选登录资料读取、身份令牌解析和资料匹配，返回候选结果而不选择或持久化账号 |
| `ZhihuCredentialRefresher` / `ZhihuMobileSessionProtocol` | 账号槽位的续期互斥与节流、移动端续期协议；新凭据经 Store 核对原槽位和刷新令牌后提交 |
| `HumanVerification` | 单个客户端的人机验证阶段、候选凭据和确认流程；UI 直接使用此对象，不经 Client 旧方法转发 |
| `shared-runtime` 的 `AccountStoreComposition` | 宿主提供 Store，页面环境与 UI 入口从组合树读取；不创建账号状态或第二套默认实例 |

`ZhihuAccountSession.cookies` 对外为只读 `Map`，传输和候选登录各自持有可写 Cookie 工作集。`ZhihuAccountState` 在提交前复制新接收的 Cookie、原始资料 JSON 容器和待恢复评论身份，持久化与发布使用同一份快照；未变化的账号和会话保留引用，不能让无关更新触发评论身份恢复的来源变更判断。存储加载直接解码出自有数据，读取会话不反复复制。

会话、账号集合和登录凭据 DTO 的 `toString()` 只输出固定脱敏标识或非敏感结构信息，不展开 Cookie、Token、扫码链接、设备标识及原始 JSON。嵌套结果沿用子对象的安全输出；序列化、`copy`、相等性及协议字段保持不变，不用诊断输出替代持久化或协议编码。

`HumanVerificationState` 只暴露阶段和验证地址。候选 Cookie 私有保存，验证页通过 `cookiesForPage()` 获取副本；完成时核对发起客户端及同一次验证，合并本次改变的 Cookie。候选验证不替换活动登录凭据，成功后仅将非登录验证 Cookie 提交到游客状态。请求失败归属仍由发送时捕获的身份决定，不借用迟到回调发生时的新会话。

登录和身份切换先在锁外读取并校验候选资料，提交时在账号事务内再次检查原客户端、取消状态和人机验证阶段。迟到登录返回 `false`，成功反馈由实际登录入口显式发布；身份切换继续替换原账号槽位。候选传输在操作结束时关闭，不能借用活动客户端的 Cookie 工作集。

Cookie 持久化和账号状态共用 `shared-core` 的 `AccountSessionLock`。旧 client 与详情缓存先在锁内失效，回调、任务取消和传输释放在最外层事务解锁后按登记顺序执行；Cookie 保存冲突、AIGC 和子 ViewModel 的释放同样经过此边界，不在内层解锁后假定已经退出事务。普通回调失败汇总固定诊断，Store 自有资源的关闭失败继续传播；已有业务异常不被释放异常覆盖。锁、嵌套深度和待释放队列共同维护一个不变量，不拆成独立协调器。

首次关闭者完成本批释放后返回，并发重复关闭只确认已失效，不等待别的线程回调；共享 HTTP 引擎在客户端和 Store 观察者的释放批次全部结束后关闭，重入不能提前关闭引擎。登录、WebDAV 和更新模块可以借用 Store 引擎，不取得关闭权。匿名初始化在同一事务内登记初始化任务并创建对应传输，网络操作在锁外执行，避免关闭漏掉迟建资源。

## Android 变体

`app` 保留 `full` / `lite` flavor，最低 API 27，以 [app 构建脚本](../app/build.gradle.kts)及共享约定为准。编译 SDK 从共享约定继承，当前需 `platforms;android-37.2`；它不改变 targetSdk 或最低系统版本。
Android KMP 每次只编译一套版本专属 actual，从 APK、bundle、install、compile 或单元测试任务名推断版本；Full/Lite 必须分两次 Gradle 调用。
独立 KMP 任务可用 `-PzhihuAndroidVariant=lite` 或 `full`；未指定且任务名不含 flavor 时默认 Lite。非法值、混合任务及属性冲突均报错。
共享 Android 代码放 `androidMain`，专属实现放 `androidFull` / `androidLite`。两种包型均从 `miuixThemeMain` 接入换肤实现。Debug APK 在 `app/build/outputs/apk/<flavor>/debug/`，Release 用相应 `assemble*Release`。

需要更小的分发包时，用 Android SDK Build Tools 的 `zipalign -z -P 16 4 <未签名.apk> <压缩.apk>` 生成副本。用 `zipalign -c -P 16 4 <压缩.apk>` 检查对齐，正式签名放在压缩之后。

## 比较发布包体积

- Android 用相同包型、ABI、签名状态和压缩方式的 Release APK 做对照。APK Analyzer 可定位 `classes*.dex`、`assets/`、`res/` 和 `lib/` 的变化。统计下载大小时取 ZIP 条目的压缩字节数，整包还包含目录、签名和对齐开销。
- 分析 DEX 时，为每个 APK 配对同次 R8 构建的 `mapping.txt`。内联和类合并会改变字节的源码归属。估算某个功能的成本时只改变该功能，再比较两个完整 APK 的字节数。
- iOS 用相同设备架构、包型和签名状态的 Release IPA 对照，分别量宿主可执行文件、随包资源和 IPA 下载大小。符号化使用同次归档的 dSYM。构建入口见 [iOS 构建说明](../iosApp/README.md#构建)。

## 上游补丁维护

优先官方 Maven 和公开 API；只有已确认的必要缺口才从所选官方源码重放最小补丁，HRM 始终使用官方发布构件，不依赖私有 Maven。
提椠来源、固定提交、补丁校验和、原始 PR 与退出条件集中在 [lock](../gradle/upstream-sources.lock.json)，补丁文件位于 `gradle/upstream-patches/`。

### 构建入口

- `assemble…`、`bundle…`、`package…` 等打包入口自动启用补丁。单独运行 `:desktopApp:createReleaseDistributable`，或编译、测试依赖未发布接口的代码时，显式传 `-PzhihuUpstreamPatches=true`。
- 仅在不依赖补丁的普通编译、测试或依赖检查中使用 `-PzhihuUpstreamPatches=false`；Web 不使用提椠，按 [Web 说明](../webApp/README.md#启动)关闭补丁准备。
- 补丁模式通过 `includeBuild` / `dependencySubstitution` 替换 lock 登记的提椠模块。MIUIX 图标的二进制及元数据校验见 [verification-metadata.xml](../gradle/verification-metadata.xml)，依赖报告不代替制品校验。
- [准备程序](../gradle/prepare-upstream-sources.py)从宿主版本目录读取 AGP、Kotlin/Compose 编译器、Compose 插件与库、Material3、backhandler 和 Skiko，适配根插件及宿主消费模块的直接声明，计入输入指纹与来源记录。
  Skiko 必须与所选 Compose 官方制品匹配，不单独强制版本或关闭兼容检查；宿主编译/运行图和 included-build 编译图分别核对。
- 新输入需官方 Haxe 工具链。`ZHIHU_TIQIAN_TOOLCHAIN` 指向本地 JSON，`haxe`、`node` 为可执行文件，Windows 便携版可另传 `neko`。
  `boring`、`reflaxe`、`format`、`formatter` 指向 lock 的 `sources.tiqian-core.generation.tools` 对应干净源码目录（不含 `.git`）。
  程序校验 Haxe 版本、工具摘要与上游 pin，执行官方 `gen kotlin-f32`，保留生产源码、原测试和发布工程。

直接调用可用下列命令（Windows 可用 `python`）；Gradle 构建会提供当前 Gradle。`--offline` 只复用匹配的成功输入。

```bash
python3 -I gradle/prepare-upstream-sources.py --package --gradle '<Gradle 可执行文件>' --tiqian-toolchain '<工具链 JSON>'
```

### 输入与校验

- 源码、工具与生成结果只放 `.gradle/upstream-inputs/`；不提交工具位置文件、上游树、本地 Maven 或缓存，不修改上游或用户的 Git 索引。
- 快照使用 lock 的 `snapshotCommit`；未固定版本解析官方标签或分支并记录实际提交。配方、准备程序、版本及解析提交参与输入指纹，不能借旧输入绕过当前校验。
- APK 的 `assets/upstream-patches.json` 与桌面 JAR 的 `upstream-patches.json` 保存提交、补丁状态、源码树及数学资源的相对路径与摘要，不记录机器路径。
- 复用时校验当前来源记录、打包副本、源码树、字体及元数据；冲突、缺失或摘要不符即失败，不回落本地制品或隐式重建字体。准备程序或 lock 变更后，先成功准备新输入再离线使用。
- 准备完成不代表构建消费完成；`includeBuild` 和资源任务仍会使用快照。准备阶段不按修改时间自动删除旧输入。维护清理须确认没有相关构建，按完整输入指纹保护当前目录和共享 Git 镜像；来源记录不符、源码有修改、链接或未知布局一律保留，不能为了保留数量硬删。
- 原上游基线测试不替代对齐后消费者的验证，不修改原测试或 golden；应用 Markdown 的[缓存与布局契约](markdown-library-dependency.md#缓存与布局契约)独立保留。

### 补丁增删

1. 在干净上游基线确认缺陷，提交最小上游修复；将同一补丁的基线、校验和、真实来源及退出条件登记到 lock，用 `git apply --check` 核对。
2. 构建适配与功能补丁分开，上游原测试及来源校验保留；验证分工见[负责范围](#负责范围)。
3. 所选正式版本包含修复时升级并移除补丁，核对标签和原测试；工具、网络或接线阻塞如实报告。

## 测试与 CI 职责

- **长期回归按零基建立，逐项证明必要。** 新增用例先说明它防止的具体损失、经过的真实入口和可观察结果，再决定是否建立；“已有独有断言”“暂时没有替代”或“属于安全领域”都不是保留理由。
  按失败后果、复发可能与维护成本取舍，用例数量由最小独立场景决定，不设覆盖率或数量指标，也不设永久免删类别。
- 普通字段投影、默认值、文案、版本排序、对象构造、页面状态重置和内部调度时序不建立永久测试。新增功能、修复 issue 或允许 mock 不自动产生用例；重构没有新的风险证据时也不自动补测。
- 可删除低收益用例及冗余断言；删除时核对真实调用方与断言，同步清理独占 helper、资源、依赖及 CI 引用，并说明接受的覆盖损失。
- 不因失败删测试、不降低断言阈值，不用合并方法、循环或隐藏套件掩盖职责；运行时校验、权限及业务规则不变。设备与真实账号边界见[协作说明](../CLAUDE.md#构建与验证)。

### 负责范围

| 入口／负责方 | 职责 |
| --- | --- |
| 应用回归 | 防止具体数据与凭据损失的最小用例：账号文件保存、换号后的请求归属、凭据边界、备份恢复与更新交付、Web 桥接和删除隔离；留在实际所有者模块，优先 common/JVM，不默认整套设备回归 |
| PC PR | 编译桌面宿主与资源，复用应用 JVM 回归，不重复发布打包 |
| Web PR | 相关改动构建 Wasm 生产目录，检查桥接及删除应用的停写、清理、重入；PR 不部署，Pages 独立手动发布 |
| macOS PR | 原生专属测试与离屏交互，不重复 common-only 套件，不额外链接无人运行的宿主 |
| Full/Rust/JNI | 相关源码、依赖或构建变更才触发，验证选定跨语言边界 |
| 上游维护者 | 完整库套件、生成器、probe、字体工具及跨平台矩阵；应用 CI 不复制这套维护工作 |
| 本项目补丁作者 | 定向运行相关上游原用例和应用消费者，交付真实结果，不修改 golden 或放宽断言 |
| Nightly／正式发布 | 产物、资源、签名及调试隔离，不重复格式检查或整套应用回归 |

### 执行与门禁

- 触发规则、平台版本及任务以 [PR 工作流](../.github/workflows/pr.yml)为准。聚合门禁保留 `android-instrument-tests` / `Mock Instrumented Tests` 名称以兼容分支保护，汇总所选检查，不运行应用设备测试。
- 仅改工作流列为文档的路径时跳过重检查；可识别的平台专属改动只运行相关检查，其他路径按完整应用检查处理。格式检查与 APK 构建复用任务环境，无测试模块不启动空任务。
- 门禁只接受选定任务成功、未选任务跳过；分类失败、缺报告、零用例或实际失败不能放行。系统故障与产品失败分别报告，不用自动关窗、忽略失败或重试掩盖。
- Build Check 的 macOS 原生及 iOS 入口在编译成功后保存缓存，不与后续签验或归档校验绑定；编译失败或取消不保存当轮缓存。缓存不代表产物通过，后续校验失败仍阻止制品发布。
- 消费者及来源校验不覆盖上游全部模块；普通 PR 不覆盖仅在 Release 打包或优化时出现的问题，未纳入回归的行为需定向验收。
- PR 保留 Web 边界检查和显式选择的 [iOS Simulator 验收](../iosApp/README.md#手动构建与-ci-验收)，不被纯构建替代；iOS 设备 Release 的归档验收统一在打包流程执行。

### Kotlin 格式检查

修改 Kotlin 源码或 Gradle Kotlin DSL 后，在仓库根目录运行与 PR 相同的 `ktlintCheck`。发现格式问题时，只对报告指出的模块运行 `ktlintFormat`，检查差异并复跑 `ktlintCheck` 再推送。格式化未能修正的规则按报告位置手动处理，不关闭规则或跳过检查。

```bash
./gradlew ktlintCheck
./gradlew :shared-ui-base:ktlintFormat  # 示例：只格式化报错的模块
```

Windows 可用 `gradlew.bat`。模块统一应用 `zhihu.formatting`，根任务聚合手写源码和构建脚本；未注册的 Apple、Full/Lite 源码仍受检查，不要求当前宿主能编译这些目标。格式输入不关联 KSP 或 Compose 资源生成任务，也不检查生成文件。格式通过不等于平台编译或行为验收通过。

### 手动构建与打包

Actions → **Build Check** → **Run workflow** 默认构建 Android Lite；仅构建、检查归档并上传 Actions 制品，不执行回归、启动应用或部署服务。需要全平台产物时显式选择 `all`。完整选项、命令及工具参数见[工作流](../.github/workflows/other-branches-test.yml)。

| 目标族 | 选择与区别 |
| --- | --- |
| 全部 | `all` 覆盖下列所有平台、iOS 两种包型及 AIGC 源码检查 |
| Android | `lite` / `full`：对应 Debug APK |
| JVM 桌面 | `linux`：x64 AppImage（`desktop` 为兼容入口）；`windows`：x64 Release 目录、per-user MSI 与 unsigned MSIX |
| Apple 原生 | `macos`：arm64 原生 Debug 归档；`ios` / `ios-device`：设备 Full/Lite arm64 Release unsigned IPA |
| iOS 单包型 | `ios-device-full` / `ios-device-lite`；只检查设备归档，不执行 XCTest |
| Web / 服务 | `web`：完整 Wasm 生产静态目录及资源检查；`aigc-server`：锁定依赖的 `cargo check`，不测试或部署 |

macOS 原生打包（Build Check、PR Release 验收、Nightly 和正式发布）、`macosArm64Test`、离屏冒烟及 iOS 作业统一使用 Apple Silicon `xcode-27`。Kotlin 2.5.0 的[宿主分派实现](https://github.com/JetBrains/kotlin/blob/v2.5.0/native/utils/src/org/jetbrains/kotlin/konan/target/HostManager.kt)和[官方 Native 制品](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-native-prebuilt/2.5.0/)已不提供 macOS Intel 宿主，不能继续用 Intel 交叉编译或只改 Xcode 选择。纯打包任务不启动应用；JVM macOS 仍可本地构建，不另设 CI 打包任务。

标准 `xcode-27` 的[官方规格](https://docs.github.com/en/actions/reference/runners/github-hosted-runners#standard-github-hosted-runners-for-public-repositories)为 7 GB 内存，不使用付费 xlarge。Apple 编译作业只开一个 worker，限定本 job 的 Kotlin JVM 编译为 `in-process`，并以 `--no-daemon` 在阶段结束释放 Gradle；本地默认策略不变。macOS Debug / Release 堆分别为 4 / 5 GiB，metaspace 上限 1 GiB；iOS 的预算与断言见 [iOS 构建说明](../iosApp/README.md#手动构建与-ci-验收)。这些是实际配置上限，不是峰值 RSS 证明：字体自举的父子 JVM、Native 链接及系统仍有额外占用，必须用完整构建和诊断检查 OOM，不能以 runner 分配成功或静态自检替代。

iOS Simulator 的 Full 实际测试由 PR 手动验收执行，构建与测试阶段均使用 `xcode-27`，交接时校验一致的 Xcode 和 SDK。该标签不保证排队容量；Kotlin 2.5.0 / Xcode 27.1 及上述内存预算仍需实际 Apple CI 验证。不另打包 Full/Lite 模拟器归档；Lite 设备交付校验保留，但不覆盖 Lite 模拟器专属问题。

Build Check 的 iOS IPA Full/Lite 串行，PR 的 macOS Debug/Release 也串行；PR 回归与 Build Check 打包职责不同，按需选择，不重复启动全量运行。runner 容量不足时优先重跑受阻任务，不把未运行记为通过。

这些入口不发布 Release、Pages 或后端，也不取消 PR 已选行为检查。用户明确要求不回归时只选纯构建入口，记录“未执行回归”，不修改门禁或将未执行记为通过。
unsigned MSIX / IPA 仍需适当签名才能安装，macOS ad-hoc 签名不等于公证；Web 须上传[完整静态资源](../webApp/README.md#生产构建与-github-pages)。
文件存在、归档检查或构建成功不能证明启动、通知、录音、导出或账号写入可用；运行中任务标为“构建中”，不得预报成功。

### 清理与验证

清理前备份，读清断言和调用方；删除后同步清理独占 helper、资源、依赖及 CI 引用，仍有消费者的 helper 与必要契约文档不随目录一刀切删除。
保留许可证、来源及必要协议说明，不留下统计快照、个人路径、历史进度或修复故事。
按改动选最小检查：纯删除核对引用、diff 和必要编译，修改驱动或 CI 判断才定向验证；不默认全量、多变体、多设备重跑，不为删测试新建框架。
作者解释保留价值及覆盖损失，评审者核对重复和成本，CI 只执行已选检查；实际页面验收不等于新增永久用例，编译成功和旧报告不代替本次行为通过。
