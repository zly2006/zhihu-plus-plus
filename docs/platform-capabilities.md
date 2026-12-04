# 平台能力与边界

本文记录宿主能力、产品取舍和运行条件；未完成的行为验收集中列在[验收与发布边界](#验收与发布边界)。构建、资源和归档检查以对应提交的 CI 结果为准，不代替运行验收。

## 包型与共有能力

- **皮肤**默认使用 Material 3 Expressive。Android 和 iOS 的 Lite、Full，以及桌面和 Web，均可在外观设置里切换 Miuix。
- **包型**：Android Lite 与 iOS Lite 不含离线 NLP（语义推理、自动抽词）；Full 提供相应入口，模型加载后才能执行语义过滤。PC 默认 Full，Web 按 Full 功能装配。
- **分词与自动抽词**：Full 的首页“按关键词屏蔽”和关键词管理提供提取入口。Android/JVM 使用 HanLP；Apple 使用系统 `NLTokenizer`、Web 使用 `Intl.Segmenter`，再执行共享 TextRank，模型已加载时才使用 MMR。系统词典及词性处理不同，候选不保证逐词一致；不支持 `Intl.Segmenter` 的浏览器禁用抽词。非 Android 最多处理前 16,384 个 UTF-16 字符，单字可能因长度规则省略。分词不需 embedding 模型，共享本地推荐排序也不依赖 HanLP。
- **模型条件**：非 Android 的离线语义过滤需用户主动下载并加载固定模型与 tokenizer，约需 407 MB 下载空间，推理另需足够内存。首次下载需联网；下载、校验、存储或运行库加载失败时模型不可用。待过滤正文不上传云端推理。
- **阅读引擎**：Android Full/JVM 可选提椠或 HRM。Android Lite、Apple 原生和 Web 使用 HRM。Android Lite 首次遇到使用默认字体的公式时下载 KaTeX，缓存后可离线排版。等待时可阅读 TeX 原式，失败时可在当前文档重试。
- **自定义公式字体**：Android/JVM 可导入带 OpenType MATH 表且平台能够加载的 OTF/TTF；私有副本由 HRM 与提椠共用。HRM 通过 `MarkdownRenderKeys.Math` 绘制自定义公式；提椠在 Android Full/JVM 可用，默认字体为 Lete/STIX。Apple 原生/Web 不提供导入；字体副本和选择不参与 WebDAV 同步。

## 更新与交付

- Android、JVM 和 Apple 原生共享检查、可取消下载、校验、就绪及失败状态；自动检查使用稳定版、三小时间隔和跳过版本设置，不自动下载或安装。手动检查不受跳过版本限制。
- Android 精确选择 Full / Lite APK；桌面按系统、架构及 JVM / Native 宿主匹配正式发布资产。没有匹配文件时打开官方发布页，不报告下载或安装完成。
- iOS 的 Full / Lite unsigned IPA 使用共用设备构建工作流；Release/Nightly 收集同次运行、同一提交的两种包并校验摘要。更新器仅在正式发布资产中找到匹配文件时交付，否则打开发布页。unsigned IPA 安装仍需签名。
- Web 使用本站版本指针和应用缓存，不使用 GitHub Token 或 Nightly 通道。新版本校验完成后由用户确认刷新；本地存储占用与运行内存分别计算。

## 共享交互与系统入口

- 各宿主复用共享多图查看、富文本编辑和视频播放。
- 本地浏览历史只记录能重新打开的回答、文章、问题、想法、人物和话题；设置、历史页等工具页面不写入。不兼容的旧记录在读取时跳过，下次写入时一并删除；整份文件损坏时保留原文件并提示读取失败。
- 桌面列表在当前栏提供刷新按钮；Web 区分移动 UA（含桌面模式 iPad）与精细指针，触屏 PC 不因有触点而隐藏按钮。内容区获得焦点时，`F5`、`Ctrl+R`（macOS 可用 `⌘R`）刷新当前栏，输入框和弹层不接管按键，浏览器强制重载快捷键保持原样。鼠标拖动和滚轮不触发刷新，触屏下拉和末端分页照常使用。
- Miuix 覆盖应用自有的图片、段评、下拉操作菜单及 JVM 文本右键菜单；公开 `TextToolbar` 保留复制、粘贴、剪切、全选和自动填充。Web 框架默认文本右键菜单、Android 现代文本菜单与系统 Assist 由平台呈现，完整条目缺少公开转发接口。
- Web、iOS 与 macOS 原生支持选图识别及用户主动开启的实时相机扫码；页面覆盖、后台或取消会停止相机。JVM 仅支持选图。Web/JVM 的官网确认页使用系统浏览器会话，须核对官网账号；Apple 使用当前账号的独立非持久网页会话。扫码识别不自动批准登录。
- `zhihu-plus-plus://open?url=...` 与主动读取剪贴板只接受受支持的知乎链接，不接管任意 HTTP(S) 默认处理。Linux 需桌面集成，Windows 需安装注册。
- 持续使用提醒、阅读页键盘翻页和 Apple 系统深浅色使用宿主执行者。Windows/macOS 监听系统强调色；Linux 需已运行且提供 `accent-color` 的 Settings portal，缺失或断开时可用自定义色，当前不自动重连。系统强调色不等同于 Android 壁纸原始色；iOS/Web 使用自定义色。macOS 原生侧栏不使用共享浮动底栏。

## Android

- **宿主**：Full / Lite APK；最低系统和构建方式见 [Android 构建](development.md#android-变体)。
- **PDF**：WebView 文本排版配合 `PrintManager`，用户在系统打印界面选择保存 PDF 或其他目标。应用观察打印任务状态，但不持有最终文件，打开打印界面不等于文件已保存。
- **系统条件**：朗读需系统音色；录音、照片保存及通知按系统版本申请权限。通知由 WorkManager 调度，受联网和节电约束，不保证即时送达。

## Windows

- **宿主**：x64 JVM，默认 Full；MSI/MSIX 内含 Java 运行时。未提供独立 Windows 原生 UI 目标。
- **PDF 与 NLP**：OpenHTMLToPDF / PDFBox 配合随包字体生成可选择文本的分页 PDF；ONNX Runtime 推理运行库仅支持 x64。
- **通知**：正式 MSI 需通过[打包脚本](../desktopApp/windows/README.md)完成 per-user 注册；直接运行 JAR、复制目录或未注册安装包不具备该入口。可选 MSIX 需正式签名并安装。仅进程运行时检查新消息，已投递通知可冷启动应用；通知权限、勿扰和窗口策略可能阻止呈现或聚焦。
- **分享**：传递文本、链接或真实图片文件，复制为独立操作；选择接收方不表示已发送。

## Linux

- **宿主**：x64 JVM AppImage，默认 Full，内含 Java 运行时；未提供独立 Linux 原生 UI 目标。
- **PDF 与 NLP**：使用 JVM 文本分页 PDF 和 ONNX Runtime。运行库支持的架构不等于已有对应 AppImage。
- **音频**：需可用音频服务；朗读需安装并启用 Speech Dispatcher、配置语音后端（如 `speech-dispatcher-espeak-ng`）。AppImage 只携带客户端依赖，不包含或启动语音服务。
- **通知与分享**：通知需用户会话 D-Bus 和支持 actions 的 `org.freedesktop.Notifications`，退出后不能恢复点击入口。邮件草稿通过 Email portal 传递真实附件 FD；文件定位使用 `FileManager1.ShowItems`，需桌面提供相应服务。这不是全应用分享选择器，接受草稿或显示文件不等于附件已发送。

## macOS

- **宿主**：arm64 原生 `.app`，最低 macOS 14；另有 JVM `.app` 构建入口，均默认 Full。
- **PDF**：原生宿主通过 WebKit 打印操作生成保留文字的 A4 分页文件，经保存面板交付；JVM 使用文本分页 PDF，两条路径独立验收。
- **NLP**：原生 arm64 使用 ONNX Runtime C API，最低 macOS 14；JVM 最低 macOS 13.4，运行库支持 Intel / Apple Silicon。安装包须保留运行库、资源和许可证。
- **系统条件**：朗读、录音、保存与系统分享使用系统 API 和相应许可。选择分享接收方不等于完成发送。JVM 通知需有效应用标识的真实 `.app`，不能直接运行 JAR；两种宿主均仅在应用可运行时检查消息。

## iOS

- **宿主**：最低 iOS 16，arm64 设备及模拟器，Full / Lite；构建和隔离方法见 [iOS 宿主](../iosApp/README.md)。
- **PDF 与分享**：WebKit formatter 和 `UIPrintPageRenderer` 生成文字 A4 分页 PDF，经 Files 交付；图片通过 Photos 保存，附件通过 `UIActivityViewController` 分享。取消或拒绝权限不算交付成功。
- **输入**：音量键保留系统用途；外接键盘支持方向键、Page Up/Down、空格、Shift+空格和 Home/End，仅当前阅读页未编辑、无覆盖层时处理。
- **后台**：朗读、AAC 录音、本地通知和轮询受生命周期约束；未配置 APNs，挂起或退出后不保证抓取消息。

## Web

- **宿主**：实验性 Kotlin/Wasm 静态站点，需支持 WebAssembly GC 的现代浏览器；完整资源、启动及部署见 [浏览器版](../webApp/README.md)。
- **账号与跨域**：共享 Ktor 登录、签名和业务通过限域 GM 桥执行。账号及登录凭据保存在当前 origin 的 localStorage；XSS、同源脚本和相应权限扩展可能接触凭据，仅在信任来源时启用。退出删除当前账号，删除应用清理全部账号；临时扫码及上传凭据仅供在途操作。桥主机与管理器限制见[独立请求桥](../webApp/README.md#独立请求桥)。
- **缓存与删除**：正式版完整核心资源可离线启动，但知乎网络内容仍需联网；debug 每次加载开发资源。清缓存不删业务数据或模型；删除应用先停写再清本网站及同源共享业务数据，部分失败保持停用并可重试。旧版或冻结页面未确认停写时需关闭，跨存储删除没有原子回滚。官网 Cookie、服务器内容、磁盘导出、浏览器权限及 PWA 图标不在删除范围，细节见[启动与缓存](../webApp/README.md#启动)。
- **PDF**：用户通过浏览器打印界面保存，应用不能区分保存、打印和取消，也不能读取或直接分享另存的 PDF。
- **NLP**：ONNX Runtime Web 在独立 Worker 按需加载。需安全上下文、Worker/WebAssembly、OPFS / IndexedDB / Web Locks / Cache Storage 及足够存储与内存；下载受来源 CORS 约束。网站数据被清理或回收后需重新下载，Worker 终止后需重新加载模型。
- **通知**：页面可运行时轮询，后台可能被节流，冻结或关闭后停止。Service Worker 只处理静态资源和已投递通知点击，不持有账号凭据，不提供关页后的新消息推送。
- **系统条件**：录音需麦克风权限；文件分享需用户手势及 Web Share 文件支持，否则下载。后台、休眠和关页影响朗读、录音与轮询。WebDAV 需 HTTPS，并允许当前来源、方法和认证头的 CORS。

## 验收与发布边界

| 范围 | 尚需对应环境验收 |
| --- | --- |
| 共有 | 非 Android 的自动抽词及模型下载、推理、卸载；输入法、编辑、媒体解码、后台中断；扫码权限、预览方向及真实账号确认 |
| Android | 系统打印服务中的中文、图片、公式、链接、分页、取消及文件交付 |
| Windows | MSI 注册、签名 MSIX、通知冷/暖点击、系统分享、录音及打包后的 PDF/NLP |
| Linux | 各桌面的通知动作、音频、录音权限、PDF 排版及模型生命周期 |
| macOS | 权限拒绝、音频中断、分享交付、通知点击、原生/JVM PDF 及 NLP 打包 |
| iOS | Lite 交互、最低版本、真机、中文及外接键盘、权限与音频中断、PDF、模型、数据库迁移及重启恢复 |
| Web | 真实管理器的跨沙盒函数、登录与上传端到端，PDF、NLP、权限交互及跨域图片展示/导出 |

iOS 游客导航 XCTest 只覆盖登录说明、游客进入外观及返回；设备包与模拟器包另查资源、许可和归档，均不覆盖表中行为，范围见 [iOS 宿主](../iosApp/README.md#手动构建与-ci-验收)。

AIGC 标记默认关闭，Web 服务 CORS 仍待部署。签名 IPA、签名 MSIX 和 App Store 发布尚未完成；macOS ad-hoc 签名不等于正式签名或公证。构建入口、归档或工作流配置不代表服务已部署、制品已发布或可直接安装。
