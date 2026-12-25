# 评论发图上传与发布协议

本文档记录从官方知乎 Android 客户端（`com.zhihu.android` `11.20.0`，`versionCode=42010`）反编译取证得到的评论发图完整流程与字段契约，供 Zhihu++ 评论发图功能复用与回归核对。

---

## 1. 评论编辑器配置与发图权限查询

打开评论编辑器时，官方客户端请求评论配置接口以确定发图权限与最大张数：

- 普通评论：`GET https://www.zhihu.com/api/v4/comment_v5/{object_type}/{object_id}/config?reply_comment_id={replyId}`
- 段评：`GET https://www.zhihu.com/api/v4/comment_v5/{object_type}/{object_id}/segment/config?reply_comment_id={replyId}`

对应官方模型 `com.zhihu.android.comment.bean.a` 的关键字段：

```json
{
  "can_reply": true,
  "picture_max_count": 1,
  "permission": {
    "picture": {
      "have": true,
      "is_vip_privilege": false,
      "toast": ""
    }
  }
}
```

- `picture_max_count`：官方默认值为 `1`，客户端夹紧到 `0..9`（`CommentEditorImageDelegate.L(int)`）；为 `0` 时隐藏图片按钮。
- `permission.picture.have`：为 `false` 时禁止选图并优先展示 `permission.picture.toast` 提示。
- Zhihu++ 在拉取配置失败或字段缺失时安全降级为：允许发图、最大张数 `1`。

---

## 2. 图片三步上传流程（复用 `ZhihuImageUpload.kt`）

官方评论媒体容器 `MediaContentView` 通过 `ZHUploadImageHelper.createUploadPipelineBuilder().j(UploadSource.Comment)` 上传图片，其中 `UploadSource.Comment.toString()` 为 `"comment"`，调用 `ImageService` 与阿里云 OSS 网关，与文章/想法发图共用同一套三步协议：

### Step 1：申请上传凭证（支持秒传）

- 接口：`POST https://api.zhihu.com/images`
- 请求体（`application/json`）：

```json
{
  "image_hash": "<图片字节流小写 MD5 十六进制>",
  "source": "comment"
}
```

- 关键响应字段：
  - `upload_file.image_id`：图片任务 ID
  - `upload_file.state`：`1` 表示服务端已存在（秒传，跳过 OSS 上传直接进 Step 3）；`2` 表示需要上传至 OSS
  - `upload_token`：`access_id`、`access_key`、`access_token`（STS 临时凭证，仅 `state == 2` 时必需）

### Step 2：直传 OSS 并上报上传完成（仅 `state == 2`）

- Bucket / 对象键：`zhihu-pics` / `v2-{image_hash}`，域名 `https://zhihu-pics-upload.zhimg.com/v2-{image_hash}`
- 签名方式：阿里云 OSS v1 HMAC-SHA1（签名头包含 `x-oss-date`、`x-oss-security-token`、`x-oss-user-agent`）
  - **静态图（PNG / JPEG / WebP）**：单次 `PUT https://zhihu-pics-upload.zhimg.com/v2-{image_hash}`
  - **动图（GIF）**：按 1 MiB 分片走 OSS Multipart Upload（`POST ?uploads` → `PUT ?partNumber=N&uploadId=...` → `POST ?uploadId=...`）
- 上传完毕后通知知乎：
  - `PUT https://api.zhihu.com/images/{image_id}/uploading_status`
  - 请求体：`{"upload_result":"success"}`

### Step 3：轮询处理状态获取最终地址

- 接口：`GET https://api.zhihu.com/images/{image_id}`（每 2 秒轮询，最多 10 次直至 `status == "success"`）
- 返回：`src` / `original_src` / `watermark_src`（无扩展名时按 MIME 补齐 `.jpg`/`.png`/`.gif`/`.webp`）。

---

## 3. 评论提交接口与图片标签格式

- 普通评论：`POST https://www.zhihu.com/api/v4/comment_v5/{object_type}/{object_id}/comment`
- 段评：`POST https://www.zhihu.com/api/v4/comment_v5/{object_type}/{object_id}/segment/comment`
- 请求体模型对应官方 `com.zhihu.android.comment.bean.l`，编码逻辑位于 `com.zhihu.android.comment_for_v7.u0` 与 `k.s()`：

```json
{
  "content": "<p>正文文字</p><a href=\"https://picx.zhimg.com/v2-xxx.jpg\" class=\"comment_img\" data-width=\"1080\" data-height=\"1440\">查看图片</a>",
  "has_img": true,
  "reply_comment_id": "可选，回复目标评论 ID",
  "selected_settings": ["publish_sync_pin"]
}
```

### 字段与 HTML 编码细节

1. **图片 `<a>` 标签格式**（来自 `u0.b()` 及字符串资源 `text_comment_inline_image` / `text_comment_inline_gif`）：
   - 静态图：`<a href="{url}" class="comment_img" data-width="{width}" data-height="{height}">查看图片</a>`
   - 动图（GIF）：`<a href="{url}" class="comment_gif" data-width="{width}" data-height="{height}">查看动图</a>`
2. **纯发图（无正文）**：官方允许正文为空但附带图片；此时 `content` 仅包含图片 `<a>` 标签（不含空文字）。
3. **`has_img` 布尔字段**：附带图片时设为 `true`；纯文本评论可省略以保持既有协议兼容。
4. **多图拼接**：按附件顺序依次追加图片 `<a>` 标签；展示端解析 `a.comment_img, a.comment_gif, a.comment_sticker` 全量元素，同时从文本流中剥离这些标签避免显示多余的“查看图片”文字。
5. **马甲号隔离**：图片上传走当前已登录会话（产出公共 CDN 地址），实际发评论仍通过 `ZhihuAccountStore.withCommentIdentity(...)` 在临时隔离会话内完成切换、提交与切回。
