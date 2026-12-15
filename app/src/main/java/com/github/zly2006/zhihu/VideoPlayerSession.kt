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

package com.github.zly2006.zhihu

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import com.github.zly2006.zhihu.platform.AudioActivityCoordinator
import com.github.zly2006.zhihu.platform.AudioActivityLease
import com.github.zly2006.zhihu.platform.androidSettingsStore

internal enum class Playback { Preparing, Playing, Paused, Ended, Failed }

/** 只在页面可见且画面已挂载时持有播放器。手动暂停和音频被抢占后，重建画面不能自动开播。 */
internal class VideoPlayerSession(
    private val context: Context,
    private val url: String,
    videoId: Long,
) : TextureView.SurfaceTextureListener {
    private val settings = androidSettingsStore(context)
    private val progressKey = if (videoId > 0) "video_progress_$videoId" else null
    private var visible = false
    private var texture: SurfaceTexture? = null
    private var player: MediaPlayer? = null
    private var audio: AudioActivityLease? = null
    private var playWhenReady = true
    private var appliedSpeed = 1f

    var playback by mutableStateOf(Playback.Preparing)
        private set
    var position by mutableLongStateOf(progressKey?.let { settings.getLong(it, 0) } ?: 0)
        private set
    var duration by mutableLongStateOf(0L)
        private set
    var aspectRatio by mutableFloatStateOf(16f / 9f)
        private set
    var speed by mutableFloatStateOf(1f)
        private set

    fun start() {
        visible = true
        prepare()
    }

    fun stop() {
        visible = false
        release()
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (surface !== texture) release()
        texture = surface
        prepare()
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        if (surface === texture) detach()
        return true
    }

    fun detach() {
        texture = null
        release()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}

    private fun prepare() {
        val surface = texture ?: return
        if (!visible || player != null || playback == Playback.Failed) return
        try {
            val next = MediaPlayer()
            player = next
            appliedSpeed = 1f
            next.setOnErrorListener { failed, _, _ ->
                if (failed === player) fail()
                true
            }
            next.setDataSource(context, url.toUri())
            val output = Surface(surface)
            try {
                next.setSurface(output)
            } finally {
                output.release()
            }
            next.setOnVideoSizeChangedListener { source, width, height ->
                if (source === player && width > 0 && height > 0) aspectRatio = width.toFloat() / height
            }
            next.setOnPreparedListener { ready ->
                if (ready !== player) return@setOnPreparedListener
                try {
                    duration = ready.duration.toLong().coerceAtLeast(0)
                    if (position !in 0 until duration) position = 0
                    if (position > 0) ready.seekTo(position.toInt())
                    playback = Playback.Paused
                    if (playWhenReady) play(ready)
                } catch (_: IllegalStateException) {
                    fail()
                }
            }
            next.setOnCompletionListener { completed ->
                if (completed !== player) return@setOnCompletionListener
                playback = Playback.Ended
                playWhenReady = false
                position = duration
                releaseAudio()
                progressKey?.let(settings::remove)
            }
            next.prepareAsync()
        } catch (_: Exception) {
            fail()
        }
    }

    private fun releaseAudio() {
        audio?.close()
        audio = null
    }

    private fun release() {
        val active = player ?: return
        if (playback == Playback.Playing || playback == Playback.Paused) {
            readPosition()
            if (progressKey != null && position > 1000 && duration > 0) {
                if (duration - position > 3000) settings.putLong(progressKey, position) else settings.remove(progressKey)
            }
        }
        player = null
        releaseAudio()
        active.release()
        if (playback != Playback.Failed) playback = Playback.Preparing
    }

    private fun fail() {
        playback = Playback.Failed
        release()
    }

    fun retry() {
        playWhenReady = true
        speed = 1f
        playback = Playback.Preparing
        prepare()
    }

    private fun play(active: MediaPlayer): Boolean {
        audio = AudioActivityCoordinator.acquirePlayback(onInterrupted = { pause() })
        playWhenReady = audio != null
        if (!playWhenReady) return false
        if (playback == Playback.Ended) active.seekTo(0)
        active.start()
        playback = Playback.Playing
        applySpeed(speed)
        return true
    }

    private fun pause(): Boolean {
        playWhenReady = false
        releaseAudio()
        return try {
            player?.pause()
            playback = Playback.Paused
            readPosition()
            true
        } catch (_: IllegalStateException) {
            fail()
            false
        }
    }

    fun toggle(): Boolean {
        val active = player ?: return false
        return try {
            when (playback) {
                Playback.Playing -> pause()
                Playback.Paused, Playback.Ended -> play(active)
                else -> false
            }
        } catch (_: IllegalStateException) {
            fail()
            false
        }
    }

    fun setPlaybackSpeed(value: Float, temporary: Boolean = false) {
        if (!temporary) speed = value
        applySpeed(value)
    }

    /** 设置非零倍速本身会启动 MediaPlayer，暂停时只记住选择。 */
    private fun applySpeed(value: Float) {
        if (playback != Playback.Playing || value == appliedSpeed) return
        try {
            player?.playbackParams = PlaybackParams().setSpeed(value)
            appliedSpeed = value
        } catch (_: IllegalArgumentException) {
            speed = appliedSpeed
        } catch (_: IllegalStateException) {
            fail()
        }
    }

    fun seekTo(ms: Long) {
        val active = player ?: return
        if (playback == Playback.Preparing || duration <= 0) return
        try {
            val target = ms.coerceIn(0, duration)
            active.seekTo(target, MediaPlayer.SEEK_CLOSEST)
            position = target
            if (playback == Playback.Ended) playback = Playback.Paused
        } catch (_: IllegalStateException) {
            fail()
        }
    }

    fun readPosition(): Long {
        val active = player ?: return position
        if (playback == Playback.Playing || playback == Playback.Paused) {
            try {
                position = active.currentPosition.toLong().coerceAtLeast(0)
            } catch (_: IllegalStateException) {
                // 等待播放器的错误回调，保留最后可用的位置。
            }
        }
        return position
    }
}
