# UI 开发指南

改 UI 前先确认页面入口、状态所有者和复用组件；文档不代替源码。

## 代码入口

- [路由与参数](../shared-core/src/commonMain/kotlin/com/github/zly2006/zhihu/navigation/NavDestination.kt)、[目的地分类](../shared-core/src/commonMain/kotlin/com/github/zly2006/zhihu/navigation/NavDestinationClassification.kt)。
- [访问导航](../shared-ui-components/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/navigation/)、[账号与访问状态](../shared-ui-components/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/state/)、[平台 UI 接线](../shared-ui-components/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/platform/) 属于应用组件层。只有 `AppNavEntry` 是框架栈键；业务目标不依赖导航框架。
- [主壳](../shared/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/ZhihuMain.kt)：主栈、详情栈、主 pager 和分栏；导航偏好状态同属 `shared` 的 [ZhihuMainPreferences](../shared/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/ZhihuMainPreferences.kt)。各平台向主壳提供同一个 `ZhihuMainNavigationCoordinator` 处理路由提交，宿主接入窗口、通知和生命周期。布局和路由共用两栈事实读取；导航动作读取当前栈，沿用渲染时的窗口约束。
- 功能模块注册业务路由：[搜索](../shared-feature-feed/src/commonMain/kotlin/com/github/zly2006/zhihu/navigation/FeedNavEntries.kt)、[内容与创作](../shared-feature-content/src/commonMain/kotlin/com/github/zly2006/zhihu/navigation/ContentNavEntries.kt)、[账号、设置与通知](../shared-feature-settings/src/commonMain/kotlin/com/github/zly2006/zhihu/navigation/SettingsNavEntries.kt)。
- [基础控件](../shared-design-system/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/components/)与[主题和 token](../shared-design-system/src/commonMain/kotlin/com/github/zly2006/zhihu/theme/)属于纯设计系统，不读取业务设置或账号；[应用组件](../shared-ui-components/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/components/)负责设置绑定、页面可见性与消息接入。
- [图片保存与分享](../shared-ui-components/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/platform/ImageDelivery.kt)由 UI 平台层装配，入口显式传入原账号 Client；Android 独立图片窗口也通过参数传入，不假定新 Compose 树继承账号注入。Android WebView 的图片菜单复用同一组账号绑定回调，不自行启动全局任务。
- [URL 与剪贴板工厂](../shared-ui-components/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/platform/PlatformUiActions.kt)属于 UI 接线；[窗口消息](../shared-runtime/src/commonMain/kotlin/com/github/zly2006/zhihu/runtime/platform/WindowUserMessages.kt)、[设置 Compose 入口](../shared-runtime/src/commonMain/kotlin/com/github/zly2006/zhihu/runtime/platform/SettingsComposition.kt)、[构建信息](../shared-runtime/src/commonMain/kotlin/com/github/zly2006/zhihu/runtime/platform/AppBuildInfo.kt)和[文件导入](../shared-runtime/src/commonMain/kotlin/com/github/zly2006/zhihu/runtime/platform/FileImport.kt)属于 runtime 装配。业务对象接收接口，不从这些组合入口取得宿主；独立窗口继续显式提供消息和账号上下文。
- [设置页面](../shared-feature-settings/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/subscreens/)、[正文渲染](../shared-ui-base/src/commonMain/kotlin/com/github/zly2006/zhihu/markdown/)、[应用更新](../shared-updater/src/commonMain/kotlin/com/github/zly2006/zhihu/updater/)。基础页面的平台声明按 [阅读 UI](../shared-ui-base/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/ReaderUi.kt)、[评论文字能力](../shared-ui-base/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/CommentTextPlatform.kt) 分文件；保留其共享 UI 包，不与 runtime、export 或 updater 的实现命名空间混用。

查调用方时覆盖所有共享模块，不只搜 `shared`：

```bash
rg '<组件名或 preference key>' app shared* desktopApp macosApp iosApp webApp -g '*.kt' -g '*.swift' -g '!**/build/**'
```

## 导航与启动

