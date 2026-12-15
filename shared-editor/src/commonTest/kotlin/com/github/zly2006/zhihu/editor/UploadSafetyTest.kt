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
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertIs

class UploadSafetyTest {
    @Test
    fun rejectedApplicationMustNotSendTheImageEvenWithUploadCredentials() = runTest {
        val engine = MockEngine { request ->
            if (request.method == HttpMethod.Post && request.url.encodedPath == "/images") {
                respond(
                    """
                    {
                      "success": false,
                      "upload_file": {"image_id": "123", "state": 2},
                      "upload_token": {"access_id": "fixture", "access_key": "fixture", "access_token": "fixture"}
                    }
                    """.trimIndent(),
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            } else {
                respond("", HttpStatusCode.Forbidden)
            }
        }
        ZhihuAccountStore(null, engine, isBrowserPlatform = false).use { store ->
            store.replaceSession(
                ZhihuAccountSession(
                    login = true,
                    username = "fixture",
                    cookies = mapOf("z_c0" to "fixture", "d_c0" to "fixture", "__zse_ck" to "fixture"),
                ),
            )
            val environment = object : ZhihuApiEnvironment {
                override val accountClient = store.client

                override suspend fun handleFetchFailure(tag: String?, error: Exception) = throw error
            }
            val failure = assertFails {
                uploadZhihuImage(
                    environment,
                    "private image".encodeToByteArray(),
                    "image/png",
                    "photo.png",
                    ZhihuImageUploadSource.Comment,
                )
            }
            assertEquals(listOf("/images"), engine.requestHistory.map { it.url.encodedPath })
            assertIs<DisplayFailure>(failure)
        }
    }
}
