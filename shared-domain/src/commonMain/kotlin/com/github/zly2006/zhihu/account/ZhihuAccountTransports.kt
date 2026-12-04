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

import com.github.zly2006.zhihu.data.ContentDetailCache
import com.github.zly2006.zhihu.data.HttpFailureRecord
import com.github.zly2006.zhihu.data.installZhihuCommonClientConfig
import com.github.zly2006.zhihu.data.installZhihuMobileClientProfile
import com.github.zly2006.zhihu.data.isZhihuRequestHost
import com.github.zly2006.zhihu.data.toCookieHeaderString
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.ZHIHU_API_ZSE93
import com.github.zly2006.zhihu.util.ZHIHU_WEB_ZSE93
import com.github.zly2006.zhihu.util.ZhihuFetchSignature
import com.github.zly2006.zhihu.util.isZhihuApiHost
import com.github.zly2006.zhihu.util.isZhihuLoginRiskControl
import com.github.zly2006.zhihu.util.raiseForStatus
import com.github.zly2006.zhihu.util.signZhihuFetchRequest
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.api.SendingRequest
import io.ktor.client.plugins.api.SetupRequest
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.HttpRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.statement.request
import io.ktor.http.Cookie
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job

/** 只持有本客户端的传输与 Cookie 工作集；共享引擎由 store 负责关闭。 */
internal class ZhihuAccountTransports(
    private val owner: ZhihuAccountClient,
    engine: HttpClientEngine,
    initialSession: ZhihuAccountSession,
) : AutoCloseable {
    private val sessionLock = owner.sessionLock
    private val userAgent = initialSession.userAgent
    private val cookies = initialSession.cookies.toMutableMap()
    private val onCookieChanged: () -> Unit = {
        owner.saveResponseCookies(cookies)
    }

    private val requestFailureObserver: suspend (HttpFailureRecord, HttpRequest) -> Unit = { record, request ->
        owner.reportHttpFailure(record, request.attributes.getOrNull(requestIdentityKey) ?: ZhihuRequestIdentity.Unauthenticated)
    }

    /** 在 Cookie、签名和 Bearer 最终确定后捕获身份；匿名、显式其他身份和不可信目标不能使活动会话过期。 */
    private val requestIdentitySnapshot = createClientPlugin("ZhihuRequestIdentitySnapshot", { }) {
        on(SendingRequest) { request, _ ->
            val identity = sessionLock.withLock {
                if (!owner.isCurrent) return@withLock null
                val session = owner.load()
                if (!session.login) return@withLock null
                ZhihuRequestIdentity.Authenticated(owner, session).takeIf { it.matchesRequest(request.url.build(), request.headers.build()) }
            }
            request.attributes.put(requestIdentityKey, identity ?: ZhihuRequestIdentity.Unauthenticated)
        }
    }

    /** 签名与最终 Cookie 必须来自同一快照，不能被 HttpCookies 在发送阶段换成新值。 */
    private val requestCookieSnapshot = createClientPlugin("ZhihuSignedCookieSnapshot", { }) {
        on(SendingRequest) { request, _ ->
            request.attributes.getOrNull(requestCookiesKey)?.let { snapshot ->
                if (!owner.isCurrent) throw CancellationException("请求期间账号已切换")
                request.headers.remove(HttpHeaders.Cookie)
                if (request.url.protocol == URLProtocol.HTTPS && isZhihuRequestHost(request.url.host)) {
                    snapshot.toCookieHeaderString().takeIf(String::isNotBlank)?.let { request.headers[HttpHeaders.Cookie] = it }
                } else {
                    request.headers.remove(HttpHeaders.Authorization)
                    request.headers.remove("x-xsrftoken")
                    request.headers.remove("x-zse-93")
                    request.headers.remove("x-zse-96")
                }
            }
        }
    }

    // 浏览器请求经页面交给桥接脚本，不能在这条链路自动带出移动端 token。
    private val accountApiRequestBoundary = if (owner.accountStore.isBrowserPlatform) {
        zhihuApiRequestBoundary
    } else {
        createZhihuApiRequestBoundary {
            sessionLock.withLock {
                if (!owner.isCurrent) throw CancellationException("请求期间账号已切换")
                owner.load().takeIf { it.login }?.mobileAccessToken
            }
        }
    }
    private val client = HttpClient(engine) {
        installZhihuCommonClientConfig(
            cookies,
            userAgent,
            onCookieChanged,
            cookieLock = sessionLock,
            loggedIn = { owner.load().login },
            onFailure = requestFailureObserver,
        )
        install(requestCookieSnapshot)
        install(accountApiRequestBoundary)
        install(requestIdentitySnapshot)
    }.also { owner.accountStore.commentIdentities.bind(it, owner.accountId, owner) }

    /** 匿名设备 Cookie 只归当前 client 所有，绝不读取或写入登录 session。 */
    private data class AnonymousCookie(
        val cookie: Cookie,
        val hostOnly: Boolean,
    )

    private val anonymousCookies = mutableMapOf<Triple<String, String, String>, AnonymousCookie>()
    private var anonymousInitialization: CompletableDeferred<Unit>? = null
    private val anonymousCookieStorage = object : CookiesStorage {
        override suspend fun addCookie(requestUrl: Url, cookie: Cookie) = sessionLock.withLock {
            if (!owner.isCurrent || requestUrl.protocol != URLProtocol.HTTPS || !isZhihuRequestHost(requestUrl.host)) return@withLock
            if (cookie.name !in setOf("d_c0", "_xsrf", "__zse_ck")) return@withLock
            val domain = cookie.domain?.trimStart('.')?.lowercase() ?: requestUrl.host.lowercase()
            if (domain != "zhihu.com" && !isZhihuRequestHost(domain)) return@withLock
            if (requestUrl.host.lowercase() != domain && !requestUrl.host.lowercase().endsWith(".$domain")) return@withLock
            val path = cookie.path ?: requestUrl.encodedPath.substringBeforeLast('/', "").ifEmpty { "/" }
            val identity = Triple(cookie.name, domain, path)
            if (cookie.value.isBlank() || cookie.maxAge?.let { it <= 0 } == true) {
                anonymousCookies.remove(identity)
            } else {
                anonymousCookies[identity] = AnonymousCookie(cookie.copy(domain = domain, path = path), hostOnly = cookie.domain == null)
            }
        }

        override suspend fun get(requestUrl: Url): List<Cookie> = sessionLock.withLock {
            if (!owner.isCurrent || requestUrl.protocol != URLProtocol.HTTPS || !isZhihuRequestHost(requestUrl.host)) return@withLock emptyList()
            anonymousCookies.values
                .filter { stored ->
                    val cookie = stored.cookie
                    val domain = cookie.domain.orEmpty()
                    val path = cookie.path ?: "/"
                    (requestUrl.host.lowercase() == domain || (!stored.hostOnly && requestUrl.host.lowercase().endsWith(".$domain"))) &&
                        (requestUrl.encodedPath == path || requestUrl.encodedPath.startsWith(path.trimEnd('/') + "/"))
                }.map { it.cookie }
        }

        override fun close() = Unit
    }
    private val anonymousWebProfile = createClientPlugin("ZhihuAnonymousWebProfile", { }) {
        on(SetupRequest) { request ->
            if (request.url.protocol == URLProtocol.HTTPS && isZhihuRequestHost(request.url.host)) {
                val bootstrap = request.url.host == "www.zhihu.com" && request.url.build().encodedPath in setOf("/signin", "/udid")
                if (!bootstrap) initializeAnonymousWeb()
                val snapshot = anonymousCookieStorage.get(request.url.build()).associate { it.name to it.value }
                request.headers.remove(HttpHeaders.Authorization)
                request.headers.remove(HttpHeaders.Cookie)
                request.headers.remove("x-xsrftoken")
                request.attributes.put(requestCookiesKey, snapshot)
                if (!bootstrap || request.url.build().encodedPath == "/udid") {
                    snapshot["_xsrf"]?.let { request.headers["x-xsrftoken"] = it }
                    request.signZhihuFetchRequest(snapshot)
                }
            }
        }
    }
    private val anonymousWebClient = lazy {
        HttpClient(client.engine) {
            followRedirects = false
            installZhihuCommonClientConfig(
                mutableMapOf(),
                ZHIHU_DESKTOP_USER_AGENT,
                enableCookies = false,
                loggedIn = { false },
                onFailure = requestFailureObserver,
            )
            install(HttpCookies) { storage = anonymousCookieStorage }
            install(anonymousWebProfile)
            install(requestCookieSnapshot)
            install(privacyApiRequestBoundary)
        }
    }

    suspend fun initializeAnonymousWeb() {
        val (initialization, transport) = sessionLock.withLock {
            if (!owner.isCurrent) throw CancellationException("匿名客户端已关闭")
            anonymousInitialization?.let { return@withLock it to null }
            // 首次初始化和取得传输一起登记，关闭不能漏掉尚未创建的 lazy 客户端。
            val transport = anonymousWebClient.value
            val initialization = CompletableDeferred<Unit>()
            anonymousInitialization = initialization
            initialization to transport
        }
        if (transport == null) return initialization.await()
        try {
            val signin = transport
                .get("https://www.zhihu.com/signin?next=%2F") {
                    header(HttpHeaders.Referrer, "https://www.zhihu.com/")
                }.raiseForStatus()
            if (!signin.status.isSuccess()) {
                val code = signin.status.value
                throw DisplayFailure { DomainStrings.guestRedirectHttp(code) }
            }
            if (signin.request.url.isZhihuLoginRiskControl()) throw DisplayFailure { DomainStrings.guestVerification }
            val device = transport
                .post("https://www.zhihu.com/udid") {
                    header(HttpHeaders.Referrer, "https://www.zhihu.com/signin")
                    header(HttpHeaders.Origin, "https://www.zhihu.com")
                }.raiseForStatus()
            if (!device.status.isSuccess()) {
                val code = device.status.value
                throw DisplayFailure { DomainStrings.guestRedirectHttp(code) }
            }
            currentCoroutineContext().ensureActive()
            if (!owner.isCurrent) throw CancellationException("匿名客户端已关闭")
            if (device.request.url.isZhihuLoginRiskControl()) throw DisplayFailure { DomainStrings.guestVerification }
            if (anonymousCookieStorage.get(Url("https://www.zhihu.com/")).none { it.name == "d_c0" && it.value.isNotBlank() }) throw DisplayFailure { DomainStrings.guestNoDeviceCookie }
            initialization.complete(Unit)
        } catch (error: Throwable) {
            sessionLock.withLock {
                if (anonymousInitialization === initialization) {
                    anonymousCookies.clear()
                    anonymousInitialization = null
                }
                initialization.completeExceptionally(error)
            }
            throw error
        }
    }

    private val guestClient = lazy {
        HttpClient(client.engine) {
            installZhihuCommonClientConfig(
                cookies,
                userAgent,
                enableHttpCache = true,
                enableCookies = false,
                loggedIn = { owner.load().login },
                onFailure = requestFailureObserver,
            )
            install(privacyApiRequestBoundary)
        }
    }

    // 移动 GET 需要补 zse96；只捕获所属会话的 Cookie，旧连接不能改投新账号。
    private val mobileSignature = createClientPlugin("ZhihuPPZseSignature", { }) {
        onRequest { request, _ ->
            if (isZhihuRequestHost(request.url.host) && request.method == HttpMethod.Get && request.headers["x-zse-96"] == null) {
                val dc0 = sessionLock.withLock { cookies["d_c0"]?.takeIf { it.isNotBlank() } }
                if (dc0 != null) {
                    val zse93 = if (request.url.isZhihuApiHost) {
                        ZHIHU_API_ZSE93
                    } else {
                        request.headers["x-zse-93"]?.takeIf { it.isNotBlank() } ?: ZHIHU_WEB_ZSE93
                    }
                    request.headers["x-zse-93"] = zse93
                    request.headers["x-zse-96"] =
                        ZhihuFetchSignature.createZse96Header(zse93, request.url.toString(), dc0)
                }
            }
        }
    }
    private val mobileClient = lazy {
        HttpClient(client.engine) {
            installZhihuCommonClientConfig(
                cookies,
                userAgent.ifBlank { DEFAULT_ZHIHU_USER_AGENT },
                onCookieChanged,
                cookieLock = sessionLock,
                loggedIn = { owner.load().login },
                onFailure = requestFailureObserver,
            )
            installZhihuMobileClientProfile()
            install(mobileSignature)
            install(requestCookieSnapshot)
            install(accountApiRequestBoundary)
            install(requestIdentitySnapshot)
        }.also { owner.accountStore.commentIdentities.bind(it, owner.accountId, owner) }
    }
    private val guestMobileClient = lazy {
        HttpClient(client.engine) {
            installZhihuCommonClientConfig(
                cookies,
                userAgent.ifBlank { DEFAULT_ZHIHU_USER_AGENT },
                enableCookies = false,
                loggedIn = { owner.load().login },
                onFailure = requestFailureObserver,
            )
            installZhihuMobileClientProfile()
            install(mobileSignature)
            install(requestCookieSnapshot)
            install(privacyApiRequestBoundary)
        }
    }

    fun replaceCookies(updated: Map<String, String>) = sessionLock.withLock {
        cookies.clear()
        cookies.putAll(updated)
    }

    fun cookieSnapshot(): Map<String, String> = sessionLock.withLock {
        if (!owner.isCurrent) throw CancellationException("账号客户端已失效")
        cookies.toMap()
    }

    suspend fun anonymousCookieSnapshot(url: Url): Map<String, String> =
        anonymousCookieStorage.get(url).associate { it.name to it.value }

    fun select(profile: ZhihuRequestProfile, useCookies: Boolean): HttpClient = sessionLock.withLock {
        check(owner.isCurrent) { "ZhihuAccountClient 已关闭" }
        if (!owner.load().login && !useCookies) {
            if (profile == ZhihuRequestProfile.Mobile) throw ZhihuLoginRequiredException()
            anonymousWebClient.value
        } else if (profile == ZhihuRequestProfile.Mobile) {
            if (useCookies) mobileClient.value else guestMobileClient.value
        } else {
            if (useCookies) client else guestClient.value
        }
    }

    fun signingSession(): Pair<HttpClient, Map<String, String>> = sessionLock.withLock {
        if (!owner.isCurrent) throw CancellationException("账号客户端已失效")
        if (owner.load().login) client to cookies.toMap() else guestClient.value to emptyMap()
    }

    override fun close() = sessionLock.withLock {
        val initialization = anonymousInitialization
        anonymousInitialization = null
        anonymousCookies.clear()
        if (initialization != null) {
            sessionLock.releaseAfterUnlock { initialization.cancel(CancellationException("匿名客户端已关闭")) }
        }

        fun release(transport: HttpClient, cancel: Boolean = owner.accountStore.isBrowserPlatform) {
            ContentDetailCache.close(transport)
            if (cancel) sessionLock.releaseAfterUnlock { transport.coroutineContext.job.cancel(CancellationException("账号客户端已关闭")) }
            sessionLock.releaseAfterUnlock { transport.close() }
        }
        if (anonymousWebClient.isInitialized()) release(anonymousWebClient.value, cancel = true)
        if (guestClient.isInitialized()) release(guestClient.value)
        if (mobileClient.isInitialized()) release(mobileClient.value)
        if (guestMobileClient.isInitialized()) release(guestMobileClient.value)
        release(client)
    }
}