- 新增目标先检查 `NavDestination` 和宿主的路由注册；页面使用宿主提供的导航入口，不另建返回栈。
- 业务目标相同不意味着同一次进入；保留页面实例、ViewModel、保存状态和返回上下文，不按业务 ID 删除已有实例，不用时间窗口掩盖未经确认的重复导航。
- 主栈和详情栈的 `AccountViewModelStoreProvider` 将默认业务 ViewModel 归当前客户端；隐藏条目切号也清理旧业务任务。阅读访问、滚动与 tab 选择显式使用 `rememberVisitViewModelStoreOwner`，保存状态注册表不随 client 重建；草稿仍按稳定账号分区。仅业务加载使用账号绑定协程，纯布局动效沿用 Compose 生命周期。
- `bottom_bar_items`、`startDestination` 和账号快捷入口尊重用户保存的选择，不为了迁移改变默认值、顺序或在线历史的进入方式。
- 平台入口继续承担外链解析、历史记录和来源信息。新增 deep link 同时检查 Android intent、剪贴板与桌面入口。
- 点开链接用 `resolveNavigationUrl`：已支持的知乎内容进应用内页面，其他 HTTP(S) 链接按宿主打开。原生宿主使用 `WebPage` 或显式的 `rememberWebViewUrlOpener`，选择「在浏览器打开」才交给系统浏览器；[Web 宿主](../webApp/README.md#页面地址)打开新标签，不改变应用内导航历史。被动识别剪贴板仍用 `resolveContent`，不要自动打开普通网页。
- 返回沿用现有宿主。详情、弹层和主 tab 的返回优先级分别核对，不叠加会重复退栈的 handler。
- 大屏按实际栏位和布局边界处理转场，不能裁切或压暗另一栏；窄宽切换保留阅读实例与来源上下文。
- 分隔线拖动时预览栏宽，松手后保存 `landscape_list_pane_ratio`。窗口变化按当前可用宽度换算，不把单栏或窄窗口的临时宽度写回设置。
- 桌面窗口只保留框架的返回 dispatcher；焦点控件先处理按键，未消费才转换为返回。真实 ESC 链路在打包应用中验证，离屏 handler 测试不能代替。
- 原生 chrome 只渲染调用侧提供的模型、选中态和动作，不硬编码产品目的地，不用可变回调槽转发。macOS 分组侧栏使用 source-list 语义，保留 Compose 根视图，并在全部 overlay 的共同父布局施加侧栏 inset。
- Android Launcher 的 `SplashActivity` 是指向 `MainActivity` 的别名，不创建额外 Activity。Android 12 及以上由系统 `SplashScreen` 播放标识动画，首个应用页面就绪即交接，不在 Compose 中重播，也不强制系统等动画播完。旧版 Android 和 iOS 的系统启动页显示同一初始姿态，再由共享组件接续。
- 开场只做一次加号展开：蓝色加号从猫耳附近移到左上方，猫标同步轻抬归位。Android 矢量和 Compose 的时间轴、缓动、初始姿态一致；底色跟随系统日夜模式。尊重系统动画倍率；无循环、固定停留或二次退场。部署时从真实 Launcher 检查冷启动和热重入。

## 设置

- 复用 `AppSettingsPage` 和 `SettingItem*`。跳转行有箭头；开关和选择行由控件表达状态，整行保持可操作。
- 设置读取使用现有可观察绑定。需确认后保存的输入仍持有草稿，不改成每次按键立即写入。屏蔽规则的导入／导出由 settings 内部的 [BlocklistRuleTransfer](../shared-feature-settings/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/BlocklistRuleTransfer.kt) 装配，共享 UI 不持有其 DAO 选择、备份文件名或反馈策略。
- 新增或移动设置时核对 key、默认值、运行时读取、父项禁用、设置搜索和 `settingKey` 高亮。目标被隐藏时跳到父项，不跳到空白位置。
- `fabSize` 默认 100%，范围 70%–150%、步长 10%；外观页、设置搜索和运行时共用该键，通过可观察绑定即时生效。作用于翻页、跳答／收藏夹随机刷新、列表回顶／刷新、收起朗读控件等现有可拖动小控件，不包括账号面板的创作行或展开的朗读面板。缩小视觉尺寸仍保留至少 48dp 触摸热区；拖动边界沿用 `DraggableFloatingPlacement` 对实际布局的测量，并同步页面避让留白。
- 父项禁用时，行内分段控件和按钮也禁用；不只改说明文字。恢复备份不覆盖本机连接信息和凭据。
- `themeMode`、`uiThemeStyle`、`bottom_bar_items`、`startDestination` 等状态只从权威设置读取，平台 toolbar 不维护另一份选择。
- 账号设置按“账号与安全／显示与阅读／内容与隐私／系统／关于”分组，账号与登录维护不依赖开发者模式。手机底栏默认主页、关注、日报；历史从账号面板进入，不占手机底栏位置。桌面和 Web 侧栏里的历史和主页一样是主分页，直接显示在列表栏，不另压页面。其余可选项目保留用户选择，没有主页时须保留账号设置出口。

## 皮肤与共享组件

- Lite 与 Full 共用 Material 3 Expressive 和 Miuix 两套皮肤。外观设置、搜索和主题根使用同一份皮肤偏好。
- 共享页面通过 `App*` 和 `LocalAppSkinTokens` 取控件、颜色与字阶，不直接依赖 miuix theme/basic/popup。
- API 与平台能力以版本目录及源码为准；参考镜像保留出处与许可，不当作运行实现。
- 主题根的组合位置保持不变，换肤只更新值，避免重建导航和浮层状态。两套皮肤共用业务状态，不复制页面或 ViewModel。
- Miuix 的「HyperOS 风格」通过独立 `miuixStyle` 偏好选择 HyperOS 3 / 4，默认 HyperOS 4。风格决定官方控件类型，「模糊效果」和平台能力只决定是否提供采样背景；关闭模糊时保留 HyperOS 4 形状、选中态和布局，使用官方实心回退，不换回 HyperOS 3。复杂标题、复合菜单及导航标签不能为更换材质而丢失。
- M3E 的控件风格与 Material 动态配色算法是不同维度。保留 Miuix 原生色表及 Markdown 等消费者所需的 Material 颜色投影；可见控件优先按皮肤分派，不能仅凭 `Text`、`Icon` 或 `ColorScheme` 的 import 判断混用。
- Miuix 容器中的 Material `Text`/`Icon` 需要在容器内容作用域桥接内容色；只改页面颜色不能修复按钮或卡片中的前景色。Markdown 等 Material 路径也要使用投影后的配色。
- 形状、字阶和动效优先采用原生 token；共享固定尺寸使用 `AppDimens`。无实际布局或状态差异时，不增加 index、圆角或颜色参数。
- 顶栏复用 `AppTopBar`、`AppCompactTopBar`、`AppPageTitleBar`，通过 `onBack` 和 `backTag` 提供返回。保留已有 tag；Miuix 不提供逐项 tag 的原生控件按容器和文字定位，不加透明影子点击项。
- Miuix 顶栏以设置子页为对齐基准。玻璃背景从当前栏位的顶边开始，按钮留白在栏内；页面不在顶栏外再叠顶距。展开标题保留完整换行和独立的点击区域。
- 分组标题与行内前导容器对齐，前导图标使用共享尺寸；底部滑杆和分段选择占满可用宽度。大字号放不下时允许增高或换成单选列表。
- 单值选择使用现有原生选择菜单；带独立删除动作的复合菜单不强改成单选菜单。长菜单可滚动，末项必须可达。

## 状态式输入与控件

- `AppTextField`、`AppSearchField` 直接接收所有者持有的 `TextFieldState`，不在控件内复制 String 状态。输入过滤仅修改 `TextFieldBuffer`；搜索、字段联动和保存等业务副作用由所有者处理。提交直接读取当前状态，不等待观察器回写第二份文本。
- M3E 表单使用官方 `roundedShape`、`tonalColors()` 与 `TextFieldLabelPosition.Inside` 配套样式；普通输入和安全输入一致，搜索保留胶囊，Miuix 保留原生外观。
- 密码、Token 和 Cookie 使用 `AppSecureTextField`，显隐复用同一状态；不得使用普通输入加遮罩替代安全文本框，也不把敏感内容放进 Saver。Cookie 导入是单行横向滚动，完整粘贴文本仍交给导入校验。
- `AppSlider` 使用 `SliderState` 和明确的变更/完成回调。范围和步数由状态定义，外部设置变更同步到同一状态；即时保存和松手提交不能互换。
- 想法正文在规范 Markdown 话题链接中保存 ID，`OutputTransformation` 只改变显示；选择、删除及撤销使用同一文本状态。预览、草稿与发布从同一快照生成 HTML 和话题列表，不按显示名称重新绑定 ID。推荐、保存和发布的协议交给绑定账号的 editor API；页面保留查询节流与迟到结果检查、本地草稿和发布反馈。系统复制提供可见文字，「复制 Markdown」保留选区中的明确话题链接。旧草稿只在读入时迁移，无法解码或版本未知时不自动覆盖原稿。

## 评论发送

- [评论功能](../shared-feature-comments/) 持有窗口、编辑和线程状态；正文通过 [CommentPanel](../shared-ui-base/src/commonMain/kotlin/com/github/zly2006/zhihu/ui/comments/CommentPanel.kt) 请求展示。普通面板保留原位以接收深链和保存草稿；Markdown 预览不装配评论，段评收到真实目标后才装配。
- 桌面直接显示输入框。手机和平板点开入口后展开编辑面板，收起时在入口单行预览目标草稿的首个非空行。没有草稿时提示回复对象或“写评论／写回复”。Web 按移动 UA 与主输入方式判断，窗口宽度变化不切换同一编辑会话的呈现方式。
- 评论编辑器的发件账号选择器仅以真实名称标识账号，已选入口及展开菜单（当前账号和关联身份）均不显示头像；长名称在有限宽度内单行省略，保留完整无障碍名称，并为展开箭头、选中勾选留出空间，不挤占发送设置。保留选中态，不影响其他区域头像或全局账号切换。选择账号不修改全局登录状态或草稿，只在发送时使用所选身份。
- 「默认同步」是设备设置，取消勾选同时关闭默认；段评不发送同步选项。账号绑定的附件不能静默改投其他身份。
- 关联身份切回失败时保留恢复信息，后续恢复不得重发已经成功的评论；错误必须与发送结果区分。

## 玻璃与弹层

- `AppScaffold` 登记当前层的内容采样源；采样前铺不透明底色，避免透明区模糊扩散。浮动控件只采样下方内容，不采样自身。
- 开启玻璃时容器透明，tint 在模糊结果中混合；另画不透明底色会盖住模糊。半径和 tint 取共享值。
- RuntimeShader 不支持或用户关闭效果时退回实心容器，导航文字、选中反馈和手势仍保留。
- 默认导航使用各皮肤的图文项。M3E 使用 Apple 悬浮底栏的布局和折射材质。底栏横拖时选中指示、图标和文字颜色随位置更新，松手才切换。窄窗可滑动查看屏外项，从当前项拖选。整格保留 tab 语义和 `nav_tab_*`，轻点重选交给分页宿主。内容区可左右滑动。
- `AppOverlayHost` 在背景模糊之外承载 popup。确认框使用能覆盖当前 Sheet/Dialog 的窗口级宿主；独立评论窗口内的排序菜单不能投递到下层页面。
- 页面被新路由覆盖时隐藏所属弹层，但不执行 dismiss、不重置草稿和滚动位置；返回后恢复。发布、删除和退出等动作先确认。
- 弹层的边距由标题或操作区容器提供，关闭键保持 48dp 命中范围，不缩小图标按钮或靠玻璃材质内空白凑边距。预览保留固定的关闭、主操作和独立可滚正文。
- 应用 Tooltip 显式使用深底白字，不继承锚点的选中态或主题强调色；锚点自身仍需要无障碍名称。
- 窗口内的应用消息共用同一队列和超时，显示用当前皮肤的原生 Snackbar；弹层移动和切换皮肤不创建另一套消息状态。
- 评论文字草稿按稳定账号身份和线程保存。发送中重开面板仍能编辑，同一份草稿不能重复提交，成功确认只清理已提交的内容。子评论模型按面板/线程属于账号 store。换客户端时重建禁评、关系及发送状态，不销毁整个文章组合，也不把附件、录音或待发送操作迁给另一账号。子评论保存快照恢复前核对账号身份。
- Web 的扫码、文件交付与运行异常 DOM 对话框沿用 `zhihu-dialog` 及当前皮肤色表；鼠标悬停和按下使用底色反馈，M3E 按钮按下采用官方小按钮的 8dp 圆角形状，Miuix 保持自身形状。键盘焦点使用 `:focus-visible`，不全局禁用焦点轮廓；保留原生模态、Esc、高对比与减少动画模式。
- 窗口级底部面板使用 `AppBottomSheet` 与 `rememberAppBottomSheetState`：Miuix 使用原生窗口级底部面板，M3E 使用 Material 底部面板。录音等业务通过 `confirmDismiss` 禁止关闭；关闭后导航须等待 `hide()` 成功，不能以卸载内容或固定延时冒充关闭完成。Miuix 输入焦点依据内容已放置，不伪造半展开状态或开场动画完成回调。评论编辑器优先收起当前的键盘或表情面板，下一次返回才关闭编辑器。

## 阅读与页面状态

- 完整标题、作者、正文和操作区共用阅读列。回答、人物主页和想法使用所在栏的全部可用宽度；普通文章单栏仍保留居中的阅读宽度，分栏不跨栏。图片和悬浮控件按实际栏位和遮挡范围避让。
- 展开的朗读面板贴当前栏的安全底边，只有同栏操作底栏上移，滚动内容按实际遮挡预留一次末尾空间。收起后的朗读胶囊默认在可见底栏上方；另一栏的按钮和用户已拖动的位置不随之移动。
- 长标题展开时完整测量，收起状态按组件契约显示。不为新增按钮把原标题或正文改成省略号。
- 加载、失败和成功空态分开。首屏无内容时保留低成本处理后的渐进展示，详情、NLP 等耗时过滤随后更新；不要为统一提交而让页面等待全部过滤。候选展示不等于游标、缓存和曝光已确认，反向过滤等特殊模式沿用自身契约。
- 刷新与追加失败保留已有内容；旧请求或异步过滤不能回写新一轮状态。不擅自改变分阶段显示、单项失败容错和重试反馈。
- 回顶和刷新共用一个浮动位置，只在至少 600 × 480dp 的桌面窗口或短边至少 600dp 的平板窗口启用；按应用窗口而非栏宽判断。向列表起点滚动时提供回顶，倒序私信回到最新；回顶不触发请求，抵达起点后才在同一位置显示刷新。小窗不预留浮钮空间，触屏仍可下拉。手动刷新指示不跟启动或追加；桌面快捷键调用当前可见栏的业务动作，输入、弹层、预组合分页和退场条目不触发后台刷新。
- 上下翻页按钮按可见栏绑定滚动视口，在各自栏内使用相同边距；菜单或退场使目标暂停时不接管另一栏。回答标题在展开、折叠和沉浸模式下单击进入所属问题，不依赖正文是否在顶部；标题双击只回到本页起点，不同时导航，也不依赖翻页按钮是否开启。输入框、正文选择及顶栏其他动作保留原手势。
- 触摸拖拽、鼠标滚轮和键盘滚动按各自输入路径验证，短内容也单独核对 overscroll；框架默认效果与自定义效果只保留一份，不用触摸结果代替桌面输入验收。
- 回答拖拽切换只接收触摸或笔的真实释放，鼠标拖选和滚轮留给正文；失焦、取消或丢失释放只复位，不用静止计时伪造松手。底栏鼠标拖选须核对主键和真实释放，子分页交接结束后释放父分页的临时归属。
- 正文和排版样张共用字号、行高、段间距及公式字号的换算，变化不需要重建 AST；样张不装配正文搜索、选择或段评。Android 的 Compose 选区和 WebView 共用 `shared-ui-components` 的外部文本处理项过滤规则，无法识别的菜单项原样保留。WebView 正文仅保留兼容，不接新阅读功能。
- 正文搜索的匹配、定位与状态隔离见 [Markdown 依赖](markdown-library-dependency.md#正文搜索)。
- 段评创建、已有划线与计数见 [段评选区契约](segment-selection-contract.md)。
- 段评末端图标不占原文字符，复制、搜索和选区不能泄漏布局占位符。
- 正文格式优先于段评注入。保留加粗、斜体；脚注、链接、图片或公式无法可靠保留时跳过该段高亮，不展平原文来匹配段评。

## 验证与参考

按[测试与 CI 职责](development.md#测试与-ci-职责)选最小检查，仅覆盖受影响的平台、皮肤与交互。设备操作和独立可用性评审的入口见[协作说明](../CLAUDE.md#构建与验证)，一次页面验收不自动变成永久测试。

原生规范查看 [Miuix](https://github.com/compose-miuix-ui/miuix) 和 [Material Components](https://github.com/material-components/material-components-android) 的对应版本；变体见 [KMP Android 构建](development.md#android-变体)。
