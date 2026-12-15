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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.VoteUpState
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.reading.ReadingPlaybackStatus
import com.github.zly2006.zhihu.reading.rememberReadingPlayerController
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppBottomActionBar
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppFloatingToolbar
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppIconToggleButton
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.AppTooltip
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.ui.subscreens.FLOATING_BOTTOM_BAR_PREFERENCE_KEY
import com.github.zly2006.zhihu.util.formatCompactCount
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import org.jetbrains.compose.resources.painterResource
import zhihu.uicomponents.generated.resources.Res
import zhihu.uicomponents.generated.resources.ic_vote_down_24dp
import zhihu.uicomponents.generated.resources.ic_vote_up_24dp

/** 回答与想法共用两个计数动作和浮栏布局；只有实际支持的附加动作才进同一行。 */
@Composable
internal fun ContentActionDock(
    tag: String,
    reactionTag: String,
    reactionCount: Int,
    reactionSelected: Boolean,
    reactionEnabled: Boolean,
    reactionLabel: String,
    reactionStateDescription: String,
    onReaction: () -> Unit,
    commentsTag: String,
    commentCount: Int,
    onComments: () -> Unit,
    reactionPending: Boolean = false,
    playerPadding: Dp = 0.dp,
    aboveDock: @Composable ColumnScope.() -> Unit = {},
    moreActions: @Composable (Color) -> Unit = {},
) {
    val tokens = LocalAppSkinTokens.current
    val settings = rememberSettingsStore()
    val floating by rememberObservedSetting(settings, FLOATING_BOTTOM_BAR_PREFERENCE_KEY) {
        getBoolean(FLOATING_BOTTOM_BAR_PREFERENCE_KEY, false)
    }
    val miuix = settingSkinIsMiuix()
    val actionColor = if (miuix) tokens.onSurface else tokens.onSurfaceVariantSummary
    val countButton = Modifier.widthIn(min = AppDimens.TouchTarget).height(AppDimens.TouchTarget)
    val buttonPadding = PaddingValues(horizontal = AppDimens.Space8)
    val dockItems: @Composable RowScope.() -> Unit = {
        AppTooltip(reactionLabel, above = true) {
            AppButton(
                onClick = onReaction,
                enabled = reactionEnabled,
                modifier = countButton.testTag(reactionTag).semantics {
                    selected = reactionSelected
                    stateDescription = reactionStateDescription
                    onClick(label = reactionLabel, action = null)
                },
                containerColor = if (reactionSelected) tokens.primary else Color.Transparent,
                contentColor = if (reactionSelected) tokens.onPrimary else actionColor,
                contentPadding = buttonPadding,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_vote_up_24dp),
                    contentDescription = reactionLabel,
                    modifier = Modifier.size(AppDimens.IconSizeMedium),
                )
                Spacer(Modifier.width(AppDimens.Space4))
                Text(
                    if (reactionPending) ContentStrings.submittingEllipsis else formatCompactCount(reactionCount),
                    style = tokens.footnote1,
                    maxLines = 1,
                )
            }
        }
        AppTextButton(
            onClick = onComments,
            modifier = countButton.testTag(commentsTag),
            contentColor = actionColor,
            contentPadding = buttonPadding,
        ) {
            AppIcon(
                Icons.AutoMirrored.Filled.Comment,
                contentDescription = ContentStrings.comments,
                modifier = Modifier.size(AppDimens.IconSizeMedium),
            )
            Spacer(Modifier.width(AppDimens.Space4))
            Text(formatCompactCount(commentCount), style = tokens.footnote1, maxLines = 1)
        }
        moreActions(actionColor)
    }
    if (floating) {
        Column(
            modifier = Modifier
                .padding(bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + AppDimens.Space16 + playerPadding)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = AppDimens.PageHorizontalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            aboveDock()
            AppFloatingToolbar(modifier = Modifier.testTag(tag), content = dockItems)
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = playerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            aboveDock()
            AppBottomActionBar(
                modifier = Modifier.testTag(tag),
                content = dockItems,
            )
        }
    }
}

