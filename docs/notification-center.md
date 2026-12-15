# 通知中心

「消息」提供四个通知分类、未读数、邀请回答和私信会话；通知卡可独立打开正文、引用、来源和作者，可靠评论目标支持文本回复及喜欢切换。邀请列表可分页并进入问题、写回答或已有回答。私信支持分页读取、文本发送和逐条时间切换。

会话长按按可用条件提供置顶/取消置顶、免打扰/取消免打扰和删除；私信消息长按提供复制、多选、删除、符合条件的撤回及举报，多选支持批量删除和举报。菜单也支持桌面右键、菜单键或 `Shift+F10`；正文片段选择放在操作面板中，删除与撤回先确认。举报仅针对对方消息，只打开官方表单，不自动提交。

通知设置沿用既有默认值；邀请保持 opt-in。不支持新建私信会话、媒体/贴纸发送、邀请或通知分类条目删除、想法行内反应、媒体播放和实时推送。服务端关系筛选的 `filter_type` 值未确认，不发送猜测参数或展示无效菜单。

## 接口与状态

请求沿用已核对的知乎 Android 协议，经当前账号客户端发送到 `https://api.zhihu.com`，不另建凭据副本。API 请求的 `x-zse-93` 在签名与发送边界保持单值 `101_1_1.0`，不叠加 Web 版本或重复值。

非 Web 宿主的当前已登录账号持有非空且不含空白或控制字符的 `mobileAccessToken` 时，仅向 HTTPS、默认端口且 URL 不含用户名或密码的精确 `api.zhihu.com` 自动补 `Authorization: Bearer ...`；已有显式授权（包括 OAuth）不覆盖。无凭据请求、`/images` 路径和 Web 请求桥不自动借用该 token；非 API 主机、HTTP、非默认端口或图片路径不携带账号 Bearer/OAuth，跨越这些边界的重定向即使返回 API 也不重新补入。

| 页面 | 请求 |
| --- | --- |
| 消息主页 | `GET /notifications/v3/message/v3?limit=20`，后续每页一次 |
| 邀请回答 | `GET /notifications/v3/timeline/entry/invite?invite_with_time_slice=1&limit=20`，后续每页一次 |
| 通知分类 | `GET /notifications/v3/timeline/entry/{entry}?limit=20`，后续每页一次 |
| 私信查看 | 首屏并行 `GET /messages/user/{peer}` 与 `GET /messages?limit=20&sender_id={peer}`，后续每页一次消息请求 |
| 私信发送 | 每次发送一次 `POST /messages`，直接插入服务端确认的消息，不立即二次拉取 |
| 会话置顶/取消置顶 | `PUT /notifications/v3/object/{id}/top`，form 字段 `on_top=1` / `on_top=0` |
| 会话免打扰/取消免打扰 | `POST /notifications/v3/message/mute/{id}`，JSON 正文 `{"value":1}` / `{"value":0}` |
| 会话列表删除 | `DELETE /notifications/v3/object/{id}`，使用消息首页行的真实 `id`，成功后按稳定列表标识移除 |
| 单条私信删除 | `DELETE /messages/{message_id}`，使用服务端消息 `id`，确认 `is_deleted=true` 后移除 |
| 批量私信删除 | `POST /messages/batch_delete`，form 字段 `message_tokens` 为逗号分隔的服务端消息 ID；确认 `is_deleted=true` 后移除所选消息 |
| 私信撤回 | `POST /messages/actions/cancel`，form 字段 `message_id`；确认 `success=true` 后显示 `content`，缺失时使用撤回提示 |
| 私信举报 | 打开 `https://www.zhihu.com/report`，单条用 `id`，批量用逗号分隔的 `ids`，另带 `type=message&source=android`；不调用举报提交接口 |

