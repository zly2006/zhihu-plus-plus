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
import com.github.zly2006.zhihu.data.fetchVerifiedZhihuSession
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

const val ZHIHU_ANDROID_IDENTITY_USER_AGENT =
    "com.zhihu.android/Futureve/11.2.0 Mozilla/5.0 (Linux; Android 12; sdk_gphone64_arm64 " +
        "Build/SE1A.220630.001.A1; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 " +
        "Chrome/57.0.1000.10 Mobile Safari/537.36"

@Serializable
data class ZhihuIdentityAccount(
    val id: String,
    val urlToken: String? = null,
    val name: String,
    val avatarUrl: String? = null,
    val isActive: Boolean = false,
    val canCreateSubAccount: Boolean = false,
    val accountType: Int = 0,
    val subAccountControlStatus: Int = 0,
)

data class ZhihuIdentityChangeResult(
    val account: ZhihuIdentityAccount,
    val session: ZhihuAccountSession,
)

class ZhihuIdentityApiException(
    private val reason: () -> String,
    val statusCode: Int,
) : IllegalStateException() {
    override val message: String get() = reason()
}

fun HttpRequestBuilder.applyIdentityHeaders(session: ZhihuAccountSession) {
    accept(ContentType.Application.Json)
    header(HttpHeaders.UserAgent, ZHIHU_ANDROID_IDENTITY_USER_AGENT)
    header("x-api-version", "3.0.93")
    header("x-app-version", "11.2.0")
    header("x-app-build", "release")
    header("x-app-bundleid", "com.zhihu.android")
    header("x-app-flavor", "zhihuwap64")
    header(
        "x-app-za",
        "OS=Android&Release=12&Model=sdk_gphone64_arm64&VersionName=11.2.0&VersionCode=40210&" +
            "Product=com.zhihu.android&Width=1440&Height=2952&Installer=Market&DeviceType=AndroidPhone&Brand=google",
    )
    header("x-network-type", "WiFi")
    header("x-zse-93", "101_1_1.0")
    session.mobileAccessToken
        ?.takeIf { it.isNotBlank() }
        ?.let { accessToken ->
            val tokenType = session.mobileTokenType?.takeIf { it.isNotBlank() } ?: "bearer"
            header(HttpHeaders.Authorization, "$tokenType $accessToken")
        }
}

suspend fun HttpResponse.identitySuccessBody(operation: String): String = identitySuccessBody { operation }

suspend fun HttpResponse.identitySuccessBody(operation: () -> String): String {
    val body = bodyAsText()
    if (status == HttpStatusCode.OK) return body

    val serverMessage = runCatching {
        val json = ZhihuJson.json.parseToJsonElement(body).jsonObject
        json["error"]
            ?.jsonObject
            ?.get("message")
            ?.jsonPrimitive
            ?.content
            ?: json["message"]?.jsonPrimitive?.content
    }.getOrNull()
    val code = status.value
    throw ZhihuIdentityApiException(
        reason = {
            if (serverMessage != null) DomainStrings.identityActionFailed(operation(), serverMessage) else DomainStrings.identityActionHttp(operation(), code)
        },
        statusCode = code,
    )
}

@Serializable
data class ZhihuIdentityAccountListResponse(
    val data: List<ZhihuIdentityAccount> = emptyList(),
)

@Serializable
data class SwitchAccountRequest(
    @SerialName("target_user_id")
    val targetUserId: String,
)

@Serializable
data class ZhihuIdentityToken(
    val uid: String = "",
    val userId: Long? = null,
    val tokenType: String = "bearer",
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresIn: Long? = null,
    val cookie: Map<String, String> = emptyMap(),
    val expiresAt: Long? = null,
) {
    override fun toString(): String = "ZhihuIdentityToken([redacted])"
}

@Serializable
data class ZhihuIdentityProfile(
    val id: String = "",
    val name: String = "",
    val urlToken: String? = null,
    val userType: String = "",
    val avatarUrl: String? = null,
    val canCreateSubAccount: Boolean = false,
    val accountType: Int = 0,
    val subAccountControlStatus: Int = 0,
)

/** 候选 Cookie 只用于读取真实账号资料，不借用或写回活动会话。 */
internal suspend fun verifyCandidateSession(
    owner: ZhihuAccountClient,
    cookies: MutableMap<String, String>,
    userAgent: String,
    engine: HttpClientEngine,
): ZhihuAccountSession? {
    val client = createAccountHttpClient(
        cookies,
        userAgent,
        engine,
        onFailure = { record, _ -> owner.reportHttpFailure(record, ZhihuRequestIdentity.LoginCandidate(cookies)) },
    )
    return try {
        fetchVerifiedZhihuSession(client, cookies, userAgent)
    } finally {
        client.close()
    }
}

/** 只解析新身份并读取资料；账号选择和持久化由 Store 在归属检查后提交。 */
internal suspend fun resolveIdentityChange(
    owner: ZhihuAccountClient,
    oldSession: ZhihuAccountSession,
    body: String,
    expectedAccountId: String?,
    engine: HttpClientEngine,
): ZhihuIdentityChangeResult {
    val token = ZhihuJson.decodeJson<ZhihuIdentityToken>(ZhihuJson.json.parseToJsonElement(body))
    if (token.accessToken.isBlank()) throw DisplayFailure { DomainStrings.newAccountNoToken }
    if (token.cookie["z_c0"].isNullOrBlank()) throw DisplayFailure { DomainStrings.newAccountNoCookie }
    val newCookies = oldSession.cookies.toMutableMap().apply { putAll(token.cookie) }
    val client = createAccountHttpClient(
        newCookies,
        oldSession.userAgent,
        engine,
        onFailure = { record, _ -> owner.reportHttpFailure(record, ZhihuRequestIdentity.LoginCandidate(newCookies)) },
    )
    return try {
        val response = client.get("https://api.zhihu.com/people/self") {
            applyIdentityHeaders(
                oldSession.copy(
                    mobileAccessToken = token.accessToken,
                    mobileTokenType = token.tokenType,
                ),
            )
        }
        val rawProfile = ZhihuJson.json
            .parseToJsonElement(
                response.identitySuccessBody { DomainStrings.initializeAccount },
            ).jsonObject
        val profile = ZhihuJson.decodeJson<ZhihuIdentityProfile>(rawProfile)
        if (profile.id.isBlank() || profile.name.isBlank()) throw DisplayFailure { DomainStrings.serverProfileIncomplete }
        if (expectedAccountId != null && profile.id != expectedAccountId) throw DisplayFailure { DomainStrings.serverAccountMismatch }
        val nextSession = oldSession.copy(
            login = true,
            username = profile.name,
            cookies = newCookies,
            profile = ZhihuAccountProfileSnapshot(
                id = profile.id,
                name = profile.name,
                urlToken = profile.urlToken,
                userType = profile.userType,
                avatarUrl = profile.avatarUrl,
            ),
            self = rawProfile,
            mobileAccessToken = token.accessToken,
            mobileRefreshToken = token.refreshToken,
            mobileTokenType = token.tokenType,
            mobileTokenExpiresAt = token.expiresAt,
        )
        ZhihuIdentityChangeResult(
            account = ZhihuIdentityAccount(
                id = profile.id,
                urlToken = profile.urlToken,
                name = profile.name,
                avatarUrl = profile.avatarUrl,
                isActive = true,
                canCreateSubAccount = profile.canCreateSubAccount,
                accountType = profile.accountType,
                subAccountControlStatus = profile.subAccountControlStatus,
            ),
            session = nextSession,
        )
    } finally {
        client.close()
    }
}
