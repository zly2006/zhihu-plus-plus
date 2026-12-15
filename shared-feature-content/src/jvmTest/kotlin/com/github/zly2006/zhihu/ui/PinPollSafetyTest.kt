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

package com.github.zly2006.zhihu.ui

import com.github.zly2006.zhihu.account.ZhihuAccountSession
import com.github.zly2006.zhihu.account.ZhihuAccountStore
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.viewmodel.ContentLoadEnvironment
import com.github.zly2006.zhihu.viewmodel.FeedDisplaySettings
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PinPollSafetyTest {
    @Test
    fun votingDoesNotLikeThePostOnBehalfOfTheUser() = runTest {
        val engine = MockEngine { request ->
            if (request.method == HttpMethod.Get) {
                respond(
                    """
                    {
                      "id": "123", "like_count": 40,
                      "author": {
                        "id": "author", "name": "Author", "gender": 0, "avatar_url": "", "headline": "",
                        "is_advertiser": false, "is_org": false, "type": "people", "url": "", "url_token": "author", "user_type": "people"
                      },
                      "bottom_poll": {"voting": {"id": "555", "options": [{"id": "1"}, {"id": "2"}]}}
                    }
                    """.trimIndent(),
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            } else {
                respond("", HttpStatusCode.NoContent)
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
            val environment = object : ContentLoadEnvironment {
                override val accountClient = store.client
                override val historyRecordingEnabled = false

                override fun feedDisplaySettings() = FeedDisplaySettings()

                override suspend fun recordHistoryVisit(destination: NavDestination) = Unit

                override suspend fun recordContentOpenEvent(destination: NavDestination, questionId: Long?, openFrom: String) = Unit

                override suspend fun openedAnswerIds(ids: List<Long>) = emptySet<Long>()

                override suspend fun handleFetchFailure(tag: String?, error: Exception): Unit = throw error
            }
            val page = PinScreenData(Pin(123))
            page.load(environment)
            page.submitPollVote(environment, "555", "2")

            val result = requireNotNull(
                page.content.value
                    ?.bottomPoll
                    ?.voting,
            )
            assertTrue(result.isVoted)
            assertEquals("2", result.options.single { it.isSelected }.id)
            val write = engine.requestHistory.single { it.method != HttpMethod.Get }
            assertEquals(HttpMethod.Post, write.method)
            assertEquals("/api/v4/polls/555", write.url.encodedPath)
            assertFalse(page.isLiked.value)
            assertEquals(40, page.likeCount.intValue)
        }
    }
}
