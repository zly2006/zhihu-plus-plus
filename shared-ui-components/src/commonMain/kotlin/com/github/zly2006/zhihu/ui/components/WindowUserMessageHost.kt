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

package com.github.zly2006.zhihu.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.runtime.account.LocalZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.LocalWindowUserMessagesOrNull
import kotlinx.coroutines.launch

/** 消息归当前窗口和账号；切换账号仅销毁队列，窗口层共享同一个呈现状态。 */
@Composable
fun WindowUserMessageHost(
    modifier: Modifier = Modifier,
    snackbarModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val (host, sink) = key(LocalZhihuAccountStore.current?.client) {
        val scope = rememberCoroutineScope()
        val host = remember { AppSnackbarHostState() }
        val sink = remember(host, scope) {
            object : UserMessageSink {
                override fun showShortMessage(message: String) {
                    scope.launch { host.showSnackbar(message, duration = SnackbarDuration.Short) }
                }

                override fun showLongMessage(message: String) {
                    scope.launch { host.showSnackbar(message, duration = SnackbarDuration.Long) }
                }
            }
        }
        host to sink
    }
    CompositionLocalProvider(LocalWindowUserMessagesOrNull provides sink) {
        AppSnackbarHost(host, modifier, snackbarModifier, content)
    }
}