- `head` 提供四类及未读数，`column_head` 提供邀请入口，`data` 提供会话。分类按目标入口或已知 ID 识别，缺失才回退到标题；邀请不固定取第一栏，同时含 `inbox/{peer}` 的条目优先进入私信。
- 已登录且开启角标时，首页恢复前台后读取消息概览。未读数取 `head` 分类与 `data` 中符合应用内显示偏好的条目之和。请求失败、服务端明确拒绝或两组列表均缺失时保留上次的数值。
- 通知主页首次进入正常加载；已有分页状态时，返回页面或恢复前台后延迟 300 ms 静默获取首屏，按稳定 ID 更新并保留已加载历史与原分页游标。不切换加载指示或覆盖列表错误状态，失败保留已有内容；离开前台取消，切账号或手动刷新后丢弃过期结果。
- 时间线、邀请和私信各持有独立分页状态。应用内显示按动作副标题优先匹配，不用私信正文过滤会话或隐藏主动打开的邀请入口。
- 开启自动已读后，时间线首屏完整读取才调用本板块的 `POST .../actions/readall`。无法解析部分条目时仍展示其余内容，历史分页不补发标读请求。刷新后重新读取。
- 标读成功后才同步 `is_read` 与 `unread_count` 并确认本机回执。批量已读逐类处理四类中有未读的分类，保留失败分类、邀请、私信和未知分类的未读状态。关闭角标只影响显示。
- 卡片显示不预取详情。喜欢切换使用 `POST` / `DELETE /reaction/comments/{comment_id}/like`，成功才更新；回复确认发送后用 `comment_v5`，携带 `reply_comment_id`，必须得到服务端评论对象。失败保留输入。
- 私信发送将 `receiver_id`、`content`、`content_type=0`、`source_type=message_list` 编为 form，再加密并标明协议版本；成功清空草稿，失败保留。发送错误只进入操作提示，不写入或清除列表加载错误；列表失败文字及重试入口仅对应读取失败。
- 会话置顶、免打扰和删除均使用首页行的真实 `id`，不用对方 ID、消息 ID 或展示兜底 ID。置顶和免打扰要求 `action_info.has_extra_actions` 及对应 `can_top` / `can_mute` 允许；删除在 `action_info` 存在时遵守 `has_extra_actions` / `can_delete`，缺失时保留既有会话删除入口。成功才更新状态，置顶将该行移到列表首部；会话删除不表示撤回对方已收到的消息。
- 私信单条/批量删除与撤回沿用当前账号 Mobile 请求签名；批量删除和撤回签名使用原始 form，不套用发送 `/messages` 的正文加密。仅操作有真实服务端 ID、已识别类型且未撤回的消息。
- 官方 Android 11.17.0 的 `ChatService` / `ChatListHelper` 将单条删除与撤回分开；仅本人成功发送、两分钟内且未撤回的已识别消息可撤回，提交时再次核对。`is_canceled` 消息显示中性提示，不暴露失效动作；多选不提供批量撤回。
- 举报链接仅包含可操作且确认来自当前对方的消息 ID，不含本人、未知发送者或已撤回消息；混选时只取其中符合条件的对方消息。单条/批量入口都交给官方表单，由用户确认和提交。
- 删除或撤回成功前保留内容；成功结果防止在途轮询、刷新和分页重新写回旧消息。已确认的会话置顶、免打扰和删除也不被更早发起的读取覆盖。切账号丢弃旧账号结果，删除会话后不永久屏蔽该对方，后续服务端返回的新会话仍可出现。
- 私信在 `RESUMED` 时每轮完成后等待 5 秒静默同步，离开前台取消。分页到已连续同步的消息或末页，按稳定 ID 去重并保留服务端顺序与历史游标；刚发送的消息不作为连续同步边界。失败不打断内容或草稿，手动刷新使旧轮询失效。

## 字段与写操作边界

