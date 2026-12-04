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

package com.github.zly2006.zhihu.runtime.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalWithComputedDefaultOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.github.zly2006.zhihu.platform.RetainedUserMessageSink
import com.github.zly2006.zhihu.platform.UserMessageDuration
import com.github.zly2006.zhihu.platform.UserMessageSink

/** Android 的无宿主页面仍可使用系统消息。 */
val LocalWindowUserMessagesOrNull = staticCompositionLocalOf<UserMessageSink?> { null }

/** 消息能力由当前窗口提供，平台实现只读取，不拥有界面或窗口生命周期。 */
val LocalWindowUserMessages = compositionLocalWithComputedDefaultOf {
    checkNotNull(LocalWindowUserMessagesOrNull.currentValue) { "当前窗口未安装消息宿主" }
}

class WindowBoundUserMessageSink : RetainedUserMessageSink {
    private var hosted: UserMessageSink? = null
    private var bindingGeneration = 0L
    private var closed = false

    override fun bind(sink: UserMessageSink): AutoCloseable {
        check(!closed)
        val generation = ++bindingGeneration
        hosted = sink
        return AutoCloseable { if (bindingGeneration == generation) hosted = null }
    }

    override fun showShortMessage(message: String) = showMessage(message, UserMessageDuration.Short)

    override fun showLongMessage(message: String) = showMessage(message, UserMessageDuration.Long)

    override fun showMessage(message: String, duration: UserMessageDuration) {
        hosted?.showMessage(message, duration)
    }

    override fun close() {
        closed = true
        hosted = null
    }
}

@Composable
expect fun rememberUserMessageSink(): UserMessageSink

/** 工厂只捕获可跨窗口的资源；每个业务所有者持有并关闭自己的绑定句柄。 */
@Composable
expect fun rememberRetainedUserMessageSinkFactory(): () -> RetainedUserMessageSink
