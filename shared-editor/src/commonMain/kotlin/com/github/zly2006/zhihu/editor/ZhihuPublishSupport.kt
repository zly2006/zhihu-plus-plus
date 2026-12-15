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

package com.github.zly2006.zhihu.editor

import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.CoreStrings
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.confirmedZhihuJson
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpMethod
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.uuid.Uuid

internal const val CONTENT_PUBLISH_URL = "https://www.zhihu.com/api/v4/content/publish"

/** 回答和想法的 data.result 是嵌套的 JSON 字符串。仅在发布成功且取得有效内容 id 后清理本机草稿。 */
internal suspend fun HttpResponse.publishedContentId(): Long {
    val json = confirmedZhihuJson(CONTENT_PUBLISH_URL, HttpMethod.Post, ContentStrings::publishFailed)
        ?: error(ContentStrings.publishResultMissing)
    val response = ZhihuJson.decodeJson<DataHolder.ContentPublishResponse>(json)
    if (response.message != "success") {
        // 发布结果可能回显正文，错误弹窗只接收可公开的错误码和本地提示。
        val code = response.code
        throw DisplayFailure {
            when (code) {
                103003 -> ContentStrings.alreadyAnswered
                null -> DomainStrings.invalidResponse
                else -> CoreStrings.httpErrorCode(code)
            }
        }
    }
    val resultText = response.data?.result ?: error(ContentStrings.publishResultMissing)
    val result = runCatching {
        ZhihuJson.decodeJson(DataHolder.PublishResult.serializer(), ZhihuJson.json.parseToJsonElement(resultText))
    }.getOrNull()
    return (result?.publish?.id ?: result?.id)?.toLongOrNull()?.takeIf { it > 0 }
        ?: error(ContentStrings.publishIdMissing)
}

@Serializable
data class PublishTrace(
    val traceId: String,
)

@Serializable
data class PublishCommentsPermission(
    @SerialName("comment_permission")
    val commentPermission: String = "all",
)

fun newPublishTraceId(): String =
    "${Clock.System.now().toEpochMilliseconds()},${Uuid.random()}"
