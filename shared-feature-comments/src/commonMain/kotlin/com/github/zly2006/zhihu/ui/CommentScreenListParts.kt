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

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.data.CommentSortOrder
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.theme.AppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppChip
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppSelectionDropdownMenu
import com.github.zly2006.zhihu.ui.components.AppSelectionOption
import com.github.zly2006.zhihu.ui.components.AppTabRow
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.FeedItemSurface
import com.github.zly2006.zhihu.ui.components.RecordedVoiceComment
import com.github.zly2006.zhihu.ui.components.VoiceCommentPlayer
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.viewmodel.CommentItem
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.comment.BaseCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.RootCommentViewModel

@Composable
internal fun CommentScreenHeader(
    commentTitle: String,
    skin: AppSkinTokens,
    loadedCount: Int,
    sortOrder: CommentSortOrder?,
    onRetryForwards: (() -> Unit)?,
    onDismiss: (() -> Unit)?,
    onSelectSort: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space12),
        horizontalArrangement = if (settingSkinIsMiuix()) Arrangement.spacedBy(AppDimens.Space8) else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = commentTitle,
                style = skin.title2,
                fontWeight = FontWeight.SemiBold,
                color = skin.onSurface,
                modifier = Modifier.testTag(COMMENT_HEADER_TAG),
            )
            Text(
                text = CommentsStrings.loadedCount(loadedCount),
                style = skin.footnote2,
                color = skin.onSurfaceVariantSummary,
                modifier = Modifier.testTag(COMMENT_LOADED_COUNT_TAG),
            )
        }
        if (onRetryForwards != null) {
            AppTextButton(onClick = onRetryForwards) { Text(CommentsStrings.retryForwards) }
        }
        if (sortOrder != null) {
            var sortMenuExpanded by remember(sortOrder) { mutableStateOf(false) }
            val options = listOf(CommentsStrings.sortTop, CommentsStrings.sortNewest)
            val selectedIndex = if (sortOrder == CommentSortOrder.SCORE) 0 else 1
            val selectSort: (Int) -> Unit = { index ->
                sortMenuExpanded = false
                onSelectSort(index)
            }
            Box {
                AppIconButton(
                    onClick = { sortMenuExpanded = true },
                    modifier = Modifier
                        .size(AppDimens.TouchTarget)
                        .testTag(COMMENT_SORT_BUTTON_TAG)
                        .semantics { stateDescription = options[selectedIndex] },
                ) {
                    AppIcon(Icons.AutoMirrored.Filled.Sort, contentDescription = CommentsStrings.sort, tint = skin.onSurfaceVariantActions)
                }
                AppSelectionDropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                    options = listOf(
                        AppSelectionOption(options[0], COMMENT_SORT_SCORE_TAG),
                        AppSelectionOption(options[1], COMMENT_SORT_TIME_TAG),
                    ),
                    selectedIndex = selectedIndex,
                    onSelect = selectSort,
                    renderInRootScaffold = false,
                )
            }
        }
        if (onDismiss != null) {
            AppIconButton(
                onClick = onDismiss,
                modifier = Modifier.size(AppDimens.TouchTarget).testTag(COMMENT_CLOSE_BUTTON_TAG),
            ) {
                AppIcon(
                    Icons.Filled.Close,
                    contentDescription = CommentsStrings.closePanel(commentTitle),
                    tint = skin.onSurfaceVariantActions,
                )
            }
        }
    }
}

internal enum class CommentPanelTab(
    val tag: String,
) {
    Normal("comment_tab_normal"),
    Sentence("comment_tab_sentence"),
    Forward("comment_tab_forward"),
    ;

    val label: String
        get() = when (this) {
            Normal -> CommentsStrings.normalComments
            Sentence -> CommentsStrings.sentenceComments
            Forward -> CommentsStrings.forwards
        }
}

