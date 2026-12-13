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

import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.account.ZhihuLoginRequiredException
import com.github.zly2006.zhihu.account.ZhihuRequestProfile
import com.github.zly2006.zhihu.data.ContentDetailCache
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.HttpFailureKind
import com.github.zly2006.zhihu.data.HttpFailureRecord
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.classifyHttpFailure
import com.github.zly2006.zhihu.data.fetchZhihuContentDetail
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.HttpStatusException
import com.github.zly2006.zhihu.util.raiseForStatus
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val browserGuestPinUrl = Regex("https://api[.]zhihu[.]com/v2/pins/[1-9][0-9]{0,18}")

interface ZhihuApiEnvironment {
    val accountClient: ZhihuAccountClient

    /** 页面能力开关，与是否携带登录 Cookie 无关。 */
    val allowGuestAccess: Boolean
        get() = false

    val isLoggedIn: Boolean
        get() = accountClient.load().login

    fun httpClient(profile: ZhihuRequestProfile = ZhihuRequestProfile.Web): HttpClient =
        accountClient.httpClient(profile, useCookies = isLoggedIn)

    fun authenticatedCookies(): Map<String, String> = accountClient
        .load()
        .takeIf { it.login }
        ?.cookies
        .orEmpty()

    suspend fun request(url: String, method: HttpMethod = HttpMethod.Get, profile: ZhihuRequestProfile = ZhihuRequestProfile.Web, block: suspend HttpRequestBuilder.() -> Unit = {}): HttpResponse {
        val owner = accountClient
        val authenticated = owner.load().login
        if (!authenticated) {
            val guestProfileAllowed = profile != ZhihuRequestProfile.Mobile ||
                (owner.accountStore.isBrowserPlatform && method == HttpMethod.Get && browserGuestPinUrl.matches(url))
            if (!allowGuestAccess || !guestProfileAllowed) throw ZhihuLoginRequiredException()
        }
        return owner.request(url, method, profile, useCookies = authenticated, block = block)
    }

    suspend fun get(url: String, profile: ZhihuRequestProfile = ZhihuRequestProfile.Web, block: suspend HttpRequestBuilder.() -> Unit = {}): HttpResponse = request(url, HttpMethod.Get, profile, block)

    suspend fun post(url: String, profile: ZhihuRequestProfile = ZhihuRequestProfile.Web, block: suspend HttpRequestBuilder.() -> Unit = {}): HttpResponse = request(url, HttpMethod.Post, profile, block)

    suspend fun put(url: String, profile: ZhihuRequestProfile = ZhihuRequestProfile.Web, block: suspend HttpRequestBuilder.() -> Unit = {}): HttpResponse = request(url, HttpMethod.Put, profile, block)

    suspend fun patch(url: String, profile: ZhihuRequestProfile = ZhihuRequestProfile.Web, block: suspend HttpRequestBuilder.() -> Unit = {}): HttpResponse = request(url, HttpMethod.Patch, profile, block)

    suspend fun delete(url: String, profile: ZhihuRequestProfile = ZhihuRequestProfile.Web, block: suspend HttpRequestBuilder.() -> Unit = {}): HttpResponse = request(url, HttpMethod.Delete, profile, block)

    suspend fun fetchJson(url: String, include: String, asGuest: Boolean = false, configure: HttpRequestBuilder.() -> Unit = {}): JsonObject? {
        val loggedIn = !asGuest && isLoggedIn
        val prepare: suspend HttpRequestBuilder.() -> Unit = {
            url {
                protocol = URLProtocol.HTTPS
                if (include.isNotEmpty() && "include" !in parameters) parameters["include"] = include
            }
            configure()
        }
        val response = if (asGuest) {
            if (!allowGuestAccess) throw ZhihuLoginRequiredException()
            accountClient.request(url, useCookies = false, block = prepare)
        } else {
            get(url, block = prepare)
        }
        return response.readValidatedJson(loggedIn)
    }

    suspend fun handleFetchFailure(
        tag: String?,
        error: Exception,
    )

    fun logDecodeFailure(
        tag: String?,
        item: JsonElement,
        error: Exception,
    ) {
        AppLog.e(tag ?: "PaginationViewModel", decodeFailureSummary(item, error))
    }
}

suspend fun ZhihuApiEnvironment.fetchContentDetail(destination: NavDestination): DataHolder.Content? =
    runCatching {
        fetchZhihuContentDetail(destination) { url, include ->
            fetchJson(url, include)
        }
    }.getOrElse { error ->
        if (error is CancellationException) throw error
        AppLog.e("ZhihuApiEnvironment", "Failed to fetch content detail for $destination", error)
        null
    }

suspend fun ZhihuApiEnvironment.getOrFetchContentDetail(destination: NavDestination): DataHolder.Content? =
    runCatching {
        val account = accountClient
        account.withCurrentOwnerOperation {
            val transport = httpClient()
            ContentDetailCache
                .getOrFetch(transport, destination) { target ->
                    fetchZhihuContentDetail(target) { url, include -> fetchJson(url, include) }
                }.also {
                    if (!account.isCurrent || accountClient !== account || httpClient() !== transport) {
                        throw CancellationException("加载期间账户已切换")
                    }
                }
        }
    }.getOrElse { error ->
        if (error is CancellationException) throw error
        AppLog.e("ZhihuApiEnvironment", "Failed to fetch content detail for $destination", error)
        null
    }

suspend fun ContentLoadEnvironment.addReadHistory(
    contentToken: String,
    contentTypeName: String,
) {
    if (!historyRecordingEnabled || authenticatedCookies()["d_c0"] == null) return
    try {
        post("https://www.zhihu.com/api/v4/read_history/add") {
            contentType(ContentType.Application.Json)
            setBody(
                buildJsonObject {
                    put("content_token", contentToken)
                    put("content_type", contentTypeName)
                }.toString(),
            )
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        AppLog.w("ReadHistory", "远端浏览记录保存失败：${error::class.simpleName}")
    }
}

internal suspend fun HttpResponse.readValidatedJson(loggedIn: Boolean?): JsonObject? {
    raiseForStatus()
    if (status == HttpStatusCode.NoContent) return null
    val body = bodyAsText()
    return withContext(Dispatchers.Default) {
        val parsed = try {
            ZhihuJson.json.parseToJsonElement(body)
        } catch (_: SerializationException) {
            null
        }
        // 即使响应不是 JSON，也要先识别原有 HTML/跳转错误，再报告列表格式错误。
        val failure = classifyHttpFailure(
            HttpFailureRecord(
                id = "display",
                timestampMillis = 0,
                method = request.method.value,
                url = request.url.toString(),
                status = status.value,
                headers = emptyMap(),
                loggedIn = loggedIn,
                authenticatedRequest = false,
                kind = HttpFailureKind.FORBIDDEN,
            ),
            headers[HttpHeaders.Location],
            body,
            parsed,
        )
        if (failure.kind != HttpFailureKind.FORBIDDEN) {
            throw HttpStatusException(status, request.url, body, request.method)
        }
        val code = status.value
        when (parsed) {
            is JsonObject -> parsed
            null -> throw PageFormatException { DomainStrings.invalidJsonHttp(code) }
            else -> throw PageFormatException { DomainStrings.notJsonObjectHttp(code) }
        }
    }
}
