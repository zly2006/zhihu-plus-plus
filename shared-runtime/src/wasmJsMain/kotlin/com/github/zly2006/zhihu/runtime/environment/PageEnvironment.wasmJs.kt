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

package com.github.zly2006.zhihu.runtime.environment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.notification.NotificationSettingsStore
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberNotificationSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.runtime.platform.writeClipboard
import com.github.zly2006.zhihu.viewmodel.NotificationEnvironment
import com.github.zly2006.zhihu.viewmodel.PageEnvironment
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.filter.FilterableContent
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
actual fun rememberNotificationEnvironment(settingsStore: NotificationSettingsStore): NotificationEnvironment {
    val pagination = rememberPageEnvironment(allowGuestAccess = false)
    return remember(pagination, settingsStore) {
        object : NotificationEnvironment, PaginationEnvironment by pagination {
            override val notificationSettingsStore = settingsStore
        }
    }
}

@Composable
actual fun rememberPageEnvironment(allowGuestAccess: Boolean): PageEnvironment {
    val owner = rememberZhihuAccountStore().client
    val notifications = rememberNotificationSettingsStore()
    val messages = rememberUserMessageSink()
    val settings = rememberSettingsStore()
    return remember(owner, notifications, allowGuestAccess, messages, settings) {
        WebPageEnvironment(notifications, owner, allowGuestAccess, messages, settings)
    }
}

private class WebPageEnvironment(
    override val notificationSettingsStore: NotificationSettingsStore,
    accountClient: ZhihuAccountClient,
    allowGuestAccess: Boolean,
    private val userMessages: UserMessageSink,
    settings: SettingsStore,
) : StoredPageEnvironment(accountClient, allowGuestAccess, settings),
    NotificationEnvironment {
    override fun showNlpBlockedMessage(blocked: Collection<FilterableContent>) {
        if (blocked.isNotEmpty()) userMessages.showShortMessage(DomainStrings.semanticItemsBlocked(blocked.size, blocked.first().title.take(10)))
    }

    override suspend fun setPlainTextClipboard(label: String, text: String): Unit = suspendCancellableCoroutine { continuation ->
        writeClipboard(text) { copied ->
            if (continuation.isActive) {
                if (copied) {
                    continuation.resume(Unit)
                } else {
                    continuation.resumeWithException(IllegalStateException(DomainStrings.clipboardDenied))
                }
            }
        }
    }
}