- `column_head.avatar_urls` 是含 `url`、`night_url` 的对象数组，不是字符串数组。
- 正文、引用、来源和作者分别使用 `content.target_link`、`content.sub_target_link`、`target_source.target_link`、`head.target_link`；缺失或删除不借用其他链接。
- 删除标记分别为 `content.is_deleted`、`content.is_sub_deleted`、`target_source.is_deleted`。来源图只取未删除的 HTTPS 知乎图片；`has_video` 仅作封面标记，不表示可播放。
- 评论动作须为 `extra_action.data.type=comment`，且 `data.id`、`data.resource_type`、`extra_action.resource_id` 与正文评论锚点一致；删除、折叠或目标不明不提供写操作，缺少 `voting` 不提供喜欢切换。想法反应不借用评论 ID 或状态。
- 邀请奖励说明仅在已确认的 HTML 字段提取可见文字；未知私信接收类型保留降级文案，发送只支持已验证的纯文本。
- 原始抓包和未脱敏响应留在仓库外；凭据、私信正文和用户标识不进入共享资料。

## 验证边界

合成回归使用 `MockEngine` 核对请求方法与载荷、鉴权边界、业务确认后更新、迟到响应与账号隔离，以及静默首屏合并保留历史分页，不使用真实账号或发送远端写请求。会话置顶/免打扰、批量删除和举报表单尚未完成真实服务端验收；合成回归不能证明线上写入效果或官方表单端到端可用性。

## 本机系统通知

四种类型默认关闭，与应用内显示及角标独立。显式开启才申请权限；在「消息 → 通知设置」显示实际宿主、权限和通道状态。

只读已订阅的 `like`、`comment`、`invite` 时间线，不重复请求共享时间线，不在后台标读、回复或喜欢。首次启用或新增类型的第一次成功同步只建静默基线；沿合法同源 `paging.next` 到已知边界或末页。任一页失败或明确返回业务错误，本轮不投递也不推进进度。

订阅、基线和一次性回执仅存本机且排除备份，换号或退出撤销订阅及通知，不随可移植偏好恢复。只保存导航所需 ID，不保存作者或正文，锁屏显示通用提示。点击用不可猜测回执，核对账号和事件后消费一次；失效或跨账号点击不借用当前账号打开。

投递记录先持久化再发布，防止重试重复响铃；二者不是同一事务，进程在其间退出可能漏掉提醒。分类标读成功只撤回请求开始时仍有效的原账号同类回执，不影响等待期间的新提醒；单条点击不将整类标读。

| 宿主 | 检查与点击限制 |
| --- | --- |
| Android | WorkManager 在联网条件下每 15 分钟检查，实际调度受系统限制。Android 13+ 需通知权限。若系统拒绝查询开关或通道，暂停本轮检查并保留订阅和已投递的通知。显式、不可变 PendingIntent 携带回执。 |
| Linux 桌面 | 进程运行时检查；使用支持 actions 的本机 `org.freedesktop.Notifications`，连接为 `unix:path`。点击唤醒原窗口，退出后不能恢复。 |
| macOS 原生 `.app`、iOS | 应用可运行时检查；启动安装 `UNUserNotificationCenter` delegate，点击等待账号和导航就绪。挂起或退出不保证检查，不是 APNs；见 [iOS 宿主](../iosApp/README.md)。 |
| Windows x64 签名安装的可选 MSIX | 进程运行时检查，原生宿主用 WinRT 投递；已投递通知可激活应用并在账号、导航就绪后消费回执，关闭期间不检查新消息。 |
| Windows 普通 MSI | 通过正式 per-user 安装注册通知；未注册的 MSI、直接运行 JVM 或复制应用目录只提供应用内消息。 |
| macOS JVM `.app` | 真实 `.app` 通过便携通知宿主接入；直接运行 JAR 不具备应用标识，不能替代安装。 |
| Web | 仅页面可见时轮询；Service Worker 处理页面已投递通知与点击恢复，不在关页后抓取新消息。 |

系统接受投递不代表用户已看到；勿扰、通道和窗口管理器可能影响显示或聚焦。宿主安装条件、签名、Web Push 范围和待验收项统一见[平台能力与边界](platform-capabilities.md)。
