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

import com.github.zly2006.zhihu.data.Http403Log
import com.github.zly2006.zhihu.data.HttpFailureKind
import com.github.zly2006.zhihu.data.HttpFailureRecord
import com.github.zly2006.zhihu.data.RecoverableTicketRequest
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.fetchVerifiedZhihuSession
import com.github.zly2006.zhihu.data.isZhihuRequestHost
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.raiseForStatus
import com.github.zly2006.zhihu.util.signZhihuFetchRequest
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** 请求归属、凭据续期和客户端失效的所有者；传输与交互流程各自封装。 */
class ZhihuAccountClient internal constructor(
    internal val accountStore: ZhihuAccountStore,
    engine: HttpClientEngine,
    val http403Log: Http403Log,
) : AutoCloseable {
    private val accountState: ZhihuAccountState
        get() = accountStore.accountState
    internal val accountId = accountState.value.activeAccountId
    val sessionLock: AccountSessionLock
        get() = accountStore.sessionLock
    private val closed = MutableStateFlow(false)
    val isCurrent: Boolean
        get() = !closed.value && accountState.value.activeAccountId == accountId
    private val credentialRefresher = accountStore.credentialRefresherFor(accountId)
    private val closeCallbacks = mutableMapOf<Any, () -> Unit>()

    /**
     * 回调在所属账号最外层事务解锁后执行，已关闭客户端的订阅也遵守此顺序。
     * 普通失败汇总诊断，致命错误完成其余释放后传播；退订不关闭账号，也不撤销已被关闭者领取的回调。
     */
    fun invokeOnClose(callback: () -> Unit): AutoCloseable = sessionLock.withLock {
        val key = Any()
        if (closed.value) {
            sessionLock.releaseAfterUnlock(release = callback)
        } else {
            closeCallbacks[key] = callback
        }
        AutoCloseable {
            sessionLock.withLock<Unit> {
                closeCallbacks.remove(key)
            }
        }
    }

    suspend fun refreshCredentials(force: Boolean = false): Boolean = accountStore.commentIdentities.withOriginal(accountId) {
        credentialRefresher.refresh(this, force)
    }

    val humanVerification = HumanVerification(this, accountState, engine)

    private val mutableExpiryPrompt = MutableStateFlow(SessionExpiryState())
    val expiryPrompt: StateFlow<SessionExpiryState> = mutableExpiryPrompt.asStateFlow()
    private val mutableLoginPrompt = MutableStateFlow(SessionExpiryPrompt.ACTIVE)
    val loginPrompt: StateFlow<SessionExpiryPrompt> = mutableLoginPrompt.asStateFlow()

    fun reportLoginRequired() {
        if (isCurrent) mutableLoginPrompt.compareAndSet(SessionExpiryPrompt.ACTIVE, SessionExpiryPrompt.SHOWING)
    }

    fun dismissLoginRequirement() {
        mutableLoginPrompt.compareAndSet(SessionExpiryPrompt.SHOWING, SessionExpiryPrompt.DISMISSED)
    }

    /** 请求或续期开始时捕获身份；同一 client 的凭据已更新也拒绝旧结果。 */
    internal fun reportSessionExpired(identity: ZhihuRequestIdentity.Authenticated, rejection: InvalidRefreshTokenException? = null): Boolean = sessionLock.withLock {
        if (!isCurrent || !identity.matches(this, load())) return@withLock false
        val prompt = mutableExpiryPrompt.value
        if (prompt.phase != SessionExpiryPrompt.DISMISSED) {
            mutableExpiryPrompt.value = SessionExpiryState(SessionExpiryPrompt.SHOWING, rejection?.serverMessage ?: prompt.serverMessage)
        }
        true
    }

    fun dismissSessionExpiry() = sessionLock.withLock {
        if (mutableExpiryPrompt.value.phase == SessionExpiryPrompt.SHOWING) mutableExpiryPrompt.value = SessionExpiryState(SessionExpiryPrompt.DISMISSED)
    }

    fun clearExpiredSession(): Boolean = sessionLock.withLock {
        if (!isCurrent || mutableExpiryPrompt.value.phase != SessionExpiryPrompt.SHOWING || humanVerification.state.value.blocksSessionChange) return@withLock false
        accountStore.clear()
        true
    }

    private val transports = ZhihuAccountTransports(this, engine, accountState.value.session)
    private val activeRequests = mutableSetOf<Job>()

    suspend fun reportHttpFailure(record: HttpFailureRecord, identity: ZhihuRequestIdentity) {
        val url = runCatching { Url(record.url) }.getOrNull() ?: return
        if ((url.protocol != URLProtocol.HTTP && url.protocol != URLProtocol.HTTPS) ||
            !isZhihuRequestHost(url.host)
        ) {
            return
        }
        sessionLock.withLock {
            val belongsToCurrentSession = isCurrent &&
                (identity !is ZhihuRequestIdentity.Authenticated || identity.matches(this, load()))
            if (belongsToCurrentSession) {
                if (identity is ZhihuRequestIdentity.Authenticated && record.kind == HttpFailureKind.SESSION_EXPIRED) reportSessionExpired(identity)
                if (record.kind == HttpFailureKind.LOGIN_REQUIRED) reportLoginRequired()
                if (record.kind == HttpFailureKind.HUMAN_VERIFICATION) {
                    humanVerification.report(record.verificationUrl, (identity as? ZhihuRequestIdentity.LoginCandidate)?.cookies)
                }
            }
        }
        http403Log.record(record)
    }

    fun load(): ZhihuAccountSession = sessionLock.withLock {
        val accounts = accountState.value
        accounts.accounts.firstOrNull { it.id == accountId }?.session
            ?: accounts.session.takeIf { accountId == null && isCurrent }
            ?: error("账号客户端已失效")
    }

    /** 响应 Cookie 只提交所属会话，不执行重新登录或重置登录提示。 */
    internal fun saveResponseCookies(cookies: Map<String, String>) = sessionLock.withLock {
        if (isCurrent) accountState.saveCurrent(load().copy(cookies = cookies))
    }

    fun save(session: ZhihuAccountSession) = sessionLock.withLock {
        check(isCurrent) { "ZhihuAccountClient 已关闭" }
        require(load().hasSameIdentityAs(session)) {
            "ZhihuAccountClient 只能刷新同一账号的 session；切换身份必须替换 client"
        }
        val current = load()
        val credentialsChanged = !ZhihuRequestIdentity.Authenticated(this, current).matches(this, session)
        persistSession(session)
        if (credentialsChanged) mutableExpiryPrompt.value = SessionExpiryState()
    }

    private fun persistSession(session: ZhihuAccountSession) = sessionLock.withLock {
        // HttpClient.close() 允许在途响应完成；已被退出/切换替换的 client 不得再把旧会话写回账户 store。
        if (!isCurrent) return@withLock
        accountState.saveCurrent(session)
        transports.replaceCookies(accountState.value.session.cookies)
    }

    fun httpClient(useCookies: Boolean = true): HttpClient = httpClient(ZhihuRequestProfile.Web, useCookies)

    fun httpClient(profile: ZhihuRequestProfile, useCookies: Boolean = true): HttpClient = transports.select(profile, useCookies)

    /** 请求、长流与导出共用所属 client 的操作范围；独立子 Job 保持嵌套注册，切号取消整条流水线。 */
    suspend fun <T> withCurrentOwnerOperation(block: suspend () -> T): T = coroutineScope {
        val operation = currentCoroutineContext().job
        sessionLock.withLock {
            if (!isCurrent) throw CancellationException(DomainStrings.accountChangedReopen)
            activeRequests += operation
        }
        try {
            coroutineScope { block() }
        } finally {
            sessionLock.withLock { activeRequests -= operation }
        }
    }

    /** POST 前捕获本机会话的标读观察者；仅服务端确认成功后调用返回的单次回调。 */
    fun beginNotificationReadAll(entryName: String): () -> Unit = accountStore.beginNotificationReadAll(this, entryName)

    suspend fun request(
        url: String,
        method: HttpMethod = HttpMethod.Get,
        profile: ZhihuRequestProfile = ZhihuRequestProfile.Web,
        useCookies: Boolean = true,
        block: suspend HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse = withCurrentOwnerOperation {
        accountStore.commentIdentities.withOriginal(accountId) {
            requestBound(url, method, profile, useCookies, block)
        }
    }

    private suspend fun requestBound(
        url: String,
        method: HttpMethod,
        profile: ZhihuRequestProfile,
        useCookies: Boolean,
        block: suspend HttpRequestBuilder.() -> Unit,
    ): HttpResponse {
        val anonymous = !load().login && !useCookies
        val transport = httpClient(profile, useCookies)
        if (anonymous) transports.initializeAnonymousWeb()

        suspend fun send(firstAttempt: Boolean): HttpResponse = transport.request(url) {
            this.method = method
            block()
            currentCoroutineContext().ensureActive()
            val snapshot = if (anonymous) {
                transports.anonymousCookieSnapshot(this.url.build())
            } else {
                sessionLock.withLock {
                    if (!isCurrent) throw CancellationException("请求期间账号已切换")
                    if (firstAttempt && useCookies && method == HttpMethod.Get && this.method == HttpMethod.Get && load().canRenewCredentials) {
                        attributes.put(RecoverableTicketRequest, Unit)
                    }
                    if (useCookies) transports.cookieSnapshot() else emptyMap()
                }
            }
            attributes.put(requestCookiesKey, snapshot)
            if (profile == ZhihuRequestProfile.Web && isZhihuRequestHost(this.url.host)) {
                snapshot["_xsrf"]?.takeIf(String::isNotBlank)?.let { headers["x-xsrftoken"] = it }
                signZhihuFetchRequest(snapshot)
            }
        }
        val response = send(firstAttempt = true)
        currentCoroutineContext().ensureActive()
        if (!isCurrent) throw CancellationException("请求期间账号已切换")
        if (!response.request.attributes.contains(RecoverableTicketRequest) ||
            response.request.method != HttpMethod.Get ||
            response.status != HttpStatusCode.Unauthorized ||
            !isZhihuRequestHost(response.request.url.host)
        ) {
            return response
        }
        val identity = response.request.attributes.getOrNull(requestIdentityKey) as? ZhihuRequestIdentity.Authenticated ?: return response
        val body = response.bodyAsText()
        val ticketExpired = runCatching {
            val error = ZhihuJson.json
                .parseToJsonElement(body)
                .jsonObject["error"]
                ?.jsonObject
            error?.get("code")?.jsonPrimitive?.intOrNull == 100 &&
                error["message"]?.jsonPrimitive?.content in setOf("ERR_LOGIN_TICKET_EXPIRED", "ERR_TICKET_NOT_EXIST")
        }.getOrDefault(false)
        if (!ticketExpired) return response
        currentCoroutineContext().ensureActive()
        if (!credentialRefresher.refresh(this, force = true, rejectedIdentity = identity)) {
            reportSessionExpired(identity)
            return response
        }
        if (!isCurrent) throw CancellationException("续期期间账号已切换")
        return send(firstAttempt = false).raiseForStatus()
    }

    suspend fun get(url: String, profile: ZhihuRequestProfile = ZhihuRequestProfile.Web, block: suspend HttpRequestBuilder.() -> Unit = {}): HttpResponse = request(url, HttpMethod.Get, profile, block = block)

    suspend fun post(url: String, profile: ZhihuRequestProfile = ZhihuRequestProfile.Web, block: suspend HttpRequestBuilder.() -> Unit = {}): HttpResponse = request(url, HttpMethod.Post, profile, block = block)

    suspend fun put(url: String, profile: ZhihuRequestProfile = ZhihuRequestProfile.Web, block: suspend HttpRequestBuilder.() -> Unit = {}): HttpResponse = request(url, HttpMethod.Put, profile, block = block)

    suspend fun patch(url: String, profile: ZhihuRequestProfile = ZhihuRequestProfile.Web, block: suspend HttpRequestBuilder.() -> Unit = {}): HttpResponse = request(url, HttpMethod.Patch, profile, block = block)

    suspend fun delete(url: String, profile: ZhihuRequestProfile = ZhihuRequestProfile.Web, block: suspend HttpRequestBuilder.() -> Unit = {}): HttpResponse = request(url, HttpMethod.Delete, profile, block = block)

    suspend fun refreshAndSaveProfile(): ZhihuAccountSession? {
        val current = load()
        val refreshed = fetchVerifiedZhihuSession(httpClient(), current.cookies, current.userAgent) ?: return null
        return sessionLock.withLock {
            if (!isCurrent) return@withLock null
            val latest = load()
            val latestProfileId = latest.profile?.id
            if (latestProfileId != null && latestProfileId != refreshed.profile?.id) return@withLock null
            latest.copy(username = refreshed.username, profile = refreshed.profile, self = refreshed.self).also(::persistSession)
        }
    }

    suspend fun <T> withAuthenticatedClient(
        block: suspend (client: HttpClient, cookies: Map<String, String>) -> T,
    ): T = withCurrentOwnerOperation {
        accountStore.commentIdentities.withOriginal(accountId) {
            val (boundClient, cookieSnapshot) = transports.signingSession()
            block(boundClient, cookieSnapshot)
        }
    }

    /** 失效在锁内完成；首次关闭者解锁后释放已领取资源，重复关闭不等待其他线程的回调。 */
    override fun close() = sessionLock.withLock {
        if (!closed.compareAndSet(false, true)) return@withLock
        accountStore.beginRelease()
        try {
            mutableExpiryPrompt.value = SessionExpiryState(SessionExpiryPrompt.DISMISSED)
            mutableLoginPrompt.value = SessionExpiryPrompt.DISMISSED
            humanVerification.dismiss()
            activeRequests.forEach { request ->
                sessionLock.releaseAfterUnlock { request.cancel(CancellationException("请求期间账号已切换")) }
            }
            activeRequests.clear()
            closeCallbacks.values.forEach { callback -> sessionLock.releaseAfterUnlock(release = callback) }
            closeCallbacks.clear()
            transports.close()
        } finally {
            sessionLock.releaseAfterUnlock(propagateFailure = true) { accountStore.finishRelease() }
        }
    }
}