@Composable
internal fun CommentScreenTabs(
    selected: CommentPanelTab,
    hasSentences: Boolean,
    hasForwards: Boolean,
    normalCount: Int?,
    sentenceCount: Int?,
    sentenceLowerBound: Int,
    forwardCount: Int?,
    onSelect: (CommentPanelTab) -> Unit,
) {
    val tabs = CommentPanelTab.entries.filter { tab ->
        (tab != CommentPanelTab.Sentence || hasSentences) && (tab != CommentPanelTab.Forward || hasForwards)
    }
    val labels = tabs.map { tab ->
        val count = when (tab) {
            CommentPanelTab.Normal -> normalCount
            CommentPanelTab.Sentence -> sentenceCount
            CommentPanelTab.Forward -> forwardCount
        }
        when {
            tab == CommentPanelTab.Sentence && sentenceLowerBound > (count ?: 0) -> "${tab.label} ≥$sentenceLowerBound"
            count != null && (count > 0 || count == 0 && tab == CommentPanelTab.Sentence) -> "${tab.label} $count"
            else -> tab.label
        }
    }
    if (settingSkinIsMiuix()) {
        AppTabRow(
            titles = labels,
            selectedIndex = tabs.indexOf(selected).coerceAtLeast(0),
            onSelect = { onSelect(tabs[it]) },
            modifier = Modifier.fillMaxWidth().testTag("comment_tabs"),
            testTags = tabs.map { it.tag },
        )
        return
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        tabs.forEachIndexed { index, tab ->
            AppChip(
                selected = selected == tab,
                modifier = Modifier.testTag(tab.tag),
                label = {
                    Text(labels[index], color = if (selected == tab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                },
                onClick = { onSelect(tab) },
            )
        }
    }
}

@Composable
internal fun CommentScreenRow(
    commentItem: CommentItem,
    readOnly: Boolean,
    isThreadHeader: Boolean = false,
    showChildPreview: Boolean,
    voicePreviewPlayer: VoiceCommentPlayer,
    submittedVoices: Map<String, RecordedVoiceComment>,
    sentenceQuotes: Map<String, String>,
    viewModel: BaseCommentViewModel,
    paginationEnvironment: PaginationEnvironment,
    actionChipColor: Color,
    actionChipIconColor: Color,
    onDeleteComment: (CommentItem) -> Unit,
    onQuickReply: ((parent: CommentItem, row: CommentItem) -> Unit)?,
    onChildCommentClick: ((parent: CommentItem, row: CommentItem) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    @Composable
    fun SwipeableComment(row: CommentItem) {
        val data = row.item
        // 刷新会换成同 ID 的新数据，本地状态随数据对象重建，不沿用旧的点赞结果。
        var liked by remember(data) { mutableStateOf(data.liked) }
        var likeCount by remember(data) { mutableIntStateOf(data.likeCount) }
        SwipeToReplyContainer(
            modifier = if (isThreadHeader) Modifier else Modifier.testTag("comment_row_${data.id}"),
            onReply = onQuickReply?.takeUnless { readOnly }?.let { reply -> { reply(commentItem, row) } },
        ) {
            CommentItem(
                comment = row,
                readOnly = readOnly,
                voicePlayer = voicePreviewPlayer,
                localVoice = data.voiceInfo?.voiceId?.let(submittedVoices::get),
                quotedSentence = (row.clickTarget?.article as? SegmentCommentHolder)?.segmentContent
                    ?: data.resourceId
                        ?.takeIf {
                            data.resourceType == "segment" && (viewModel !is RootCommentViewModel || !viewModel.isUsingSegmentFallback)
                        }?.let(sentenceQuotes::get),
                isLiked = liked,
                likeCount = likeCount,
                isLikeLoading = viewModel.isLikeLoading,
                toggleLike = {
                    viewModel.toggleLikeComment(data, paginationEnvironment) {
                        liked = !liked
                        likeCount += if (liked) 1 else -1
                        data.liked = liked
                        data.likeCount = likeCount
                    }
                },
                onChildCommentClick = onChildCommentClick?.takeIf { !readOnly || showChildPreview }?.let { openReplies ->
                    { child -> openReplies(commentItem, child) }
                },
                onDelete = if (!isThreadHeader && data.canDelete) ({ onDeleteComment(row) }) else null,
            )
        }
    }

    FeedItemSurface(modifier = modifier) {
        SwipeableComment(commentItem)

        if (showChildPreview && onChildCommentClick != null && commentItem.item.childCommentCount > 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 40.dp, top = 8.dp),
            ) {
                if (commentItem.item.childComments.isNotEmpty()) {
                    commentItem.item.childComments.forEach { childComment ->
                        key(childComment.id) {
                            SwipeableComment(viewModel.createCommentItem(childComment, commentItem.clickTarget?.article ?: viewModel.article))
                        }
                    }
                }
                val repliesLabel = CommentsStrings.viewChildCommentCount(commentItem.item.childCommentCount)
                AppButton(
                    onClick = { onChildCommentClick(commentItem, commentItem) },
                    modifier = Modifier
                        .heightIn(min = AppDimens.TouchTarget)
                        .testTag("comment_child_button_${commentItem.item.id}")
                        .semantics { contentDescription = repliesLabel },
                    shape = RoundedCornerShape(50),
                    containerColor = actionChipColor,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    contentPadding = PaddingValues(horizontal = AppDimens.Space12, vertical = AppDimens.Space4),
                ) {
                    AppIcon(
                        Icons.AutoMirrored.Outlined.Comment,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = actionChipIconColor,
                    )
                    Text(
                        repliesLabel,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 1.dp, horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun CommentScreenDeleteDialog(
    isDeletingComment: Boolean,
    deleteCommentError: String?,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AppAlertDialog(
        modifier = Modifier.testTag(COMMENT_DELETE_DIALOG_TAG),
        onDismissRequest = onDismissRequest,
        title = { Text(CommentsStrings.deleteComment) },
        text = {
            Column {
                Text(CommentsStrings.deleteCommentConfirmation)
                deleteCommentError?.let { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            AppTextButton(
                modifier = Modifier.testTag(COMMENT_DELETE_CONFIRM_TAG),
                enabled = !isDeletingComment,
                onClick = onConfirm,
            ) {
                Text(CommentsStrings.delete, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            AppTextButton(
                modifier = Modifier.testTag(COMMENT_DELETE_CANCEL_TAG),
                enabled = !isDeletingComment,
                onClick = onCancel,
            ) {
                Text(CommentsStrings.cancel)
            }
        },
    )
}
