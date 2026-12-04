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

import android.app.AlertDialog
import android.content.ClipData
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.account.ZhihuLoginRequiredException
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.notification.NotificationSettingsStore
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.androidSettingsStore
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.androidUserMessageSink
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.util.HttpStatusException
import com.github.zly2006.zhihu.util.clipboardManager
import com.github.zly2006.zhihu.viewmodel.NotificationEnvironment
import com.github.zly2006.zhihu.viewmodel.PageEnvironment
import com.github.zly2006.zhihu.viewmodel.filter.FilterableContent
import com.github.zly2006.zhihu.viewmodel.zhihuFetchFailureMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class AndroidPageEnvironment(
    private val context: Context,
    override val allowGuestAccess: Boolean,
    accountClient: ZhihuAccountClient,
    settings: SettingsStore = androidSettingsStore(context),
) : StoredPageEnvironment(accountClient, allowGuestAccess, settings) {
    private val userMessageSink by lazy { androidUserMessageSink(context) }

    override fun showNlpBlockedMessage(blocked: Collection<FilterableContent>) {
        if (blocked.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            userMessageSink.showShortMessage(DomainStrings.semanticItemsBlocked(blocked.size, blocked.first().title.take(10)))
        }
    }

    override suspend fun handleFetchFailure(
        tag: String?,
        error: Exception,
    ) {
        Log.e(tag, "Failed to fetch feeds")
        if (error is ZhihuLoginRequiredException || (error is HttpStatusException && error.status.value in setOf(401, 403))) return
        userMessageSink.showShortMessage(DomainStrings.loadFailed(zhihuFetchFailureMessage(error)))
    }

    override suspend fun handleMobileHomeFeedFailure(error: Exception) {
        Log.e("AndroidHomeFeedViewModel", "Failed to fetch feeds", error)
        userMessageSink.showShortMessage(DomainStrings.mobileFeedFailed(error.message.orEmpty()))
    }

    override suspend fun showLocalRecommendationDatabaseError() {
        withContext(Dispatchers.Main) {
            AlertDialog
                .Builder(context)
                .setTitle(DomainStrings.databaseError)
                .setMessage(DomainStrings.localDatabaseUnavailable)
                .setPositiveButton(DomainStrings.confirm) { dialog, _ -> dialog.dismiss() }
                .show()
        }
    }

    override suspend fun setPlainTextClipboard(
        label: String,
        text: String,
    ) {
        context.clipboardManager.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}

internal class AndroidNotificationEnvironment(
    context: Context,
    allowGuestAccess: Boolean,
    override val notificationSettingsStore: NotificationSettingsStore,
    accountClient: ZhihuAccountClient,
) : AndroidPageEnvironment(context, allowGuestAccess, accountClient),
    NotificationEnvironment

@Composable
actual fun rememberNotificationEnvironment(
    settingsStore: NotificationSettingsStore,
): NotificationEnvironment {
    val context = LocalContext.current
    val owner = rememberZhihuAccountStore().client
    return remember(context, settingsStore, owner) {
        AndroidNotificationEnvironment(context, false, settingsStore, owner)
    }
}

@Composable
actual fun rememberPageEnvironment(allowGuestAccess: Boolean): PageEnvironment {
    val context = LocalContext.current
    val owner = rememberZhihuAccountStore().client
    val settings = rememberSettingsStore()
    return remember(context, allowGuestAccess, owner, settings) { AndroidPageEnvironment(context, allowGuestAccess, owner, settings) }
}
