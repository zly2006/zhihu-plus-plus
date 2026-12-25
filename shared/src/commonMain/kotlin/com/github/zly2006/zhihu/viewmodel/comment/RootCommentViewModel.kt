/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.viewmodel.comment

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.editor.UploadedZhihuImage
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.util.Log
import com.github.zly2006.zhihu.util.jsonObject
import com.github.zly2006.zhihu.viewmodel.CommentItem
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class RootCommentViewModel(
    content: NavDestination,
    private val initialCommentId: String? = null,
) : BaseCommentViewModel(content) {
    private var initialCommentLoaded = false
    var initialChildComment by mutableStateOf<DataHolder.Comment?>(null)
        private set

    internal data class ResolvedCommentAnchor(
        val target: DataHolder.Comment,
        val root: DataHolder.Comment,
    )

    companion object {
        val NavDestination.submitCommentUrl: String
            get() = when (this) {
                is Article -> {
                    when (type) {
                        ArticleType.Answer -> "https://www.zhihu.com/api/v4/comment_v5/answers/$id/comment"
                        ArticleType.Article -> "https://www.zhihu.com/api/v4/comment_v5/articles/$id/comment"
                    }
                }

                is Pin -> {
                    "https://www.zhihu.com/api/v4/comment_v5/pins/$id/comment"
                }

                is Question -> {
                    "https://www.zhihu.com/api/v4/comment_v5/questions/$questionId/comment"
                }

                is SegmentCommentHolder -> {
                    "https://www.zhihu.com/api/v4/comment_v5/${normalizedContentType}s/$contentId/segment/comment"
                }

                else -> ""
            }

        val NavDestination.rootCommentUrl: String
            get() = when (this) {
                is Article -> {
                    when (type) {
                        ArticleType.Answer -> "https://www.zhihu.com/api/v4/comment_v5/answers/$id/root_comment"
                        ArticleType.Article -> "https://www.zhihu.com/api/v4/comment_v5/articles/$id/root_comment"
                    }
                }

                is Pin -> {
                    "https://www.zhihu.com/api/v4/comment_v5/pins/$id/root_comment"
                }

                is Question -> {
                    "https://www.zhihu.com/api/v4/comment_v5/questions/$questionId/root_comment"
                }

                is SegmentCommentHolder -> {
                    "https://www.zhihu.com/api/v4/comment_v5/${normalizedContentType}s/$contentId/segment/root_comment?segment_id=$segmentId&limit=20&offset="
                }

                else -> ""
            }

        val NavDestination.commentEditorConfigUrl: String
            get() = when (this) {
                is Article -> {
                    when (type) {
                        ArticleType.Answer -> "https://www.zhihu.com/api/v4/comment_v5/answers/$id/config"
                        ArticleType.Article -> "https://www.zhihu.com/api/v4/comment_v5/articles/$id/config"
                    }
                }

                is Pin -> {
                    "https://www.zhihu.com/api/v4/comment_v5/pins/$id/config"
                }

                is Question -> {
                    "https://www.zhihu.com/api/v4/comment_v5/questions/$questionId/config"
                }

                is SegmentCommentHolder -> {
                    "https://www.zhihu.com/api/v4/comment_v5/${normalizedContentType}s/$contentId/segment/config"
                }

                is CommentHolder -> {
                    val base = article.commentEditorConfigUrl
                    if (base.isBlank()) {
                        ""
                    } else if (commentId.all(Char::isDigit) && commentId.isNotEmpty()) {
                        "$base?reply_comment_id=$commentId"
                    } else {
                        base
                    }
                }

                else -> ""
            }

        private val SegmentCommentHolder.normalizedContentType: String
            get() = contentType.removeSuffix("s")
    }

    override val initialUrl: String
        get() {
            val baseUrl = article.rootCommentUrl
            // 添加排序参数
            val orderParam = when (sortOrder) {
                CommentSortOrder.SCORE -> "score"
                CommentSortOrder.TIME -> "ts"
            }
            val separator = if ('?' in baseUrl) "&" else "?"
            return "$baseUrl${separator}order_by=$orderParam"
        }

    override suspend fun fetchFeeds(environment: PaginationEnvironment) {
        if (!initialCommentLoaded && initialCommentId != null) {
            initialCommentLoaded = true
            try {
                // 根评论列表接口会忽略通知 deep link 的 anchor_comment_id，只能先通过详情解析根评论并置于列表顶部。
                // https://github.com/zly2006/zhihu-plus-plus/issues/569
                val resolvedAnchor = resolveCommentAnchor(initialCommentId, environment)
                initialChildComment = resolvedAnchor.target.takeIf { it.id != resolvedAnchor.root.id }
                processResponse(
                    environment = environment,
                    data = listOf(resolvedAnchor.root),
                    rawData = JsonArray(emptyList()),
                )
            } catch (error: Exception) {
                if (error is kotlin.coroutines.cancellation.CancellationException) throw error
                Log.e("RootCommentViewModel", "Failed to resolve comment anchor", error)
            }
        }
        super.fetchFeeds(environment)
    }

    internal suspend fun resolveCommentAnchor(
        commentId: String,
        environment: ZhihuApiEnvironment,
    ): ResolvedCommentAnchor {
        val target = environment
            .fetchJson(
                "https://www.zhihu.com/api/v4/comment_v5/comment/$commentId",
                "",
            )?.let { ZhihuJson.decodeJson<DataHolder.Comment>(it) }
            ?: error("Comment $commentId was not found")
        val rootCommentId = target.replyRootCommentId
            ?.takeIf { it.isNotBlank() && it != target.id }
            ?: return ResolvedCommentAnchor(target = target, root = target)
        val root = environment
            .fetchJson(
                "https://www.zhihu.com/api/v4/comment_v5/comment/$rootCommentId",
                "",
            )?.let { ZhihuJson.decodeJson<DataHolder.Comment>(it) }
            ?: error("Root comment $rootCommentId was not found")
        return ResolvedCommentAnchor(target = target, root = root)
    }

    override fun createCommentItem(comment: DataHolder.Comment, article: NavDestination): CommentItem {
        val clickTarget = CommentHolder(comment.id, article)

        val commentItem = CommentItem(comment, clickTarget)
        commentsMap[comment.id] = commentItem
        return commentItem
    }

    override suspend fun submitComment(
        content: NavDestination,
        commentText: String,
        environment: ZhihuApiEnvironment,
        replyToCommentId: String?,
        syncToPin: Boolean,
        images: List<UploadedZhihuImage>,
    ): Boolean {
        if (commentText.isBlank() && images.isEmpty()) return false

        try {
            val requestBody = content.buildSubmitCommentBody(
                commentText = commentText,
                replyToCommentId = replyToCommentId,
                syncToPin = syncToPin,
                images = images,
            )

            val response = environment.post(content.submitCommentUrl) {
                contentType(ContentType.Application.Json)
                setBody(requestBody)
            }

            if (response.status.isSuccess()) {
                // 评论成功后，把它添加到第一个。
                val model = ZhihuJson.decodeJson<DataHolder.Comment>(response.jsonObject())
                allData.add(0, model)
                return true
            } else {
                errorMessage = "评论发送失败: ${response.status}"
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            errorMessage = "评论发送异常: ${e.message}"
        }
        return false
    }
}

internal fun NavDestination.buildSubmitCommentBody(
    commentText: String,
    replyToCommentId: String?,
    syncToPin: Boolean = false,
    images: List<UploadedZhihuImage> = emptyList(),
): JsonObject {
    val textHtml = commentText
        .takeIf { it.isNotBlank() }
        ?.let { "<p>${it.escapeCommentHtml()}</p>" }
        .orEmpty()
    val imagesHtml = images.joinToString(separator = "") { it.toCommentImageHtml() }
    val effectiveReplyId = replyToCommentId ?: (this as? CommentHolder)?.commentId
    val rootTarget = (this as? CommentHolder)?.article ?: this
    return buildJsonObject {
        put("content", textHtml + imagesHtml)
        if (images.isNotEmpty()) {
            put("has_img", true)
        }
        effectiveReplyId?.let { put("reply_comment_id", it) }
        if (this@buildSubmitCommentBody is SegmentCommentHolder) {
            // `unfriendly_check` 和 `selected_settings` 均为可选字段，发布段评时无需提交。
            put(
                "segment",
                buildJsonObject {
                    put("content", segmentContent)
                    put(
                        "position",
                        buildJsonObject {
                            put(
                                "start",
                                buildJsonObject {
                                    put("offset", startOffset)
                                    put("paragraph_id", paragraphId)
                                },
                            )
                            put(
                                "end",
                                buildJsonObject {
                                    put("offset", endOffset)
                                    put("paragraph_id", paragraphId)
                                },
                            )
                        },
                    )
                },
            )
        } else if (syncToPin && rootTarget !is SegmentCommentHolder) {
            put(
                "selected_settings",
                buildJsonArray {
                    add(JsonPrimitive("publish_sync_pin"))
                },
            )
        }
    }
}

internal fun UploadedZhihuImage.toCommentImageHtml(): String {
    val cssClass = if (isGif) "comment_gif" else "comment_img"
    val label = if (isGif) "查看动图" else "查看图片"
    val safeUrl = url.escapeCommentHtml()
    return """<a href="$safeUrl" class="$cssClass" data-width="$rawWidth" data-height="$rawHeight">$label</a>"""
}

internal fun String.escapeCommentHtml(): String =
    buildString(length) {
        for (char in this@escapeCommentHtml) {
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(char)
            }
        }
    }
