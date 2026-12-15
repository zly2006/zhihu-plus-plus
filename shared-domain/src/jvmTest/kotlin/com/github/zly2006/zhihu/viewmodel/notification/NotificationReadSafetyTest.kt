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

package com.github.zly2006.zhihu.viewmodel.notification

import com.github.zly2006.zhihu.account.ZhihuAccountSession
import com.github.zly2006.zhihu.account.ZhihuAccountStore
import com.github.zly2006.zhihu.viewmodel.MobileHomeFeedEnvironment
import com.github.zly2006.zhihu.viewmodel.messaging.ConversationViewModel
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class NotificationReadSafetyTest {
    @Test
    fun rejectedReadCannotWithdrawSystemNotifications() = runTest {
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("https://api.zhihu.com/notifications/v3/timeline/entry/comment/actions/readall", request.url.toString())
            respond("""{"success":false}""", headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
        }
        ZhihuAccountStore(null, engine, isBrowserPlatform = false).use { store ->
            store.replaceSession(
                ZhihuAccountSession(
                    login = true,
                    username = "fixture",
                    cookies = mapOf("z_c0" to "fixture", "d_c0" to "fixture", "__zse_ck" to "fixture"),
                ),
            )
            val environment = object : MobileHomeFeedEnvironment {
                override val accountClient = store.client

                override suspend fun handleFetchFailure(tag: String?, error: Exception): Unit = throw error
            }
            val page = ConversationViewModel()
            page.categoryUnreadCounts[MobileNotificationCategory.Comment] = 2
            var withdrawn = false
            store.observeNotificationReadAll { _, _ -> { withdrawn = true } }.use {
                val success = page.markAllAsRead(environment)
                assertEquals(1, engine.requestHistory.size)
                assertFalse(withdrawn)
                assertFalse(success)
                assertEquals(2, page.unreadCount)
            }
        }
    }
}