@Composable
internal fun ArticleActionBar(
    viewModel: ArticleViewModel,
    onVote: (VoteUpState) -> Unit,
    userMessages: UserMessageSink,
    onShowComments: () -> Unit,
    onShowCollectionDialog: () -> Unit,
) {
    val tokens = LocalAppSkinTokens.current
    val readingPlayer = rememberReadingPlayerController()
    val playbackStatus = readingPlayer?.state?.value?.status
    val upvoted = viewModel.voteUpState == VoteUpState.Up
    ContentActionDock(
        tag = "article_action_dock",
        reactionTag = "article_vote_up",
        reactionCount = viewModel.voteUpCount,
        reactionSelected = upvoted,
        reactionEnabled = viewModel.canVote,
        reactionPending = viewModel.isVoting,
        reactionLabel = ContentStrings.upvote,
        reactionStateDescription = if (upvoted) ContentStrings.upvoted else ContentStrings.notUpvoted,
        onReaction = { onVote(if (viewModel.voteUpState == VoteUpState.Up) VoteUpState.Neutral else VoteUpState.Up) },
        commentsTag = "article_comments",
        commentCount = viewModel.commentCount,
        onComments = onShowComments,
        aboveDock = {
            AnimatedVisibility(
                visible = playbackStatus == ReadingPlaybackStatus.Playing,
                modifier = Modifier.align(Alignment.End).padding(bottom = AppDimens.Space8),
            ) {
                AppFloatingToolbar {
                    AppIconButton(
                        onClick = {
                            if (readingPlayer?.state?.value?.hasSession == true) readingPlayer.stop()
                            userMessages.showMessage(ContentStrings.readingStopped)
                        },
                        enabled = playbackStatus != null &&
                            playbackStatus != ReadingPlaybackStatus.Error &&
                            playbackStatus != ReadingPlaybackStatus.Initializing,
                        modifier = Modifier.size(AppDimens.TouchTarget).testTag("article_stop_tts"),
                    ) {
                        AppIcon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = ContentStrings.stopReading)
                    }
                }
            }
        },
        moreActions = { actionContentColor ->
            AppIconButton(
                onClick = onShowCollectionDialog,
                modifier = Modifier
                    .size(AppDimens.TouchTarget)
                    .testTag("article_collection")
                    .semantics {
                        selected = viewModel.isFavorited
                        stateDescription = if (viewModel.isFavorited) ContentStrings.saved else ContentStrings.notSaved
                    },
            ) {
                AppIcon(
                    if (viewModel.isFavorited) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    contentDescription = ContentStrings.manageCollections,
                    modifier = Modifier.size(AppDimens.IconSizeMedium),
                    tint = if (viewModel.isFavorited) tokens.primary else actionContentColor,
                )
            }
            AppIconToggleButton(
                checked = viewModel.voteUpState == VoteUpState.Down,
                enabled = viewModel.canVote,
                onCheckedChange = { checked ->
                    onVote(if (checked) VoteUpState.Down else VoteUpState.Neutral)
                },
                modifier = Modifier
                    .size(AppDimens.TouchTarget)
                    .testTag("article_vote_down")
                    .semantics {
                        stateDescription = if (viewModel.voteUpState == VoteUpState.Down) ContentStrings.downvoted else ContentStrings.notDownvoted
                    },
                colors = IconButtonDefaults.iconToggleButtonColors(
                    contentColor = actionContentColor,
                    checkedContainerColor = tokens.primary,
                    checkedContentColor = tokens.onPrimary,
                ),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_vote_down_24dp),
                    contentDescription = ContentStrings.downvote,
                    modifier = Modifier.size(AppDimens.IconSizeMedium),
                )
            }
        },
    )
}
