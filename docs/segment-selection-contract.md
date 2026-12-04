# 段评选区契约

新建喜欢或段评要求同一原始段落内可可靠映射的纯文本，至少 5 个 UTF-16 单位（`String.length`，不是码点数）。不满足时不提交并提示；复制、全选及已有划线的喜欢/取消不受新建门槛限制。

## 划线字段

推荐流可从 `data[i].target.segment_infos` 读取划线，回答详情从 `segment_infos` 读取；列表可能为空。接口和 `include` 以实际请求与响应为准。

- `pid` 对应正文的 `p[data-pid]`，`text` 为段落原文；`marks` 用 `start_index` / `end_index` 定位实际高亮。
- `marks[*].seg_info`（缺失时取 `master_seg_info`）包含 `seg_ids`、喜欢与评论计数及 `is_span`；同一段可能有多个 `seg_ids`。
- `allow_segment_interaction` 兼容布尔值和 `0/1`。对照 Web 时查看 `span.highlight-wrap.other` 及 `data-highlight-id`、`data-highlight-split-type`；有评论时可能带 `has-comments`。

## 定位与请求

- HRM 使用 `MarkdownSelectionInfo.ranges`；提椠使用 `CjkSelectionState.selectedRanges` 与稳定片段键映射。
- 显示块按转换器身份逐块校验连续性和文本，必须对应同一服务端 PID；多个显示块或换行不等于跨原始段落，不合并不同 PID 或独立同名 PID。
- 偏移为 UTF-16 半开区间，`br` 保留为 LF，重复文字按实际区间定位。原始段首 U+200B 对应段评中的 U+0020，保留等长偏移，不扩展为空白折叠、NBSP 归一化或任意零宽字符删除；未知嵌套分隔规则不猜测。
- 只接受未格式化文本节点；已有段评高亮是标注，不把加粗、链接、图片、公式或代码展平为纯文本，格式信息丢失时拒绝。已有划线展开到显示选区也须转换偏移。
- `createSegmentReactions` 的界面及请求入口均校验长度与定位。无授权、HTTP 失败或空响应不报告成功；传播取消异常，错误提示由正文页面持有，不随菜单关闭丢失。

## 已有划线

已有跨段 mark 不代表允许跨段新建。喜欢/取消及评论复用 `segment_id`，评论请求以 `segment.segment_id` 定位，不按引文重建或伪造单段坐标。引用按正文顺序连接真实切片，展示换行不计入原段偏移；打开已有评论不触发写操作。

## 计数

回答和文章在 `www.zhihu.com/api/v4/comment_v5` 读取评论列表时，通过两个 **HTTP 请求头**声明句评能力：`x-app-version` 为 10.62.0 或以上，`x-app-za` 的头值包含 `OS=Android` 或 `OS=iOS`。这些值不写入 URL 查询串。当前读取复用评论协议的 11.12.0 / Android，不切换账号、认证方式或域名。

普通根列表用 `counts.segment_comment_counts` 显示句评总数；只有整篇 `segment_comment` 列表的 `counts.total_counts` 才能补充这个数字。单段 `segment/root_comment` 的计数不能当作整篇总数。缺少可信总数时，有已知下界则显示 `≥N`，不把缺失当作零。

按实际请求客户端和正文类型/ID 隔离增量。详情捕获累计水位，成功正文发布后叠加后续增量，失败保留旧快照；请求成功才增减，普通评论不触发段评事件。旧跨段 ID 一次操作只记首个，读取去重；不猜测根评论删除级联数或宣称服务端强一致。
