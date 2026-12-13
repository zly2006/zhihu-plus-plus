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

package com.github.zly2006.zhihu.data

import com.github.zly2006.zhihu.account.AccountSessionLock
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import kotlinx.serialization.Serializable

fun Map<String, String>.toCookieHeaderString(): String =
    entries
        .asSequence()
        .mapNotNull { (name, value) ->
            value.takeIf { it.isNotBlank() }?.let { "$name=$it" }
        }.joinToString("; ")

class ZhihuCookieStorage(
    private val cookies: MutableMap<String, String>,
    private val onCookieChanged: () -> Unit = {},
    private val lock: AccountSessionLock = AccountSessionLock(),
) : CookiesStorage {
    override suspend fun addCookie(requestUrl: Url, cookie: Cookie) = lock.withLock {
        /** 空 z_c0 不能覆盖已保存的登录态；[来源](https://github.com/zly2006/zhihu-plus-plus/issues/25#issuecomment-3311926550)。 */
        if (cookie.name == "z_c0" && cookie.value.isBlank()) {
            return@withLock
        }
        if (isZhihuHost(requestUrl.host) && isZhihuHost(cookie.domain ?: requestUrl.host)) {
            val previous = cookies[cookie.name]
            if (previous == cookie.value) return@withLock
            cookies[cookie.name] = cookie.value
            try {
                onCookieChanged()
            } catch (error: Throwable) {
                if (previous == null) cookies.remove(cookie.name) else cookies[cookie.name] = previous
                throw error
            }
        }
    }

    // 同一个客户端也会请求更新服务器、WebDAV、图片上传等第三方地址，登录 Cookie 只能发给知乎。
    override suspend fun get(requestUrl: Url): List<Cookie> = lock.withLock {
        if (!isZhihuHost(requestUrl.host)) return@withLock emptyList()
        cookies.map {
            // Cookie domain 必须匹配请求 host，才能覆盖 www 与 api 子域。
            Cookie(
                name = it.key,
                value = it.value,
                encoding = CookieEncoding.RAW,
                domain = requestUrl.host,
                path = "/",
            )
        }
    }

    private fun isZhihuHost(host: String): Boolean = host.trimStart('.').let { it == "zhihu.com" || it.endsWith(".zhihu.com") }

    override fun close() = Unit
}

@Serializable
data class ZhihuPaging(
    val page: Int = -1,
    val isEnd: Boolean = false,
    val isStart: Boolean = false,
    val previous: String? = null,
    val totals: Int = 0,
    val next: String,
    val prev: String? = null,
)

@Serializable
data class ZhihuVotersResponse(
    val paging: ZhihuPaging,
    val data: List<DataHolder.Author> = emptyList(),
)

const val ZHIHU_MOBILE_API_VERSION = "3.1.8"
const val ZHIHU_MOBILE_APP_VERSION = "11.12.0"
const val ZHIHU_MOBILE_APP_ZA = "OS=Android&Release=15&VersionName=11.12.0&VersionCode=41208&Product=com.zhihu.android&DeviceType=AndroidPhone"

internal val ZHIHU_MOBILE_HEADERS = mapOf(
    "x-api-version" to ZHIHU_MOBILE_API_VERSION,
    "x-app-version" to ZHIHU_MOBILE_APP_VERSION,
    "x-app-za" to ZHIHU_MOBILE_APP_ZA,
)

const val ZHIHU_ANDROID_USER_AGENT = "com.zhihu.android/Futureve/$ZHIHU_MOBILE_APP_VERSION Mozilla/5.0 (Linux; Android 15; Pixel 8 " +
    "Build/AP2A.240905.003; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/128.0.0.0 Mobile Safari/537.36"

/** 为需要 App 环境的单个请求统一注入固定 App 请求头与 UA，避免业务页面各自硬编码。 */
fun HttpRequestBuilder.applyZhihuMobileHeaders(includeUserAgent: Boolean = true) {
    if (includeUserAgent) headers[HttpHeaders.UserAgent] = ZHIHU_ANDROID_USER_AGENT
    ZHIHU_MOBILE_HEADERS.forEach { (name, value) -> headers[name] = value }
}

fun HttpClientConfig<*>.installZhihuMobileClientProfile() {
    install(UserAgent) { agent = ZHIHU_ANDROID_USER_AGENT }
    defaultRequest {
        ZHIHU_MOBILE_HEADERS.forEach { (name, value) ->
            if (!headers.contains(name)) headers.append(name, value)
        }
    }
}
