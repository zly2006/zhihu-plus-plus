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

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.annotation.MainThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.github.zly2006.zhihu.platform.RetainedUserMessageSink
import com.github.zly2006.zhihu.platform.UserMessageDuration
import com.github.zly2006.zhihu.platform.UserMessageSink

fun androidUserMessageSink(context: Context): UserMessageSink = AndroidWindowMessageSink(context)

/** 宿主仅在界面活跃时绑定；否则只使用应用 Context 显示 Toast。 */
@MustUseReturnValues
class AndroidWindowMessageSink(
    context: Context,
) : RetainedUserMessageSink {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var hosted: UserMessageSink? = null
    private var bindingGeneration = 0L
    private var closed = false

    @MainThread
    override fun bind(sink: UserMessageSink): AutoCloseable {
        check(!closed)
        val generation = ++bindingGeneration
        hosted = sink
        return AutoCloseable { if (bindingGeneration == generation) hosted = null }
    }

    @MainThread
    override fun close() {
        closed = true
        hosted = null
    }

    override fun showShortMessage(message: String) = showMessage(message, UserMessageDuration.Short)

    override fun showLongMessage(message: String) = showMessage(message, UserMessageDuration.Long)

    override fun showMessage(message: String, duration: UserMessageDuration) {
        fun deliver() {
            if (closed) return
            val sink = hosted
            if (sink != null) {
                sink.showMessage(message, duration)
            } else {
                val toastDuration = if (duration == UserMessageDuration.Long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
                Toast.makeText(appContext, message, toastDuration).show()
            }
        }

        if (Looper.myLooper() == mainHandler.looper) deliver() else mainHandler.post { deliver() }
    }
}

@Composable
actual fun rememberRetainedUserMessageSinkFactory(): () -> RetainedUserMessageSink {
    val context = LocalContext.current.applicationContext
    return remember(context) { { AndroidWindowMessageSink(context) } }
}

@Composable
actual fun rememberUserMessageSink(): UserMessageSink {
    LocalWindowUserMessagesOrNull.current?.let { return it }
    val context = LocalContext.current.applicationContext
    return remember(context) { androidUserMessageSink(context) }
}
