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
import com.github.zly2006.zhihu.notification.nativeNotificationSettingsStore
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.platform.platformSettingsStore
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.copyNativePlainText
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.viewmodel.NotificationEnvironment
import com.github.zly2006.zhihu.viewmodel.PageEnvironment
import com.github.zly2006.zhihu.viewmodel.filter.FilterableContent

@Composable
actual fun rememberNotificationEnvironment(
    settingsStore: NotificationSettingsStore,
): NotificationEnvironment {
    val owner = rememberZhihuAccountStore().client
    return remember(settingsStore, owner) { NativePageEnvironment(notificationSettingsStore = settingsStore, accountClient = owner) }
}

@Composable
actual fun rememberPageEnvironment(allowGuestAccess: Boolean): PageEnvironment {
    val owner = rememberZhihuAccountStore().client
    val messages = rememberUserMessageSink()
    val settings = rememberSettingsStore()
    return remember(allowGuestAccess, owner, messages, settings) {
        NativePageEnvironment(accountClient = owner, allowGuestAccess = allowGuestAccess, userMessages = messages, settings = settings)
    }
}

internal class NativePageEnvironment(
    override val notificationSettingsStore: NotificationSettingsStore = nativeNotificationSettingsStore(),
    accountClient: ZhihuAccountClient,
    allowGuestAccess: Boolean = false,
    private val userMessages: UserMessageSink? = null,
    settings: SettingsStore = platformSettingsStore(),
) : StoredPageEnvironment(accountClient, allowGuestAccess, settings),
    NotificationEnvironment {
    override fun showNlpBlockedMessage(blocked: Collection<FilterableContent>) {
        if (blocked.isNotEmpty()) userMessages?.showShortMessage(DomainStrings.semanticItemsBlocked(blocked.size, blocked.first().title.take(10)))
    }

    override suspend fun setPlainTextClipboard(label: String, text: String) {
        check(copyNativePlainText(text)) { DomainStrings.clipboardDenied }
    }
}
