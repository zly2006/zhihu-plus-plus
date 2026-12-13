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

import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.resolveVerificationUrl
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.isSuccess
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** 一次客户端生命周期中的风控交互；候选凭据不进入可观察展示状态。 */
class HumanVerification internal constructor(
    private val owner: ZhihuAccountClient,
    private val accounts: ZhihuAccountState,
    private val engine: HttpClientEngine,
) {
    private val mutableState = MutableStateFlow(HumanVerificationState())
    val state: StateFlow<HumanVerificationState> = mutableState.asStateFlow()
    private var candidateCookies: Map<String, String>? = null

    fun report(url: String?, candidateCookies: Map<String, String>? = null) = owner.sessionLock.withLock {
        if (!owner.isCurrent || mutableState.value.phase != HumanVerificationPhase.ACTIVE) return@withLock
        val trusted = resolveVerificationUrl(Url("https://www.zhihu.com/account/unhuman"), url) ?: return@withLock
        this.candidateCookies = candidateCookies?.toMap()
        mutableState.value = HumanVerificationState(HumanVerificationPhase.PROMPT, trusted)
    }

    internal fun requestZseCookie(url: String) = owner.sessionLock.withLock {
        if (!owner.isCurrent || mutableState.value.phase != HumanVerificationPhase.ACTIVE) return@withLock
        if (!url.startsWith("https://www.zhihu.com/")) return@withLock
        this.candidateCookies = null
        mutableState.value = HumanVerificationState(HumanVerificationPhase.PROMPT, url, isZseCookieCollection = true)
    }

    fun begin() = owner.sessionLock.withLock {
        val current = mutableState.value
        if (owner.isCurrent && current.url != null && current.phase == HumanVerificationPhase.PROMPT) {
            mutableState.value = current.copy(phase = HumanVerificationPhase.VERIFYING)
        }
    }

    fun acknowledgeRestart() = owner.sessionLock.withLock {
        val current = mutableState.value
        if (owner.isCurrent && current.phase == HumanVerificationPhase.RESTART_REQUIRED) {
            mutableState.value = current.copy(phase = HumanVerificationPhase.DISMISSED)
        }
    }

    /** 仅验证页面建立会话时读取；返回副本，不允许页面修改候选会话。 */
    fun cookiesForPage(): Map<String, String> = owner.sessionLock.withLock {
        if (!owner.isCurrent) return@withLock emptyMap()
        (candidateCookies ?: owner.load().cookies).toMap()
    }

    suspend fun complete(changedCookies: Map<String, String>): Boolean = complete(changedCookies, mutableState.value)

    private suspend fun complete(changedCookies: Map<String, String>, expected: HumanVerificationState): Boolean {
        val requestContext = currentCoroutineContext()
        val saved = owner.sessionLock.withLock {
            requestContext.ensureActive()
            if (!owns(expected)) return@withLock false
            val candidate = candidateCookies
            if (candidate == null) {
                val current = owner.load()
                owner.save(current.copy(cookies = current.cookies + changedCookies))
            } else {
                accounts.saveGuestVerificationCookies(candidate + changedCookies)
            }
            owns(expected)
        }
        if (!saved) return false
        owner.http403Log.clear(stopRecording = true)
        return owner.sessionLock.withLock {
            if (!owns(expected)) return@withLock false
            candidateCookies = null
            mutableState.value = if (expected.isZseCookieCollection) {
                HumanVerificationState(HumanVerificationPhase.ACTIVE)
            } else {
                expected.copy(phase = HumanVerificationPhase.RESTART_REQUIRED)
            }
            true
        }
    }

    /** 用户点击确认时查询官方解除状态；保存仍须属于发起时的同一次验证。 */
    suspend fun confirm(updatedCookies: Map<String, String>): Boolean {
        val attempt = owner.sessionLock.withLock {
            val expected = mutableState.value
            if (!owns(expected) || expected.url == null) return@withLock null
            val session = owner.load()
            val baseline = (candidateCookies ?: session.cookies).toMap()
            val cookies = (baseline + updatedCookies).toMutableMap()
            val identity = if (candidateCookies == null) {
                ZhihuRequestIdentity.Authenticated(owner, session)
            } else {
                ZhihuRequestIdentity.LoginCandidate(cookies)
            }
            Attempt(expected, baseline, cookies, identity)
        } ?: return false
        return owner.withCurrentOwnerOperation {
            val verifier = createAccountHttpClient(
                attempt.cookies,
                ZHIHU_DESKTOP_USER_AGENT,
                engine,
                onFailure = { record, request ->
                    val identity = attempt.identity
                    val sentIdentity = if (identity is ZhihuRequestIdentity.Authenticated && !identity.matchesRequest(request.url, request.headers)) {
                        ZhihuRequestIdentity.Unauthenticated
                    } else {
                        identity
                    }
                    owner.reportHttpFailure(record, sentIdentity)
                },
            )
            try {
                val url = checkNotNull(attempt.state.url)
                val response = verifier.get("https://www.zhihu.com/api/v4/anticrawl/new_captcha_appeal") {
                    header(HttpHeaders.Referrer, url)
                    Url(url).parameters["session"]?.let { parameter("session", it) }
                }
                if (!response.status.isSuccess()) return@withCurrentOwnerOperation false
                val result = ZhihuJson.snakeCaseToCamelCase(ZhihuJson.json.parseToJsonElement(response.bodyAsText())) as? JsonObject
                    ?: return@withCurrentOwnerOperation false
                if (result["error"] != null && result["error"] != JsonNull) return@withCurrentOwnerOperation false
                val blockLevel = result["blockLevel"]?.jsonPrimitive?.takeUnless { it.isString }?.intOrNull
                val code = result["code"]?.jsonPrimitive?.takeUnless { it.isString }?.intOrNull
                if (blockLevel != 0 && code != 0) return@withCurrentOwnerOperation false
                complete(attempt.cookies.filter { (name, value) -> attempt.baseline[name] != value }, attempt.state)
            } finally {
                verifier.close()
            }
        }
    }

    private fun owns(expected: HumanVerificationState): Boolean = owner.isCurrent &&
        expected.phase == HumanVerificationPhase.VERIFYING &&
        mutableState.value === expected

    fun dismiss() = owner.sessionLock.withLock {
        candidateCookies = null
        mutableState.value = HumanVerificationState(HumanVerificationPhase.DISMISSED)
    }

    private class Attempt(
        val state: HumanVerificationState,
        val baseline: Map<String, String>,
        val cookies: MutableMap<String, String>,
        val identity: ZhihuRequestIdentity,
    )
}
