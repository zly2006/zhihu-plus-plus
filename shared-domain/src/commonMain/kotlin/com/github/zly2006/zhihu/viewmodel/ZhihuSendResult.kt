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

import com.github.zly2006.zhihu.account.BrowserBusinessRequestRejected
import com.github.zly2006.zhihu.account.BrowserMutationUncertain
import com.github.zly2006.zhihu.account.ZhihuIdentityApiException
import com.github.zly2006.zhihu.account.ZhihuLoginRequiredException
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.redactDiagnosticText
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.HttpStatusException
import com.github.zly2006.zhihu.util.raiseForStatus
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.isSuccess
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private fun Url.isSendOrigin() = protocol == URLProtocol.HTTPS &&
    port == 443 &&
    user == null &&
    password == null &&
    (host == "www.zhihu.com" || host == "api.zhihu.com")

private fun String.responseObject(): JsonObject? = try {
    ZhihuJson.json.parseToJsonElement(this) as? JsonObject
} catch (_: SerializationException) {
    null
}

/** 显式拒绝优先于返回的对象编号。正常回执也可能有 message。 */
private fun JsonObject.rejection(): JsonElement? = this["error"]?.takeUnless { it == JsonNull }
    ?: takeIf { it["success"] == JsonPrimitive(false) }
    ?: takeIf { it["name"] == JsonPrimitive("NotActiveException") && (it["message"] as? JsonPrimitive)?.isString == true }

private fun JsonElement.shortReason(): String? = ((this as? JsonObject)?.get("message") as? JsonPrimitive)
    ?.takeIf { it.isString }
    ?.content
    ?.take(1024)
    ?.let(::redactDiagnosticText)
    ?.replace('\n', ' ')
    ?.filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }
    ?.trim()
    ?.takeIf(String::isNotEmpty)

/** 评论和私信的 POST 必须取得服务端对象；HTTP 成功或缺少错误都不能替代回执。 */
internal suspend fun <T> HttpResponse.confirmedSend(serializer: KSerializer<T>): T {
    raiseForStatus()
    if (!status.isSuccess()) throw HttpStatusException(status, request.url, "", request.method)
    if (request.method != HttpMethod.Post || !request.url.isSendOrigin()) throw DisplayFailure { DomainStrings.messageUnconfirmed }
    val root = bodyAsText().responseObject() ?: throw DisplayFailure { DomainStrings.messageUnconfirmed }
    root.rejection()?.let { rejection ->
        val reason = rejection.shortReason()
        throw DisplayFailure { reason ?: DomainStrings.messageSendFailed }
    }
    if ((root["id"] as? JsonPrimitive)?.contentOrNull.isNullOrBlank()) throw DisplayFailure { DomainStrings.messageUnconfirmed }
    return try {
        ZhihuJson.decodeJson(serializer, root)
    } catch (_: SerializationException) {
        throw DisplayFailure { DomainStrings.messageUnconfirmed }
    }
}

internal fun sendFailureText(error: Exception): () -> String = when (error) {
    is HttpStatusException -> {
        val status = error.status.value
        val reason = if (status in 400..499 && error.requestMethod == HttpMethod.Post && error.requestUrl.isSendOrigin()) {
            error.bodyText
                .responseObject()
                ?.rejection()
                ?.shortReason()
        } else {
            null
        }
        if (reason != null) ({ DomainStrings.httpFailed(status, reason) }) else zhihuFetchFailureText(error)
    }

    is DisplayFailure -> {
        error.displayMessage
    }

    is BrowserBusinessRequestRejected, is BrowserMutationUncertain, is ZhihuIdentityApiException, is ZhihuLoginRequiredException -> {
        zhihuFetchFailureText(error)
    }

    else -> {
        DomainStrings::networkFailed
    }
}
