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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal object AndroidReadingPlayerBridge {
    data class StartRequest(
        val owner: ZhihuAccountClient,
        val request: ReadingStartRequest,
    )

    val state: StateFlow<ReadingPlayerState>
        field = MutableStateFlow(ReadingPlayerState())

    @Volatile
    private var pendingStartRequest: StartRequest? = null

    fun start(
        context: Context,
        owner: ZhihuAccountClient,
        request: ReadingStartRequest,
    ) {
        synchronized(this) {
            if (!owner.isCurrent) return
            pendingStartRequest = StartRequest(owner, request)
        }
        ContextCompat.startForegroundService(
            context,
            ContentReadingService.commandIntent(context, ContentReadingService.ACTION_START),
        )
    }

    @Synchronized
    fun consumeStartRequest(): StartRequest? = pendingStartRequest.also {
        pendingStartRequest = null
    }

    fun publish(state: ReadingPlayerState) {
        this.state.value = state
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

    override fun playAt(index: Int) {
        if (!owner.isCurrent) return
        context.startService(
            ContentReadingService
                .commandIntent(context, ContentReadingService.ACTION_PLAY_AT)
                .putExtra(ContentReadingService.EXTRA_INDEX, index),
        )
    }

    override fun setPlaybackSpeed(speed: Float) {
        if (!owner.isCurrent) return
        context.startService(
            ContentReadingService
                .commandIntent(context, ContentReadingService.ACTION_SET_PLAYBACK_SPEED)
                .putExtra(ContentReadingService.EXTRA_PLAYBACK_SPEED, speed),
        )
    }

    override fun stop() = send(ContentReadingService.ACTION_STOP)

    private fun send(action: String) {
        if (!owner.isCurrent) return
        context.startService(ContentReadingService.commandIntent(context, action))
    }
}

@Composable
actual fun rememberReadingPlayerController(): ReadingPlayerController? {
    val context = LocalContext.current
    val owner = rememberZhihuAccountStore().client
    val state = AndroidReadingPlayerBridge.state.collectAsState()
    return remember(context, owner, state) {
        AndroidReadingPlayerController(context, owner, state)
    }
}

actual val isReadingPlayerSupported: Boolean = true

@Composable
actual fun ReadingPlayerHost(content: @Composable () -> Unit) = content()
