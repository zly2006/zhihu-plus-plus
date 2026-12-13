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

import com.github.zly2006.zhihu.data.ZHIHU_MOBILE_APP_VERSION
import com.github.zly2006.zhihu.data.ZHIHU_MOBILE_APP_ZA
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.http.DEFAULT_PORT
import io.ktor.http.URLProtocol
import io.ktor.http.encodedPath
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

private val NavDestination.commentResourceUrl: String
    get() {
        val path = when (this) {
            is Article -> "${type}s/$id"
            is Pin -> "pins/$id"
            is Question -> "questions/$questionId"
            is SegmentCommentHolder -> "${contentType.removeSuffix("s")}s/$contentId/segment"
            else -> error("Unsupported comment target: ${this::class.simpleName}")
        }
        return "https://www.zhihu.com/api/v4/comment_v5/$path"
    }

internal val NavDestination.submitCommentUrl: String
    get() = "$commentResourceUrl/comment"

val NavDestination.rootCommentUrl: String
    get() = if (this is SegmentCommentHolder) {
        "$commentResourceUrl/root_comment?segment_id=$segmentId&limit=20&offset="
    } else {
        "$commentResourceUrl/root_comment"
    }

private val appCommentListPath = Regex("/api/v4/comment_v5/(?:answers|articles)/[0-9]+/(?:root_comment|segment_comment|segment/root_comment)")

/** 只有已验证的文章/回答列表协议发送 App 能力头，不改变账号、认证方式或 UA。 */
suspend fun ZhihuApiEnvironment.fetchCommentJson(url: String, include: String): JsonObject? = fetchJson(url, include) {
    val target = this.url
    if (target.protocol == URLProtocol.HTTPS &&
        target.host == "www.zhihu.com" &&
        (target.port == DEFAULT_PORT || target.port == URLProtocol.HTTPS.defaultPort) &&
        appCommentListPath.matches(target.encodedPath)
    ) {
        applyCommentAppHeaders()
    }
}

internal fun HttpRequestBuilder.applyCommentAppHeaders() {
    headers["x-app-version"] = ZHIHU_MOBILE_APP_VERSION
    headers["x-app-za"] = ZHIHU_MOBILE_APP_ZA
}

data class CommentImageAttachment(
    val url: String,
    val width: Int,
    val height: Int,
    val isGif: Boolean = false,
)

data class CommentMention(
    val userId: String,
    val name: String,
    val urlToken: String,
)

internal fun NavDestination.buildSubmitCommentBody(
    commentText: String,
    replyToCommentId: String?,
    images: List<CommentImageAttachment> = emptyList(),
    stickers: List<CommentSticker> = emptyList(),
    mentions: List<CommentMention> = emptyList(),
    syncToPin: Boolean = false,
    voiceId: String? = null,
): JsonObject {
    var escapedText = commentText.escapeCommentHtml()
    mentions.forEach { mention ->
        val display = "@${mention.name} ".escapeCommentHtml()
        val mentionHtml = "<a data-hash=\"${mention.userId.escapeCommentHtml()}\" " +
            "href=\"/people/${mention.urlToken.escapeCommentHtml()}\" " +
            "class=\"member_mention\">$display</a>"
        escapedText = escapedText.replaceFirst(display, mentionHtml)
    }
    val contentHtml = buildString {
        if (escapedText.isNotBlank()) append("<p>$escapedText</p>")
        images.forEach { image ->
            val safeUrl = image.url.replace("\"", "&quot;")
            val imageClass = if (image.isGif) "comment_gif" else "comment_img"
            val imageLabel = if (image.isGif) "查看动图" else "查看图片"
            append(
                "<a href=\"$safeUrl\" class=\"$imageClass\" " +
                    "data-width=\"${image.width}\" data-height=\"${image.height}\">$imageLabel</a>",
            )
        }
        stickers.forEach { sticker ->
            append(commentStickerHtml(sticker))
        }
    }
    return buildJsonObject {
        val isSegment = this@buildSubmitCommentBody is SegmentCommentHolder
        put("comment_id", "")
        put("content", contentHtml)
        put("extra_params", "")
        put("has_img", images.isNotEmpty())
        put("reply_comment_id", replyToCommentId.orEmpty())
        put("score", 0)
        if (!isSegment) {
            putJsonArray("selected_settings") {
                if (syncToPin) add(JsonPrimitive("publish_sync_pin"))
            }
            put("unfriendly_check", "strict")
        }
        val stickerType = stickers.lastOrNull()?.let { if (it.isVipSticker) "vip" else "normal" }
        put("sticker_type", stickerType?.let { JsonArray(listOf(JsonPrimitive(it))) } ?: JsonNull)
        put("voice_info", voiceId?.let { id -> buildJsonObject { put("voice_id", id) } } ?: JsonNull)
        if (isSegment) {
            put(
                "segment",
                buildJsonObject {
                    put("segment_id", segmentId)
                    if (segmentId.isEmpty()) {
                        if (segmentContent.length < 5) throw DisplayFailure { DomainStrings.segmentTooShort }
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
                    }
                },
            )
        } else {
            put("segment", JsonNull)
        }
    }
}

private fun String.escapeCommentHtml(): String =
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
