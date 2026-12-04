# Markdown 依赖

各库的 Maven 坐标与直接请求版本见[版本目录](../gradle/libs.versions.toml)。提椠的源码来源、固定提交及补丁见[源码锁文件](../gradle/upstream-sources.lock.json)。

- HRM Markdown：官方 Maven 的 `io.github.huarangmeng:markdown-parser`、`markdown-renderer`，包名 `com.hrm.markdown.*`；编译和打包均不替换为本地源码项目。图片通过 `MarkdownRenderKeys.Image` 注册应用渲染器，与视频指令插件同时保留；页头、页尾和选区工具栏使用 `MarkdownComponents`。
- Android Lite 和 Full 将 Mermaid 围栏作为代码块显示。两者保留普通正文所需的 `diagram-core` 默认主题，省去图表的解析、布局和绘制模块。
- HRM LaTeX：`io.github.huarangmeng:latex-parser`、`latex-renderer`，包名 `com.hrm.latex.*`。默认公式使用 KaTeX。Android Lite 首次显示含公式的文档时，按固定 SHA-256 校验官方纯字体包。HRM 在字体就绪前显示 TeX 原式，读取失败时提供重试。字体就绪后通过 `LatexConfig.fontFamilies` 排版，后续离线使用本地副本。其他包型使用随库字体。Android/JVM 选择自定义数学字体时，通过 `MarkdownDirectivePlugin` 在 `MarkdownRenderKeys.Math` 注册提椠 OpenType MATH 测量与绘制，正文仍由 HRM 渲染；`MarkdownMeasuredContent` 的尺寸、行内基线和绘制复用同一公式结果。
- 提椠：`org.tiqian:markdown-compose` 及配套数学字体用于 Android Full 和 JVM。Android Lite 使用 HRM；自定义公式字体通过 HRM 绘制。Native 使用 HRM，不提供提椠渲染。字体切换替换不可变字节快照并使对应布局缓存失效。

必要的提椠缺口按[上游补丁维护](development.md#上游补丁维护)处理。用目标变体的 `dependencyInsight` 核对最终传递依赖与 HRM 官方来源；补丁记录不代替 Maven 解析结果。

## 属性、事件与导出边界

[MdAst.kt](../shared-domain/src/commonMain/kotlin/com/github/zly2006/zhihu/markdown/MdAst.kt) 将原始块属性、段落 `data-pid` 和图片尺寸保存到 AST；Figure 保留容器属性与带 `img.` 前缀的原图属性。内容源属性仍不可信：宿主事件与导出按用途校验，区分原文和应用注入标记，不因属性透传而执行脚本。容量与安全约束以实际 API 和消费路径为准。

## 缓存与布局契约

- AST 保留全文语义，IR 保留全文渲染结构；可见布局缓存保存测量与几何结果，按内容、宽度、字体和主题失效。缓存复用不等于惰性测量。
- 正文使用 `enableScroll=false` 和宿主持有的 `ScrollState`；布局能力须核对该实际入口，不能从内部缓存类推断。
- 全文选择、脚注、图片列表和全局后处理不依赖可见子树。内容替换使旧选择失效；滚离返回仍保留高亮、手柄和完整复制。
- 公式后台解析不等于后台测量；性能判断测到实际布局与绘制完成，方法见 [性能回归审查](../.agents/skills/zhihu-performance-regression-review/SKILL.md)。

## 正文搜索

正文工具栏的搜索由 `ArticleContentSearchState` 持有面板状态，两种渲染器通过 `MarkdownSearchState` 接入；只支持 Compose 正文，不支持 WebView。

- 使用渲染库文字模型做大小写不敏感的字面匹配，归一化 Unicode 空白并保留原始 UTF-16 偏移；行内格式不打断匹配，不跨逻辑段落，不做图片 OCR 或公式源码搜索。
- 全部命中浅色、当前命中深色，不重复叠色，不改变用户选区。前后按钮循环跳转，定位失败可重试；关闭时清除高亮，保留查询和阅读位置。
- 用命中行几何及 `BringIntoViewRequester` 定位；宿主唯一持有 `ScrollState` 并提供顶栏、底栏与朗读浮层遮挡。完全可见不动，部分可见靠近边，屏外尝试居中并受文档边界限制。
- 文档身份和稳定片段键隔离结果，旧查询不回写新状态；同一命中可再次定位，提交/跳转隐藏键盘，选择手势取消定位。

## 更新

核对官方根构件、平台构件及 metadata 后更新版本目录，不混入同包名分叉。阅读、编辑、导出和段评共用 AST，更新时一起核对 parser、HRM、Android Full/JVM 的提椠适配与平台 actual；补丁增删按[维护流程](development.md#补丁增删)处理。
