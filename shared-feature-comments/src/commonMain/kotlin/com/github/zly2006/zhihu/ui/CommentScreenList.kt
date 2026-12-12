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

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.decodeFeedNavDestinationOrNull
import com.github.zly2006.zhihu.data.encodeStoredNavDestination
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.platform.rememberImageGalleryOpener
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppPullToRefreshBox
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.CommentAuthorPolicyDialog
import com.github.zly2006.zhihu.ui.components.CommentScreenComponent
import com.github.zly2006.zhihu.ui.components.CommentThreadState
import com.github.zly2006.zhihu.ui.components.ContentSkeleton
import com.github.zly2006.zhihu.ui.components.LocalFeedItemSurfaceColor
import com.github.zly2006.zhihu.ui.components.PageTurnTarget
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.RecordedVoiceComment
import com.github.zly2006.zhihu.ui.components.SkeletonLayout
import com.github.zly2006.zhihu.ui.components.VoiceCommentPlayer
import com.github.zly2006.zhihu.ui.components.ZH_PLUS_AUTHOR_COMMENT_POLICY_ACKNOWLEDGED_KEY
import com.github.zly2006.zhihu.ui.components.emptyRefreshViewport
import com.github.zly2006.zhihu.ui.components.pageTurnContentEndMarker
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.viewmodel.CommentItem
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.comment.BaseCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.CommentForwardList
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** 评论列表区：首屏加载、加载失败、空列表和正常列表。 */
@Composable
internal fun CommentScreenList(
    viewModel: BaseCommentViewModel,
    paginationEnvironment: PaginationEnvironment,
    activeCommentItem: CommentItem?,
    readOnly: Boolean,
    sentenceMode: Boolean,
    activeListState: LazyListState,
    pageTurnTarget: PageTurnTarget,
    voicePreviewPlayer: VoiceCommentPlayer,
    submittedVoices: Map<String, RecordedVoiceComment>,
    sentenceQuotes: Map<String, String>,
    rootContent: NavDestination,
    actionChipColor: Color,
    actionChipIconColor: Color,
    onDeleteComment: (CommentItem) -> Unit,
    /** 根评论列表里进入子评论；子评论列表中仅在可回复时提供动作。 */
    onCommentClick: ((CommentItem, CommentItem) -> Unit)?,
    onQuickReply: ((CommentItem, CommentItem) -> Unit)?,
    onRefresh: () -> Unit = { viewModel.refresh(paginationEnvironment) },
    modifier: Modifier = Modifier,
) {
    val background = if (settingSkinIsMiuix()) LocalAppSkinTokens.current.surface else MaterialTheme.colorScheme.background
    val isEmpty = viewModel.allData.isEmpty()
    val emptyRoot = activeCommentItem == null && isEmpty
    AppPullToRefreshBox(
        registerKeyboardRefresh = false,
        isRefreshing = viewModel.isRefreshing,
        refreshEnabled = !viewModel.isLoading,
        onRefresh = onRefresh,
        modifier = modifier.background(background),
        scrollState = activeListState.takeUnless { emptyRoot },
    ) { contentPadding ->
        CompositionLocalProvider(LocalFeedItemSurfaceColor provides background) {
            val errorMessage = if (isEmpty && viewModel.commentClosedMessage != null) null else viewModel.errorMessage
            val onRetry = { viewModel.retry(paginationEnvironment) }
            when {
                emptyRoot && errorMessage != null -> {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(contentPadding).emptyRefreshViewport(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CommentListLoadError(errorMessage, onRetry)
                    }
                }

                emptyRoot -> {
                    EmptyCommentListContent(
                        viewModel = viewModel,
                        emptyText = if (sentenceMode) CommentsStrings.noSentenceComments else CommentsStrings.noComments,
                        modifier = Modifier.fillMaxSize().padding(contentPadding).emptyRefreshViewport(),
                    )
                }

                else -> {
                    LazyColumn(
                        state = activeListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .pageTurnViewportWithGuide(pageTurnTarget)
                            .testTag(COMMENT_SCREEN_LIST_TAG),
                        contentPadding = PaddingValues(bottom = 16.dp + contentPadding.calculateBottomPadding(), top = 8.dp),
                    ) {
                        if (activeCommentItem != null) {
                            item(
                                key = "active_${activeCommentItem.item.id}",
                            ) {
                                Column(
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        fadeOutSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        placementSpec = spring(
                                            stiffness = Spring.StiffnessMediumLow,
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                        ),
                                    ),
                                ) {
                                    CommentScreenRow(
                                        commentItem = activeCommentItem,
                                        readOnly = readOnly,
                                        isThreadHeader = true,
                                        showChildPreview = false,
                                        voicePreviewPlayer = voicePreviewPlayer,
                                        submittedVoices = submittedVoices,
                                        sentenceQuotes = sentenceQuotes,
                                        viewModel = viewModel,
                                        paginationEnvironment = paginationEnvironment,
                                        actionChipColor = actionChipColor,
                                        actionChipIconColor = actionChipIconColor,
                                        onDeleteComment = onDeleteComment,
                                        onQuickReply = onQuickReply,
                                        onChildCommentClick = null,
                                    )
                                    if (isEmpty && errorMessage == null) {
                                        EmptyCommentListContent(viewModel, CommentsStrings.noReplies, Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }

                        items(
                            items = viewModel.allData,
                            key = { it.id },
                        ) { dto ->
                            val commentItem = viewModel.createCommentItem(dto, article = rootContent)
                            CommentScreenRow(
                                commentItem = commentItem,
                                readOnly = readOnly,
                                showChildPreview = activeCommentItem == null,
                                voicePreviewPlayer = voicePreviewPlayer,
                                submittedVoices = submittedVoices,
                                sentenceQuotes = sentenceQuotes,
                                viewModel = viewModel,
                                paginationEnvironment = paginationEnvironment,
                                actionChipColor = actionChipColor,
                                actionChipIconColor = actionChipIconColor,
                                onDeleteComment = onDeleteComment,
                                onQuickReply = onQuickReply,
                                onChildCommentClick = onCommentClick,
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        fadeOutSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        placementSpec = spring(
                                            stiffness = Spring.StiffnessMediumLow,
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                        ),
                                    ),
                            )
                        }

                        if (errorMessage != null) {
                            item(key = "comment_load_error") {
                                CommentListLoadError(errorMessage, onRetry)
                            }
                        }
                        if (viewModel.isEnd && viewModel.allData.isNotEmpty()) {
                            pageTurnContentEndMarker()
                        }

                        if (viewModel.isLoading && viewModel.allData.isNotEmpty()) {
                            item(key = "loading_indicator") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AppSpinner(size = 24.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCommentListContent(viewModel: BaseCommentViewModel, emptyText: String, modifier: Modifier) {
    /** 首帧和自动续读非终止空页之间，isLoading 都可能为 false。 */
    if (viewModel.isEnd) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(viewModel.commentClosedMessage ?: emptyText)
        }
    } else {
        Box(modifier = modifier) { ContentSkeleton(layout = SkeletonLayout.Comment) }
    }
}

@Composable
private fun CommentListLoadError(message: String, onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(message, color = MaterialTheme.colorScheme.error)
        AppTextButton(onClick = onRetry, modifier = Modifier.testTag("comment_load_retry")) { Text(CommentsStrings.retry) }
    }
}

@Composable
internal fun CommentScreenForwardList(
    forwards: CommentForwardList,
    listState: LazyListState,
    pageTurnTarget: PageTurnTarget,
    readOnly: Boolean,
    threads: CommentThreadState,
    onQuickReply: (NavDestination, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val userMessages = rememberUserMessageSink()
    val settings = rememberSettingsStore()
    val loadMore: () -> Unit = { scope.launch { forwards.loadMore() } }
    val gallery = rememberImageGalleryOpener()
    var targetKey by rememberSaveable(forwards) { mutableStateOf<String?>(null) }
    var showComments by rememberSaveable(forwards) { mutableStateOf(false) }
    var authorPolicy by rememberSaveable(forwards) { mutableStateOf(false) }
    var pendingReply by remember(forwards) { mutableStateOf<Pair<NavDestination, String?>?>(null) }
    val target = remember(targetKey) { targetKey?.let(::decodeFeedNavDestinationOrNull) }
    val panelStates = key(forwards) { rememberSaveableStateHolder() }
    if (target != null) {
        panelStates.SaveableStateProvider(target.commentThreadKey()) {
            CommentScreenComponent(
                showComments = showComments,
                onDismiss = { showComments = false },
                content = target,
                isZhPlusAuthorContent = authorPolicy,
                threads = threads,
            )
        }
    }
    pendingReply?.let { (thread, author) ->
        CommentAuthorPolicyDialog {
            pendingReply = null
            if (!readOnly) onQuickReply(thread, author)
        }
    }
    val background = if (settingSkinIsMiuix()) LocalAppSkinTokens.current.surface else MaterialTheme.colorScheme.background
    AppPullToRefreshBox(
        registerKeyboardRefresh = false,
        isRefreshing = forwards.isRefreshing,
        refreshEnabled = !forwards.isLoading,
        onRefresh = { scope.launch(start = CoroutineStart.UNDISPATCHED) { forwards.refresh() } },
        modifier = modifier.background(background),
        scrollState = listState,
    ) { contentPadding ->
        CompositionLocalProvider(LocalFeedItemSurfaceColor provides background) {
            PaginatedList(
                items = forwards.items,
                showEndOfList = false,
                key = { it.id },
                listState = listState,
                modifier = Modifier.fillMaxSize().pageTurnViewportWithGuide(pageTurnTarget).testTag("comment_forward_list"),
                contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp + contentPadding.calculateBottomPadding()),
                isLoading = { forwards.isLoading },
                initialLoadingContent = { ContentSkeleton(layout = SkeletonLayout.Comment) },
                isEnd = { forwards.isEnd },
                loadError = { forwards.errorMessage },
                onLoadMore = loadMore,
                onRetry = { scope.launch(start = CoroutineStart.UNDISPATCHED) { forwards.retry() } },
            ) { forward ->
                CommentForwardCard(
                    forward = forward,
                    readOnly = readOnly,
                    gallery = gallery,
                    canToggleLike = { preview -> forwards.canToggleLike(forward, preview, readOnly) },
                    onToggleLike = { preview ->
                        scope.launch { forwards.toggleLike(forward, preview, readOnly)?.let(userMessages::showShortMessage) }
                    },
                ) { thread, edit ->
                    val requiresPolicy = forward.author?.id == DataHolder.ZH_PLUS_AUTHOR_USER_ID
                    if (edit) {
                        if (!readOnly) {
                            val author = if (thread is CommentHolder) {
                                forward.comments
                                    ?.list
                                    ?.firstOrNull { it.commentId == thread.commentId }
                                    ?.author
                            } else {
                                forward.author
                            }
                            if (requiresPolicy && !settings.getBoolean(ZH_PLUS_AUTHOR_COMMENT_POLICY_ACKNOWLEDGED_KEY, false)) {
                                pendingReply = thread to author?.name
                            } else {
                                onQuickReply(thread, author?.name)
                            }
                        }
                    } else {
                        targetKey = thread.encodeStoredNavDestination()
                        authorPolicy = requiresPolicy
                        showComments = true
                    }
                }
            }
        }
    }
}
