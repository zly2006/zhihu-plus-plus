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
import com.github.zly2006.zhihu.util.DisplayFailure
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
        draftStore(HttpStatusCode.ServiceUnavailable).use { store ->
            val failure = assertFailsWith<HttpStatusException> { ZhihuAnswerDraftApi(store.client).load(12345) }
            assertEquals(HttpStatusCode.ServiceUnavailable, failure.status)
        }
    }

    @Test
    fun rejectedDraftIsNeitherAnEmptyDraftNorASuccessfulSave() = runTest {
        draftStore(HttpStatusCode.OK).use { store ->
            val api = ZhihuAnswerDraftApi(store.client)
            assertFailsWith<DisplayFailure> { api.load(12345) }
            assertFailsWith<DisplayFailure> { api.save(12345, null, "<p>fixture</p>", false, null) }
        }
    }

    @Test
    fun editingAnAnswerRequiresItsOwnPublishReceipt() = runTest {
        val receipt = """{"message":"success","data":{"result":"{\"publish\":{\"id\":6789}}"}}"""
        draftStore(HttpStatusCode.OK, receipt).use { store ->
            val api = ZhihuAnswerDraftApi(store.client)
            assertFailsWith<DisplayFailure> { api.publish(12345, 6788, "<p>fixture</p>", false) }
            assertEquals(6789L, api.publish(12345, 6789, "<p>fixture</p>", false))
        }
    }

    private fun draftStore(
        status: HttpStatusCode,
        body: String = """{"error":{"message":"unavailable"}}""",
    ): ZhihuAccountStore {
        val engine = MockEngine {
            respond(
                body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        return ZhihuAccountStore(null, engine, isBrowserPlatform = false).apply {
            replaceSession(
                ZhihuAccountSession(
                    login = true,
                    username = "fixture",
                    cookies = mapOf("z_c0" to "fixture", "d_c0" to "fixture", "__zse_ck" to "fixture", "_xsrf" to "fixture"),
                ),
            )
        }
    }
}
