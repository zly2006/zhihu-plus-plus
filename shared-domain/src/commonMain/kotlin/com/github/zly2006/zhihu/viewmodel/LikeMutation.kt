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

package com.github.zly2006.zhihu.viewmodel

import com.github.zly2006.zhihu.account.ZhihuLoginRequiredException
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.HttpStatusException
import com.github.zly2006.zhihu.util.raiseForStatus
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonArray

@Serializable
private data class PinLikeReceipt(
    val likedCount: Int? = null,
)

/** 复用想法详情的赞接口；无服务端计数时由调用方在成功后更新已有计数。 */
suspend fun ZhihuApiEnvironment.setPinLiked(pin: Pin, liked: Boolean): Int? {
    require(pin.id > 0)
    return setLike("https://www.zhihu.com/api/v4/pins/${pin.id}/voters/up", liked, requireBody = true)
}

/** 投票允许空的成功响应；登录跳转、非预期正文和业务拒绝都不能让选项变成已投。 */
suspend fun ZhihuApiEnvironment.voteOnPinPoll(pollId: String, optionId: String) {
    if (!isLoggedIn) throw ZhihuLoginRequiredException()
    val url = "https://www.zhihu.com/api/v4/polls/$pollId"
    val response = post(url) {
        contentType(ContentType.Application.Json)
        setBody(buildJsonObject { putJsonArray("options") { add(optionId) } }.toString())
    }
    response.confirmedReaction(url, HttpMethod.Post, requireBody = false, rejected = ContentStrings::voteFailed)
}

/** 评论沿用普通评论的 POST/DELETE；成功状态确认动作，不假定返回评论对象或计数。 */
suspend fun ZhihuApiEnvironment.setCommentLiked(commentId: String, liked: Boolean) {
    require(commentId.matches(Regex("[A-Za-z0-9_-]+")))
    setLike("https://www.zhihu.com/api/v4/comments/$commentId/like", liked, requireBody = false)
}

private suspend fun ZhihuApiEnvironment.setLike(url: String, liked: Boolean, requireBody: Boolean): Int? {
    val owner = accountClient
    if (!owner.load().login) throw ZhihuLoginRequiredException()
    val client = httpClient()
    val method = if (liked) HttpMethod.Post else HttpMethod.Delete
    val response = request(url, method) {
        if (!owner.isCurrent || accountClient !== owner || httpClient() !== client) throw CancellationException("点赞期间账号已切换")
    }
    currentCoroutineContext().ensureActive()
    if (!owner.isCurrent || accountClient !== owner || httpClient() !== client) throw CancellationException("点赞期间账号已切换")
    val count = response.confirmedLike(url, method, requireBody)
    if (!owner.isCurrent || accountClient !== owner || httpClient() !== client) throw CancellationException("点赞期间账号已切换")
    return count
}

internal suspend fun HttpResponse.confirmedLike(url: String, method: HttpMethod, requireBody: Boolean): Int? {
    val json = confirmedReaction(url, method, requireBody, ContentStrings::likeFailedRetry) ?: return null
    return if (requireBody) ZhihuJson.decodeJson<PinLikeReceipt>(json).likedCount?.takeIf { it >= 0 } else null
}

internal suspend fun HttpResponse.confirmedReaction(
    url: String,
    method: HttpMethod,
    requireBody: Boolean,
    rejected: () -> String,
): JsonObject? {
    raiseForStatus()
    if (!status.isSuccess()) throw HttpStatusException(status, request.url, "", request.method)
    if (request.url != Url(url) || request.method != method) throw DisplayFailure { DomainStrings.invalidResponse }
    val body = bodyAsText()
    currentCoroutineContext().ensureActive()
    if (body.isBlank() && !requireBody) return null
    val json = ZhihuJson.json.parseToJsonElement(body) as? JsonObject ?: throw DisplayFailure { DomainStrings.invalidResponse }
    if ((json["error"] != null && json["error"] != JsonNull) ||
        json["success"] == JsonPrimitive(false) ||
        json["name"] == JsonPrimitive("NotActiveException")
    ) {
        throw DisplayFailure(rejected)
    }
    return json
}
