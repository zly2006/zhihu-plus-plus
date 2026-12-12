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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import com.github.zly2006.zhihu.i18n.ReadingStrings
import kotlinx.serialization.Serializable

@Serializable
enum class ReadingContentType(
    private val label: () -> String,
) {
    Answer(ReadingStrings::typeAnswer),
    Article(ReadingStrings::typeArticle),
    Pin(ReadingStrings::typePin),
    Question(ReadingStrings::typeQuestion),
    ;

    val displayName: String get() = label()
}

enum class ReadingPlaybackStatus {
    Idle,
    Initializing,
    Loading,
    Playing,
    Paused,
    Error,
}

data class ReadingPlayerState(
    val status: ReadingPlaybackStatus = ReadingPlaybackStatus.Idle,
    val queue: List<ReadingQueueItem> = emptyList(),
    val currentIndex: Int = -1,
    val currentChunkIndex: Int = 0,
    val totalChunks: Int = 0,
    val errorMessage: String? = null,
    val engineLabel: String = "",
    val availableEngineLabels: List<String> = emptyList(),
    val sourceId: String? = null,
    val playbackSpeed: Float = DEFAULT_READING_PLAYBACK_SPEED,
) {
    val hasSession: Boolean
        get() = queue.isNotEmpty() && currentIndex in queue.indices

    val currentItem: ReadingQueueItem?
        get() = queue.getOrNull(currentIndex)

    val canPlayPrevious: Boolean
        get() = hasSession && currentIndex > 0

    val canPlayNext: Boolean
        get() = hasSession && currentIndex < queue.lastIndex

    val isActivelyPlaying: Boolean
        get() = status == ReadingPlaybackStatus.Initializing ||
            status == ReadingPlaybackStatus.Loading ||
            status == ReadingPlaybackStatus.Playing
}

data class ReadingStartRequest(
    val queue: List<ReadingQueueItem>,
    val preferences: ReadingPreferences,
    val startIndex: Int = 0,
    val sourceId: String? = null,
    val playbackSpeed: Float = DEFAULT_READING_PLAYBACK_SPEED,
)

interface ReadingPlayerController {
    val state: State<ReadingPlayerState>

    fun start(request: ReadingStartRequest)

    fun togglePlayPause()

    fun playPrevious()

    fun playNext()

    fun playAt(index: Int)

    fun setPlaybackSpeed(speed: Float)

    fun stop()
}

/** 不支持连续朗读的平台返回 null，调用方应隐藏或禁用对应操作。 */
@Composable
expect fun rememberReadingPlayerController(): ReadingPlayerController?

expect val isReadingPlayerSupported: Boolean

/** 安装宿主唯一播放器；导航不销毁会话，宿主销毁或切账号关闭所属语音资源。 */
@Composable
expect fun ReadingPlayerHost(content: @Composable () -> Unit)
