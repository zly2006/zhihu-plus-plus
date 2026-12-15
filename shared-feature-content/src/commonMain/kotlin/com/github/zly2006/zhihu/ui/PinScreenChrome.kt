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

package com.github.zly2006.zhihu.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.reading.ReadingPlaybackStatus
import com.github.zly2006.zhihu.reading.ReadingPlayerController
import com.github.zly2006.zhihu.reading.ReadingPreferences
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import com.github.zly2006.zhihu.reading.ReadingQueueSourceRegistry
import com.github.zly2006.zhihu.reading.ReadingStartRequest
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppPageTitleBar
import com.github.zly2006.zhihu.ui.components.AppPageTitleBarScrollState
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.appPageActionColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun PinScreenTopBar(
    pin: Pin,
    pinContent: DataHolder.Pin?,
    scrollState: AppPageTitleBarScrollState,
    onBack: () -> Unit,
    onTitleDoubleClick: () -> Unit,
    readingItem: ReadingQueueItem?,
    isCurrentReadingItem: Boolean,
    readingEnabled: Boolean,
    readingStatus: ReadingPlaybackStatus,
    isActivelyPlaying: Boolean,
    readingPlayer: ReadingPlayerController?,
    coroutineScope: CoroutineScope,
    readingPreferences: ReadingPreferences,
    readingPlaybackSpeed: Float,
    openedAnswerIdsProvider: suspend (List<Long>) -> Set<Long>,
    onSearchClick: (() -> Unit)?,
    onShareClick: () -> Unit,
) {
    AppPageTitleBar(
        title = pinContent?.let { detail ->
            detail.content.firstNotNullOfOrNull { (it as? DataHolder.Pin.ContentText)?.title?.takeIf(String::isNotBlank) }
                ?: ContentStrings.personPin(detail.author.name)
        } ?: ContentStrings.pin,
        modifier = Modifier.fillMaxWidth(),
        scrollState = scrollState,
        onBack = onBack,
        backTag = PIN_SCREEN_BACK_BUTTON_TAG,
        multilineTitle = true,
        onTitleDoubleClick = onTitleDoubleClick,
        actions = {
            if (onSearchClick != null) {
                AppIconButton(onClick = onSearchClick, modifier = Modifier.testTag("pin_search")) {
                    AppIcon(Icons.Default.Search, ContentStrings.searchContent, tint = appPageActionColor())
                }
            }
            PinScreenReadingButton(
                onClick = {
                    val item = readingItem ?: return@PinScreenReadingButton
                    if (readingPlayer == null) return@PinScreenReadingButton
                    if (isCurrentReadingItem) {
                        readingPlayer.togglePlayPause()
                    } else {
                        coroutineScope.launch {
                            readingPlayer.start(
                                ReadingStartRequest(
                                    queue = ReadingQueueSourceRegistry.queueStartingAt(
                                        current = item,
                                        sourceId = pin.readingQueueSourceId,
                                        limit = readingPreferences.queueLimit,
                                        openedAnswerIdsProvider = openedAnswerIdsProvider,
                                    ),
                                    preferences = readingPreferences,
                                    sourceId = pin.readingQueueSourceId,
                                    playbackSpeed = readingPlaybackSpeed,
                                ),
                            )
                        }
                    }
                },
                enabled = readingEnabled,
                isCurrentReadingItem = isCurrentReadingItem,
                readingStatus = readingStatus,
                isActivelyPlaying = isActivelyPlaying,
            )
            AppIconButton(
                onClick = onShareClick,
                modifier = Modifier.testTag(PIN_SCREEN_SHARE_BUTTON_TAG),
            ) {
                AppIcon(Icons.Default.Share, contentDescription = ContentStrings.share)
            }
        },
    )
}

@Composable
private fun PinScreenReadingButton(
    onClick: () -> Unit,
    enabled: Boolean,
    isCurrentReadingItem: Boolean,
    readingStatus: ReadingPlaybackStatus,
    isActivelyPlaying: Boolean,
) {
    AppIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.testTag(PIN_SCREEN_READING_BUTTON_TAG),
    ) {
        when {
            isCurrentReadingItem &&
                readingStatus in setOf(
                    ReadingPlaybackStatus.Initializing,
                    ReadingPlaybackStatus.Loading,
                ) -> {
                AppSpinner(modifier = Modifier, size = 22.dp)
            }

            isCurrentReadingItem && isActivelyPlaying -> {
                AppIcon(
                    Icons.Default.Pause,
                    contentDescription = ContentStrings.pauseReading,
                )
            }

            else -> {
                AppIcon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isCurrentReadingItem) ContentStrings.resumeReading else ContentStrings.startContinuousReading,
                )
            }
        }
    }
}

@Composable
internal fun PinActionBar(
    isLiked: Boolean,
    likeCount: Int,
    commentCount: Int,
    onLikeClick: () -> Unit,
    likeChanging: Boolean,
    isRefreshing: Boolean,
    onCommentClick: () -> Unit,
) {
    ContentActionDock(
        tag = "pin_action_dock",
        reactionTag = PIN_SCREEN_LIKE_BUTTON_TAG,
        reactionCount = likeCount,
        reactionSelected = isLiked,
        reactionEnabled = !isRefreshing && !likeChanging,
        reactionLabel = if (isLiked) ContentStrings.unlike else ContentStrings.like,
        reactionStateDescription = if (isLiked) ContentStrings.liked else ContentStrings.notLiked,
        onReaction = onLikeClick,
        commentsTag = PIN_SCREEN_COMMENT_BUTTON_TAG,
        commentCount = commentCount,
        onComments = onCommentClick,
        reactionPending = likeChanging,
        playerPadding = LocalReadingPlayerOverlayPadding.current,
    )
}
