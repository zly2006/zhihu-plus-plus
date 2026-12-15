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

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.runtime.platform.androidUserMessageSink

@Composable
internal actual fun rememberVoiceCommentPlayer(): VoiceCommentPlayer {
    val context = LocalContext.current.applicationContext
    val player = remember(context) { AndroidVoiceCommentPlayer(context) }
    DisposableEffect(player) {
        onDispose(player::stop)
    }
    return player
}

private class AndroidVoiceCommentPlayer(
    private val context: Context,
) : VoiceCommentPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private val userMessages = androidUserMessageSink(context)

    override var playingUrl by mutableStateOf<String?>(null)
        private set

    override val isSupported: Boolean = true

    override fun toggle(url: String) {
        if (playingUrl == url) {
            stop()
            return
        }
        stop()
        if (url.isBlank()) return

        try {
            val player = MediaPlayer()
            mediaPlayer = player
            player.setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            if (url.startsWith("/") || url.startsWith("file:")) {
                player.setDataSource(url.removePrefix("file:"))
            } else {
                player.setDataSource(context, Uri.parse(url))
            }
            player.setOnPreparedListener { prepared ->
                if (mediaPlayer !== prepared) return@setOnPreparedListener
                try {
                    prepared.start()
                } catch (_: IllegalStateException) {
                    playbackFailed()
                }
            }
            player.setOnCompletionListener { if (mediaPlayer === it) stop() }
            player.setOnErrorListener { failed, _, _ ->
                if (mediaPlayer === failed) playbackFailed()
                true
            }
            // 缓冲时再次点击同一条语音也应取消播放。
            playingUrl = url
            player.prepareAsync()
        } catch (_: Exception) {
            playbackFailed()
        }
    }

    private fun playbackFailed() {
        stop()
        userMessages.showShortMessage(CommentsStrings.voicePlaybackFailed)
    }

    override fun stop() {
        val player = mediaPlayer ?: return
        mediaPlayer = null
        playingUrl = null
        player.setOnPreparedListener(null)
        player.setOnCompletionListener(null)
        player.setOnErrorListener(null)
        player.release()
    }
}
