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

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.platform.macosContentAreaInsetState
import com.github.zly2006.zhihu.runtime.platform.macosUserMessages
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink

const val MACOS_USER_MESSAGE_HOST_TAG = "macos_user_message_host"

@Composable
fun MacosUserMessageHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    WindowUserMessageHost(
        modifier = modifier,
        snackbarModifier = Modifier
            .padding(start = macosContentAreaInsetState.value)
            .padding(16.dp)
            .testTag(MACOS_USER_MESSAGE_HOST_TAG),
    ) {
        val messages = rememberUserMessageSink()
        LaunchedEffect(messages) {
            macosUserMessages.collect { message -> messages.showMessage(message.text, message.duration) }
        }
        content()
    }
}
