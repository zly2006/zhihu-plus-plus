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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.data.Http403Log
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.io.files.Path

/** 只跨账号客户端重建保存一次登录反馈，不保留凭据或旧页面回调。 */
class LoginSuccessReceipt internal constructor(
    val username: String,
    internal val owner: ZhihuAccountClient,
)

/** 账号选择、客户端替换及共享引擎的应用级所有者；持久状态由 accountState 单点提交。 */
class ZhihuAccountStore(
    repository: ZhihuAccountRepository?,
    engine: HttpClientEngine? = null,
    val isBrowserPlatform: Boolean = repository == null,
) : AutoCloseable {
    /** Cookie 持久化、身份切换及绑定资源共用一个状态事务。 */
    val sessionLock = AccountSessionLock()

    private val notificationReadAllObservers = mutableSetOf<(ZhihuAccountClient, String) -> (() -> Unit)?>()

    /** 观察者在请求开始时取快照，返回成功时的副作用；两个阶段都与账号切换互斥。 */
    fun observeNotificationReadAll(observer: (ZhihuAccountClient, String) -> (() -> Unit)?): AutoCloseable = sessionLock.withLock {
        check(!closed.value) { "ZhihuAccountStore 已关闭" }
        notificationReadAllObservers += observer
        AutoCloseable {
            sessionLock.withLock<Unit> {
                notificationReadAllObservers -= observer
            }
        }
    }

    internal fun beginNotificationReadAll(owner: ZhihuAccountClient, entryName: String): () -> Unit = sessionLock.withLock {
        check(!closed.value && mutableClient === owner && owner.isCurrent) { "账号已切换" }
        val confirmations = notificationReadAllObservers.toList().mapNotNull { observer -> observer(owner, entryName)?.let { observer to it } }
        var consumed = false
        return@withLock {
            sessionLock.withLock {
                if (!consumed) {
                    consumed = true
                    if (!closed.value && mutableClient === owner && owner.isCurrent) {
                        confirmations.forEach { (observer, confirm) ->
                            if (observer in notificationReadAllObservers) confirm()
                        }
                    }
                }
            }
        }
    }

    private val credentialRefreshers = mutableMapOf<String?, ZhihuCredentialRefresher>()
    val commentIdentities = CommentIdentities(this)

    // 传入 engine 即移交所有权；会话只借用，换账号不关闭，store 统一释放。
    val engine: HttpClientEngine = engine ?: accountHttpClientEngineFactory.create()
    private var pendingReleases = 0
    private var engineReleaseQueued = false

    internal fun beginRelease() = sessionLock.withLock<Unit> {
        pendingReleases++
    }

    /** 等客户端和 store 观察者的释放批次全部结束，避免关闭回调重入时提前释放引擎。 */
    internal fun finishRelease() = sessionLock.withLock {
        check(pendingReleases > 0)
        pendingReleases--
        if (closed.value && pendingReleases == 0 && !engineReleaseQueued) {
            engineReleaseQueued = true
            sessionLock.releaseAfterUnlock(propagateFailure = true) { engine.close() }
        }
    }

    internal val accountState = sessionLock.withLock {
        try {
            ZhihuAccountState(repository, sessionLock, ::reloadAccounts)
        } catch (error: Throwable) {
            sessionLock.releaseAfterUnlock(propagateFailure = true) { this.engine.close() }
            throw error
        }
    }

    val http403Log = Http403Log(repository?.directory?.let { Path(it, "network-diagnostics", "http403.json") })
    private val pendingLoginSuccess = MutableStateFlow<LoginSuccessReceipt?>(null)
    val loginSuccessReceipt: StateFlow<LoginSuccessReceipt?> = pendingLoginSuccess.asStateFlow()

    fun reportLoginSuccess(expectedClient: ZhihuAccountClient, username: String): Boolean = sessionLock.withLock {
        if (closed.value || mutableClient !== expectedClient || !expectedClient.isCurrent || !session.login || session.username != username) return@withLock false
        pendingLoginSuccess.value = LoginSuccessReceipt(username, expectedClient)
        true
    }

    fun consumeLoginSuccess(receipt: LoginSuccessReceipt): Boolean = sessionLock.withLock {
        if (pendingLoginSuccess.value !== receipt || mutableClient !== receipt.owner || !receipt.owner.isCurrent) return@withLock false
        pendingLoginSuccess.value = null
        true
    }

    private val closed = MutableStateFlow(false)
    private var mutableClient by mutableStateOf(
        sessionLock.withLock {
            try {
                ZhihuAccountClient(this, this.engine, http403Log)
            } catch (error: Throwable) {
                sessionLock.releaseAfterUnlock(propagateFailure = true) { this.engine.close() }
                throw error
            }
        },
    )

    init {
        sessionLock.withLock { checkZseCookie(mutableClient, accountState.value.session) }
    }

    val accountsState: StateFlow<ZhihuAccounts> = accountState.state
    val session: ZhihuAccountSession
        get() = accountState.value.session
    val accounts: List<ZhihuSavedAccount>
        get() = accountState.value.accounts
    val client: ZhihuAccountClient
        get() = sessionLock.withLock { mutableClient }

    private var accountStorageObserver: AutoCloseable? = null

    init {
        // 注册由存储实现执行，不能持有账号锁等待外部观察者就绪。
        val registration = runCatching { repository?.observeChanges(::reloadAccounts) }
        sessionLock.withLock {
            registration.exceptionOrNull()?.let { error ->
                close()
                throw error
            }
            val observer = registration.getOrThrow()
            if (closed.value) {
                if (observer != null) sessionLock.releaseAfterUnlock(propagateFailure = true) { observer.close() }
            } else {
                accountStorageObserver = observer
            }
        }
    }

    private fun reloadAccounts(): Unit = sessionLock.withLock {
        if (closed.value) return@withLock
        replaceClient(external = true) {
            credentialRefreshers.clear()
            accountState.reload()
        }
    }

    fun save(session: ZhihuAccountSession) = sessionLock.withLock {
        check(!closed.value) { "ZhihuAccountStore 已关闭" }
        if (this.session.hasSameIdentityAs(session)) {
            mutableClient.save(session)
        } else {
            replaceSession(session)
        }
    }

    fun replaceSession(session: ZhihuAccountSession) = sessionLock.withLock {
        replaceClient {
            accountState.saveCurrent(session, reauthenticated = true)
            credentialRefreshers.remove(accountState.value.activeAccountId)
        }
    }

    suspend fun signOut(owner: ZhihuAccountClient): Boolean {
        if (!owner.isCurrent || client !== owner || owner.humanVerification.state.value.blocksSessionChange) return false
        return sessionLock.withLock {
            if (mutableClient !== owner || owner.humanVerification.state.value.blocksSessionChange) return@withLock false
            clear()
            true
        }
    }

    fun clear() = sessionLock.withLock<Unit> {
        val removedId = accountState.value.activeAccountId
        replaceClient { accountState.removeCurrent() }
        credentialRefreshers.remove(removedId)
    }

    suspend fun switchAccount(id: String): Boolean {
        val owner = mutableClient
        if (owner.humanVerification.state.value.blocksSessionChange) return false
        if (id == accountState.value.activeAccountId) return true
        val (savedSession, verified) = commentIdentities.withOriginal(id) {
            val saved = accountState.value.accounts
                .firstOrNull { it.id == id }
                ?.session ?: return@withOriginal null
            val verified = verifyCandidateSession(owner, saved.cookies.toMutableMap(), saved.userAgent, engine) ?: return@withOriginal null
            saved to verified
        } ?: return false
        val requestContext = currentCoroutineContext()
        return sessionLock.withLock {
            requestContext.ensureActive()
            if (closed.value || mutableClient !== owner || owner.humanVerification.state.value.blocksSessionChange) return@withLock false
            val latest = accountState.value.accounts
                .firstOrNull { it.id == id }
                ?.session ?: return@withLock false
            if (!latest.hasSameIdentityAs(verified)) return@withLock false
            val selected = latest.copy(
                username = verified.username,
                profile = verified.profile,
                self = verified.self,
                cookies = if (latest.cookies == savedSession.cookies) verified.cookies else latest.cookies,
            )
            replaceClient { accountState.select(id, selected) }
            true
        }
    }

    fun removeAccount(id: String) = sessionLock.withLock {
        check(!closed.value) { "ZhihuAccountStore 已关闭" }
        commentIdentities.checkCanChangeAccounts()
        credentialRefreshers.remove(id)
        val activeAccountId = accountState.value.activeAccountId
        if (id == activeAccountId) {
            replaceClient { accountState.remove(id) }
        } else {
            accountState.remove(id)
        }
    }

    /** owner 必须来自登录交互开始时；迟到的扫码或网页回调不能借用新会话提交。 */
    suspend fun login(owner: ZhihuAccountClient, cookies: MutableMap<String, String>): Boolean = login(owner) { userAgent ->
        verifyCandidateSession(owner, cookies, userAgent, engine)
    }

    suspend fun login(owner: ZhihuAccountClient, token: ZhihuMobileLoginToken): Boolean = login(owner) { userAgent ->
        verifyCandidateSession(owner, token.cookies.toMutableMap(), userAgent, engine)?.copy(
            mobileAccessToken = token.accessToken,
            mobileRefreshToken = token.refreshToken,
            mobileTokenType = token.tokenType,
            mobileTokenExpiresAt = token.expiresAt,
        )
    }

    private suspend fun login(
        owner: ZhihuAccountClient,
        verify: suspend (userAgent: String) -> ZhihuAccountSession?,
    ): Boolean {
        val userAgent = sessionLock.withLock {
            if (canCompleteLogin(owner)) session.userAgent else null
        } ?: return false
        val candidate = verify(userAgent) ?: return false
        val requestContext = currentCoroutineContext()
        return sessionLock.withLock {
            requestContext.ensureActive()
            if (!canCompleteLogin(owner)) return@withLock false
            replaceClient {
                accountState.selectOrAdd(candidate)
                credentialRefreshers.remove(accountState.value.activeAccountId)
            }
            true
        }
    }

    private fun canCompleteLogin(owner: ZhihuAccountClient): Boolean = !closed.value &&
        mutableClient === owner &&
        owner.isCurrent &&
        !owner.humanVerification.state.value.blocksSessionChange

    suspend fun completeIdentityChange(
        owner: ZhihuAccountClient,
        oldSession: ZhihuAccountSession,
        body: String,
        expectedAccountId: String? = null,
    ): ZhihuIdentityChangeResult {
        sessionLock.withLock {
            if (!canCompleteLogin(owner)) throw DisplayFailure { DomainStrings.accountChangedOrVerify }
        }
        val result = resolveIdentityChange(owner, oldSession, body, expectedAccountId, engine)
        val requestContext = currentCoroutineContext()
        return sessionLock.withLock {
            requestContext.ensureActive()
            if (!canCompleteLogin(owner)) throw DisplayFailure { DomainStrings.accountChangedOrVerify }
            replaceSession(result.session)
            result
        }
    }

    internal fun credentialRefresherFor(accountId: String?): ZhihuCredentialRefresher = sessionLock.withLock {
        credentialRefreshers.getOrPut(accountId) { ZhihuCredentialRefresher(this, accountId) }
    }

    internal fun renewalSession(owner: ZhihuAccountClient, accountId: String?, refresher: ZhihuCredentialRefresher): ZhihuAccountSession? = sessionLock.withLock {
        if (closed.value ||
            mutableClient !== owner ||
            !owner.isCurrent ||
            accountState.value.activeAccountId != accountId ||
            credentialRefreshers[accountId] !== refresher ||
            mutableClient.humanVerification.state.value.blocksSessionChange
        ) {
            return@withLock null
        }
        session
    }

    internal fun saveRenewedSession(accountId: String?, refresher: ZhihuCredentialRefresher, expectedRefreshToken: String, token: ZhihuMobileLoginToken): Boolean = sessionLock.withLock {
        if (closed.value || accountId == null || credentialRefreshers[accountId] !== refresher) return@withLock false
        val latest = accountState.value.accounts
            .firstOrNull { it.id == accountId }
            ?.session ?: return@withLock false
        if (!latest.login || latest.mobileRefreshToken != expectedRefreshToken || latest.profile?.id != token.accountId) return@withLock false
        val updated = latest.copy(
            cookies = latest.cookies + token.cookies,
            mobileAccessToken = token.accessToken,
            mobileRefreshToken = token.refreshToken,
            mobileTokenType = token.tokenType,
            mobileTokenExpiresAt = token.expiresAt,
        )
        if (accountState.value.activeAccountId == accountId) {
            if (!mutableClient.isCurrent || mutableClient.humanVerification.state.value.blocksSessionChange) return@withLock false
            mutableClient.save(updated)
        } else {
            accountState.saveAccount(accountId, updated)
        }
        true
    }

    private fun replaceClient(external: Boolean = false, updateAccounts: () -> Unit) = sessionLock.withLock {
        check(!closed.value) { "ZhihuAccountStore 已关闭" }
        if (!external) {
            if (mutableClient.humanVerification.state.value.blocksSessionChange) throw DisplayFailure { DomainStrings.verifyBeforeSwitch }
            commentIdentities.checkCanChangeAccounts()
        }
        // 先使旧 client 失效，再发布新会话；外部退出不能被本页验证流程阻塞。
        pendingLoginSuccess.value = null
        val previous = mutableClient
        previous.close()
        try {
            updateAccounts()
        } catch (error: Throwable) {
            if (external) close()
            throw error
        } finally {
            // 本地保存失败恢复原账号；外部读取失败保持关闭，冲突重载已换好的 client 不再重建。
            if (!closed.value && mutableClient === previous) {
                val next = ZhihuAccountClient(this, engine, http403Log)
                mutableClient = next
                checkZseCookie(next, accountState.value.session)
            }
        }
    }

    private fun checkZseCookie(target: ZhihuAccountClient, targetSession: ZhihuAccountSession) {
        if (!targetSession.login) return
        val zseCk = targetSession.cookies["__zse_ck"]?.trim()
        if (zseCk.isNullOrEmpty() || zseCk == "\"\"") {
            val profileId = targetSession.profile?.urlToken?.takeIf(String::isNotBlank) ?: targetSession.profile?.id?.takeIf(String::isNotBlank)
            val url = profileId?.let { "https://www.zhihu.com/people/${it.encodeURLPathPart()}" } ?: "https://www.zhihu.com/"
            target.humanVerification.requestZseCookie(url)
        }
    }

    override fun close() = sessionLock.withLock {
        if (!closed.compareAndSet(false, true)) return@withLock
        beginRelease()
        try {
            notificationReadAllObservers.clear()
            credentialRefreshers.clear()
            pendingLoginSuccess.value = null
            val observer = accountStorageObserver
            accountStorageObserver = null
            if (observer != null) sessionLock.releaseAfterUnlock(propagateFailure = true) { observer.close() }
            mutableClient.close()
        } finally {
            sessionLock.releaseAfterUnlock(propagateFailure = true) { finishRelease() }
        }
    }
}

internal expect val accountHttpClientEngineFactory: HttpClientEngineFactory<*>
