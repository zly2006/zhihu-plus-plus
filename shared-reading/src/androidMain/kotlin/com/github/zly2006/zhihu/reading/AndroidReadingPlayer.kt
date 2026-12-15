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

package com.github.zly2006.zhihu.reading

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.i18n.ReadingStrings
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// 点按后可能先切到后台。只在调用系统服务的边界处理启动限制，不重试用户命令。
internal inline fun Context.tryReadingServiceCall(call: () -> Boolean): Boolean {
    val accepted = try {
        call()
    } catch (_: IllegalStateException) {
        false
    } catch (_: SecurityException) {
        false
    }
    if (!accepted) Toast.makeText(this, ReadingStrings.playbackServiceUnavailable, Toast.LENGTH_SHORT).show()
    return accepted
}

internal object AndroidReadingPlayerBridge {
    data class StartRequest(
        val owner: ZhihuAccountClient,
        val request: ReadingStartRequest,
    )

    data class Playback(
        val owner: ZhihuAccountClient,
        val state: ReadingPlayerState,
    )

    val playback: StateFlow<Playback?>
        field = MutableStateFlow<Playback?>(null)

    @Volatile
    private var pendingStartRequest: StartRequest? = null

    fun start(
        context: Context,
        owner: ZhihuAccountClient,
        request: ReadingStartRequest,
    ) {
        val pending = StartRequest(owner, request)
        synchronized(this) {
            if (!owner.isCurrent) return
            pendingStartRequest = pending
        }
        var accepted = false
        try {
            val intent = ContentReadingService.commandIntent(context, ContentReadingService.ACTION_START)
            accepted = context.tryReadingServiceCall { context.startForegroundService(intent) != null }
        } finally {
            if (!accepted) {
                synchronized(this) {
                    if (pendingStartRequest === pending) pendingStartRequest = null
                }
            }
        }
    }

    @Synchronized
    fun consumeStartRequest(): StartRequest? = pendingStartRequest.also {
        pendingStartRequest = null
    }

    fun publish(owner: ZhihuAccountClient?, state: ReadingPlayerState) {
        if (owner != null && !owner.isCurrent) return
        playback.value = owner?.let { Playback(it, state) }
    }
}

private class AndroidReadingPlayerController(
    private val context: Context,
    private val owner: ZhihuAccountClient,
    override val state: State<ReadingPlayerState>,
) : ReadingPlayerController {
    override fun start(request: ReadingStartRequest) {
        if (request.queue.isEmpty()) return
        AndroidReadingPlayerBridge.start(context, owner, request)
    }

    override fun togglePlayPause() = send(ContentReadingService.ACTION_TOGGLE)

    override fun playPrevious() = send(ContentReadingService.ACTION_PREVIOUS)

    override fun playNext() = send(ContentReadingService.ACTION_NEXT)

    override fun playAt(index: Int) = send(ContentReadingService.ACTION_PLAY_AT) {
        putExtra(ContentReadingService.EXTRA_INDEX, index)
    }

    override fun setPlaybackSpeed(speed: Float) = send(ContentReadingService.ACTION_SET_PLAYBACK_SPEED) {
        putExtra(ContentReadingService.EXTRA_PLAYBACK_SPEED, speed)
    }

    override fun stop() = send(ContentReadingService.ACTION_STOP)

    private fun send(action: String, configure: Intent.() -> Unit = {}) {
        if (!owner.isCurrent) return
        val intent = ContentReadingService.commandIntent(context, action).apply(configure)
        context.tryReadingServiceCall { context.startService(intent) != null }
    }
}

@Composable
actual fun rememberReadingPlayerController(): ReadingPlayerController? {
    val context = LocalContext.current
    val owner = rememberZhihuAccountStore().client
    val playback = AndroidReadingPlayerBridge.playback.collectAsState()
    return remember(context, owner, playback) {
        // 界面可能先于服务切换账号，不能短暂显示旧队列或沿用它的控制状态。
        val idle = ReadingPlayerState()
        val state = derivedStateOf { playback.value?.takeIf { it.owner === owner && owner.isCurrent }?.state ?: idle }
        AndroidReadingPlayerController(context, owner, state)
    }
}

actual val isReadingPlayerSupported: Boolean = true

@Composable
actual fun ReadingPlayerHost(content: @Composable () -> Unit) = content()
