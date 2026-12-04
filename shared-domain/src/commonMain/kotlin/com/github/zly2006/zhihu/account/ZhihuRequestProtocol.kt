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

package com.github.zly2006.zhihu.account

import com.github.zly2006.zhihu.data.HttpFailureRecord
import com.github.zly2006.zhihu.data.installZhihuCommonClientConfig
import com.github.zly2006.zhihu.util.ZHIHU_API_ZSE93
import com.github.zly2006.zhihu.util.ZHIHU_WEB_ZSE93
import com.github.zly2006.zhihu.util.isZhihuApiHost
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.api.SendingRequest
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.request.HttpRequest
import io.ktor.http.DEFAULT_PORT
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.util.AttributeKey

enum class ZhihuRequestProfile { Web, Mobile }

internal val requestCookiesKey = AttributeKey<Map<String, String>>("ZhihuSignedRequestCookies")
private val skipApiBearerKey = AttributeKey<Unit>("ZhihuSkipApiBearer")

internal fun createZhihuApiRequestBoundary(
    allowAuthorization: Boolean = true,
    currentAccessToken: (() -> String?)? = null,
) = createClientPlugin("ZhihuApiRequestBoundary", {}) {
    on(SendingRequest) { request, content ->
        val url = request.url
        val headers = request.headers
        val api = url.isZhihuApiHost &&
            url.protocol == URLProtocol.HTTPS &&
            (url.port == DEFAULT_PORT || url.port == URLProtocol.HTTPS.defaultPort) &&
            url.user == null &&
            url.password == null
        require(!content.headers.contains(HttpHeaders.Authorization) && (!api || !content.headers.contains("x-zse-93"))) {
            "Authorization and API version must be set on the request, not its body"
        }
        if (api) {
            if (request.attributes.contains(skipApiBearerKey) && headers["x-zse-93"] == ZHIHU_WEB_ZSE93) {
                headers.remove("x-zse-96")
            }
            headers["x-zse-93"] = ZHIHU_API_ZSE93
        } else if (headers.getAll("x-zse-93")?.contains(ZHIHU_API_ZSE93) == true) {
            headers.remove("x-zse-93")
            headers.remove("x-zse-96")
        }
        val imageApi = api &&
            url.pathSegments
                .firstOrNull { it.isNotEmpty() }
                ?.substringBefore('/')
                ?.equals("images", ignoreCase = true) == true
        if (!api || imageApi || !allowAuthorization) {
            // 经不可信或无凭据路径的重定向链不能再获得当前账号的 Bearer。
            request.attributes.put(skipApiBearerKey, Unit)
            if (!allowAuthorization ||
                headers.getAll(HttpHeaders.Authorization).orEmpty().any {
                    val scheme = it.trimStart().takeWhile { char -> !char.isWhitespace() }
                    scheme.equals("bearer", ignoreCase = true) || scheme.equals("oauth", ignoreCase = true)
                }
            ) {
                headers.remove(HttpHeaders.Authorization)
            }
        } else if (currentAccessToken != null && !request.attributes.contains(skipApiBearerKey)) {
            val token = currentAccessToken()
            if (!headers.contains(HttpHeaders.Authorization) && !token.isNullOrBlank() && token.none { it.isWhitespace() || it.isISOControl() }) {
                headers[HttpHeaders.Authorization] = "Bearer $token"
            }
        }
    }
}

// 登录、续期和候选身份各自提供显式授权，不借用活动账号凭据。
internal val zhihuApiRequestBoundary = createZhihuApiRequestBoundary()
internal val privacyApiRequestBoundary = createZhihuApiRequestBoundary(allowAuthorization = false)

fun createAccountHttpClient(
    cookies: MutableMap<String, String>,
    userAgent: String,
    engine: HttpClientEngine,
    onFailure: suspend (HttpFailureRecord, HttpRequest) -> Unit = { _, _ -> },
): HttpClient = HttpClient(engine) {
    installZhihuCommonClientConfig(cookies, userAgent, onFailure = onFailure)
    install(zhihuApiRequestBoundary)
}
