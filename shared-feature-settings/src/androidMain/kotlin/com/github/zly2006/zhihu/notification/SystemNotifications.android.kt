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

package com.github.zly2006.zhihu.notification

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.github.zly2006.zhihu.account.androidZhihuAccountStore
import com.github.zly2006.zhihu.i18n.AppLocale
import com.github.zly2006.zhihu.i18n.NotificationsStrings
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink

@Composable
actual fun rememberSystemNotificationControl(): SystemNotificationControl {
    val context = LocalContext.current
    val userMessages = rememberUserMessageSink()
    val runtime = remember(context) { androidSystemNotifications(context) }
    val accountClient = androidZhihuAccountStore(context).client
    LaunchedEffect(runtime, AppLocale.current) { runtime.refresh() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        runtime.refresh()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { runtime.refresh() }
    return remember(context, runtime, permission, accountClient, userMessages) {
        object : SystemNotificationControl {
            override val status = runtime.status

            override fun setTypeEnabled(type: NotificationType, enabled: Boolean) {
                if (runtime.setTypeEnabled(type, enabled, accountClient) &&
                    enabled &&
                    Build.VERSION.SDK_INT >= 33 &&
                    !runtime.status.value.permissionGranted
                ) {
                    launchSystemUi(NotificationsStrings::permissionRequestFailed) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            override fun openSystemSettings() {
                launchSystemUi(NotificationsStrings::systemSettingsFailed) {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }

            private fun launchSystemUi(message: () -> String, launch: () -> Unit) {
                try {
                    launch()
                } catch (_: ActivityNotFoundException) {
                    userMessages.showShortMessage(message())
                } catch (_: SecurityException) {
                    userMessages.showShortMessage(message())
                }
            }
        }
    }
}
