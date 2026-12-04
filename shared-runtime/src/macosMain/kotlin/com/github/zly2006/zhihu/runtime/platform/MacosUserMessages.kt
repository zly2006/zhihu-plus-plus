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

import com.github.zly2006.zhihu.platform.UserMessageDuration
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

data class MacosUserMessage(
    val text: String,
    val duration: UserMessageDuration,
)

private val macosUserMessageQueue = Channel<MacosUserMessage>(capacity = Channel.UNLIMITED)

/** 非组合式的平台回调向当前消息宿主投递，不暴露队列的写入或关闭能力。 */
val macosUserMessages: Flow<MacosUserMessage> = macosUserMessageQueue.receiveAsFlow()

fun showMacosUserMessage(
    message: String,
    duration: UserMessageDuration = UserMessageDuration.Short,
) {
    println(message)
    check(macosUserMessageQueue.trySend(MacosUserMessage(message, duration)).isSuccess) {
        "macOS user message queue is unavailable"
    }
}
