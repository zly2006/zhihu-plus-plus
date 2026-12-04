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

import com.github.zly2006.zhihu.data.isZhihuRequestHost
import io.ktor.http.DEFAULT_PORT
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.util.AttributeKey

/** 仅用于在途请求归属，不序列化、不进入诊断记录，也不把凭据暴露到 toString。 */
sealed interface ZhihuRequestIdentity {
    class Authenticated internal constructor(
        private val owner: ZhihuAccountClient,
        session: ZhihuAccountSession,
    ) : ZhihuRequestIdentity {
        private val sessionCookie = session.cookies["z_c0"]
        private val accessToken = session.mobileAccessToken
        private val refreshToken = session.mobileRefreshToken

        internal fun matches(client: ZhihuAccountClient, session: ZhihuAccountSession): Boolean =
            owner === client &&
                session.login &&
                session.cookies["z_c0"] == sessionCookie &&
                session.mobileAccessToken == accessToken &&
                session.mobileRefreshToken == refreshToken

        internal fun matchesRequest(url: Url, headers: Headers): Boolean {
            if (url.protocol != URLProtocol.HTTPS ||
                !isZhihuRequestHost(url.host) ||
                (url.port != DEFAULT_PORT && url.port != URLProtocol.HTTPS.defaultPort) ||
                url.user != null ||
                url.password != null
            ) {
                return false
            }
            val sentCookies = headers
                .getAll(HttpHeaders.Cookie)
                .orEmpty()
                .flatMap { it.split(';') }
                .map(String::trim)
                .filter { it.startsWith("z_c0=") }
                .map { it.substringAfter('=') }
            val authorization = headers.getAll(HttpHeaders.Authorization).orEmpty()
            if (sentCookies.isEmpty() && authorization.isEmpty()) return false
            if (sentCookies.isNotEmpty() && (sessionCookie.isNullOrBlank() || sentCookies.singleOrNull() != sessionCookie)) return false
            if (authorization.isNotEmpty()) {
                val value = authorization.singleOrNull() ?: return false
                if (!url.host.equals("api.zhihu.com", ignoreCase = true) ||
                    accessToken.isNullOrBlank() ||
                    !value.startsWith("Bearer ", ignoreCase = true) ||
                    value.substring(7) != accessToken
                ) {
                    return false
                }
            }
            return true
        }
    }

    class LoginCandidate(
        cookies: Map<String, String>,
    ) : ZhihuRequestIdentity {
        internal val cookies = cookies.toMap()
    }

    data object Unauthenticated : ZhihuRequestIdentity
}

internal val requestIdentityKey = AttributeKey<ZhihuRequestIdentity>("ZhihuRequestIdentity")
