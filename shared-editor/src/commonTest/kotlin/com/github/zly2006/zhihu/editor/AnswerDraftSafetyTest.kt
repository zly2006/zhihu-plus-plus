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

package com.github.zly2006.zhihu.editor

import com.github.zly2006.zhihu.account.ZhihuAccountSession
import com.github.zly2006.zhihu.account.ZhihuAccountStore
import com.github.zly2006.zhihu.util.HttpStatusException
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AnswerDraftSafetyTest {
    @Test
    fun httpErrorCannotBeReadAsAnEmptyCloudDraft() = runTest {
        val engine = MockEngine {
            respond(
                """{"error":{"message":"unavailable"}}""",
                status = HttpStatusCode.ServiceUnavailable,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        ZhihuAccountStore(null, engine, isBrowserPlatform = false).use { store ->
            store.replaceSession(
                ZhihuAccountSession(
                    login = true,
                    username = "fixture",
                    cookies = mapOf("z_c0" to "fixture", "d_c0" to "fixture", "__zse_ck" to "fixture"),
                ),
            )
            val failure = assertFailsWith<HttpStatusException> { ZhihuAnswerDraftApi(store.client).load(12345) }
            assertEquals(HttpStatusCode.ServiceUnavailable, failure.status)
        }
    }
}
