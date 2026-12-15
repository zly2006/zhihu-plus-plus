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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.comments.MentionCandidate
import com.github.zly2006.zhihu.comments.fetchCommentLinkTitles
import com.github.zly2006.zhihu.comments.fetchMentionCandidates
import com.github.zly2006.zhihu.data.CommentSortOrder
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.editor.ZhihuImageUploadSource
import com.github.zly2006.zhihu.editor.rememberImagePickerLauncher
import com.github.zly2006.zhihu.editor.uploadZhihuImage
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.reading.ReadingCommentOrder
import com.github.zly2006.zhihu.reading.loadReadingPreferences
import com.github.zly2006.zhihu.reading.saveReadingPreferences
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.CommentThreadState
import com.github.zly2006.zhihu.ui.components.PageTurnFab
import com.github.zly2006.zhihu.ui.components.appPageActionColor
import com.github.zly2006.zhihu.ui.components.prefersCommentComposerSheet
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.ui.platform.PlatformBackHandler
import com.github.zly2006.zhihu.ui.state.AccountLaunchedEffect
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.viewmodel.CommentItem
import com.github.zly2006.zhihu.viewmodel.comment.BaseCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.ChildCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.CommentForwardList
import com.github.zly2006.zhihu.viewmodel.comment.CommentImageAttachment
import com.github.zly2006.zhihu.viewmodel.comment.CommentMention
import com.github.zly2006.zhihu.viewmodel.comment.RootCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.loadRecentCommentEmojis
import com.github.zly2006.zhihu.viewmodel.comment.recordRecentCommentEmoji
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private class QuickCommentReply(
    val thread: NavDestination,
    val author: String?,
)

/** 页面可嵌入评论弹层，不能假设自己拥有完整 NavHost。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommentScreen(
    content: () -> NavDestination,
    initialCommentId: String? = null,
    activeCommentItem: CommentItem? = null,
    onChildCommentClick: (comment: CommentItem, replyRestriction: String?) -> Unit,
    threads: CommentThreadState,
    readOnly: Boolean = false,
    parentReplyRestriction: String? = null,
    listState: LazyListState = rememberLazyListState(),
    commentSegments: Map<String, com.github.zly2006.zhihu.util.SegmentHighlightSpan> = emptyMap(),
    tabState: MutableState<CommentPanelTab> = rememberSaveable(content().commentThreadKey(), initialCommentId) { mutableStateOf(CommentPanelTab.Normal) },
    sentenceListState: LazyListState = rememberLazyListState(),
    forwardListState: LazyListState = rememberLazyListState(),
    initialComment: DataHolder.Comment? = null,
    onInitialChildCommentResolved: (CommentItem, DataHolder.Comment) -> Unit = { _, _ -> },
    pageTurnEnabled: Boolean = false,
    showPageTurnFab: Boolean = false,
    rootHeader: (@Composable () -> Unit)? = null,
    emojiPickerState: MutableState<Boolean> = remember { mutableStateOf(false) },
    /** 系统选图或权限窗口启动前通知 owner，避免窗口失焦卸载注册与上传协程。 */
    onPickerLaunched: () -> Unit = {},
    onDismiss: (() -> Unit)? = null,
    viewModelKeyPrefix: String = "comments",
) {
    val paginationEnvironment = rememberPageEnvironment(allowGuestAccess = false)
    val commentAccount = rememberZhihuAccountStore()
    val commentClient = commentAccount.client
    val readingSettings = rememberSettingsStore()
    val initialReadingCommentOrder = remember(readingSettings) {
        loadReadingPreferences(readingSettings).commentOrder
    }
    val resolvedContent = content()
    var selectedTab by tabState
    val currentCommentSegments by rememberUpdatedState(commentSegments)
    var showEmojiPicker by emojiPickerState
    var commentPendingDeletion by remember(resolvedContent, commentClient) { mutableStateOf<CommentItem?>(null) }
    var isDeletingComment by remember(resolvedContent, commentClient) { mutableStateOf(false) }
    var deleteCommentError by remember(resolvedContent, commentClient) { mutableStateOf<(() -> String)?>(null) }
    var isCommentInputFocused by remember(commentClient) { mutableStateOf(false) }
    val initialTargetId = initialCommentId ?: initialComment?.id
    val viewModelKey = resolvedContent.commentThreadKey() + initialTargetId?.let { ":initial:$it" }.orEmpty()
    val mobileComposer = remember(viewModelKey) { prefersCommentComposerSheet() }
    val commentInputFocusRequester = remember { FocusRequester() }
    val commentInputScrollState = rememberScrollState()
    val commentEmojis = rememberCommentEmojis()
    val emojiInlineContent = rememberCommentEmojiInlineContent(
        remember(commentEmojis) { commentEmojis.mapTo(mutableSetOf(), CommentEmoji::inlineKey) },
    )

    if (!mobileComposer) {
        PlatformBackHandler(enabled = showEmojiPicker) { showEmojiPicker = false }
    }

    val normalComments: RootCommentViewModel? = if (resolvedContent is CommentHolder) {
        null
    } else {
        viewModel(key = viewModelKey) {
            RootCommentViewModel(resolvedContent, initialCommentId, commentSegments = { currentCommentSegments }).apply {
                if (supportsSorting) {
                    sortOrder = when (initialReadingCommentOrder) {
                        ReadingCommentOrder.Score -> CommentSortOrder.SCORE
                        ReadingCommentOrder.Time -> CommentSortOrder.TIME
                    }
                }
            }
        }
    }
    val hasOfficialSentenceComments = (normalComments?.sentenceCommentCount ?: 0) > 0
    val sentenceLowerBound = normalComments?.sentenceCommentLowerBound ?: 0
    AccountLaunchedEffect(normalComments, sentenceLowerBound, commentClient) {
        if (sentenceLowerBound > 0) normalComments?.updateSentenceEvidence(paginationEnvironment)
    }
    val hasSentenceTabs = resolvedContent is Article && (hasOfficialSentenceComments || sentenceLowerBound > 0)
    val forwards = remember(resolvedContent, commentClient) { CommentForwardList.forContent(resolvedContent, commentClient) }
    val accountScope = rememberAccountCoroutineScope()
    var tabChecked by remember(forwards) { mutableStateOf(false) }
    AccountLaunchedEffect(forwards) {
        forwards?.loadTab(refresh = true)
        if (forwards?.tab?.isShowTab == false && selectedTab == CommentPanelTab.Forward) selectedTab = CommentPanelTab.Normal
        tabChecked = true
    }
    val hasForwards = tabChecked &&
        forwards?.tab?.isShowTab == true &&
        (normalComments?.rootPageReady == true || selectedTab == CommentPanelTab.Forward)
    val activeTab = when (selectedTab) {
        CommentPanelTab.Normal -> CommentPanelTab.Normal
        CommentPanelTab.Sentence -> if (hasSentenceTabs) selectedTab else CommentPanelTab.Normal
        CommentPanelTab.Forward -> if (hasForwards) selectedTab else CommentPanelTab.Normal
    }
    val sentenceMode = activeTab == CommentPanelTab.Sentence
    val forwardMode = activeTab == CommentPanelTab.Forward
    AccountLaunchedEffect(forwards, forwardMode, forwards?.tab) {
        if (forwardMode) forwards?.loadFirstPage()
    }
    val activeListState = if (sentenceMode) sentenceListState else listState
    val viewModel: BaseCommentViewModel = when (resolvedContent) {
        is CommentHolder -> {
            viewModel<ChildCommentViewModel>(key = "$viewModelKeyPrefix:$viewModelKey") {
                ChildCommentViewModel(resolvedContent, initialComment)
            }
        }

        else -> {
            if (sentenceMode) {
                viewModel(key = "$viewModelKey:sentences") {
                    RootCommentViewModel(resolvedContent, sentenceOnly = true, commentSegments = { currentCommentSegments })
                }
            } else {
                checkNotNull(normalComments)
            }
        }
    }
    SideEffect {
        normalComments?.commentSegments = { currentCommentSegments }
        (viewModel as? RootCommentViewModel)?.commentSegments = { currentCommentSegments }
    }
    LaunchedEffect(hasSentenceTabs) {
        if (!hasSentenceTabs && selectedTab == CommentPanelTab.Sentence) selectedTab = CommentPanelTab.Normal
    }
    var composerOpen by remember(viewModelKey, commentClient, activeTab) { mutableStateOf(false) }
    val pageTurnActive = pageTurnEnabled &&
        !composerOpen &&
        !showEmojiPicker &&
        !isCommentInputFocused &&
        commentPendingDeletion == null
    val pageTurnTarget = rememberPageTurnTarget(
        listState = if (forwardMode) forwardListState else activeListState,
        enabled = pageTurnActive,
        showFabInViewport = showPageTurnFab,
    )
    var restoredListPosition by remember(viewModel, activeListState) {
        mutableStateOf(activeListState.firstVisibleItemIndex to activeListState.firstVisibleItemScrollOffset)
    }
    var restoredListPositionApplied by remember(viewModel, activeListState) { mutableStateOf(false) }
    LaunchedEffect(viewModel, activeListState, forwardMode, viewModel.isLoading, viewModel.allData.size, restoredListPosition, restoredListPositionApplied) {
        if (!forwardMode && !restoredListPositionApplied && !viewModel.isLoading && viewModel.allData.isNotEmpty()) {
            // 数据到达后恢复位置，避免按旧评论 ID 锚回。
            activeListState.requestScrollToItem(
                restoredListPosition.first.coerceAtMost(viewModel.allData.size),
                restoredListPosition.second,
            )
            restoredListPositionApplied = true
        }
    }
    val rootContent = when (resolvedContent) {
        is CommentHolder -> resolvedContent.article
        else -> resolvedContent
    }
    val sentenceQuotes = commentSegments.mapValues { it.value.displayText } +
        (viewModel as? RootCommentViewModel)?.sentenceQuotes.orEmpty()
    val locationMissing = resolvedContent is CommentHolder && activeCommentItem?.item?.resourceType == "segment" && resolvedContent.article !is SegmentCommentHolder
    val replyRestriction = parentReplyRestriction ?: if (locationMissing) CommentsStrings.segmentReplyLocationMissing else null
    var quickReply by remember(viewModelKey, commentClient, activeTab) { mutableStateOf<QuickCommentReply?>(null) }
    var focusInline by remember(viewModelKey, commentClient, activeTab) { mutableStateOf(false) }
    val currentReply = quickReply
    val editorContent = currentReply?.thread ?: resolvedContent
    val editorRoot = (editorContent as? CommentHolder)?.article ?: editorContent
    val commentFieldState = threads.draftFor(editorContent)
    val isSendingState = threads.sendingFor(commentFieldState)
    var isSending by isSendingState
    val forwardPin = (editorRoot as? Pin)?.takeIf { forwardMode && currentReply != null }
    val pinComments: RootCommentViewModel? = forwardPin?.let { pin -> viewModel(key = pin.commentThreadKey()) { RootCommentViewModel(pin) } }
    val editorModel: BaseCommentViewModel = when {
        editorContent == resolvedContent || resolvedContent is CommentHolder -> {
            viewModel
        }

        editorContent is CommentHolder -> {
            viewModel<ChildCommentViewModel>(key = "$viewModelKeyPrefix:$viewModelKey:editor:${editorContent.commentThreadKey()}") {
                ChildCommentViewModel(editorContent)
            }
        }

        pinComments?.hasLoaded == true -> {
            pinComments
        }

        // 发送专用模型不占列表 key，未浏览的想法不能因本地新增一行跳过首次加载。
        else -> {
            viewModel<RootCommentViewModel>(key = "$viewModelKeyPrefix:$viewModelKey:editor:${editorContent.commentThreadKey()}") { RootCommentViewModel(editorContent) }
        }
    }
    if (!sentenceMode && !forwardMode && viewModel.hasLoaded && !viewModel.isLoading && viewModel.errorMessage == null) {
        val key = resolvedContent.commentThreadKey()
        val reason = viewModel.commentClosedMessage
        if (reason != threads.closedThreads[key]) {
            SideEffect { if (reason == null) threads.closedThreads.remove(key) else threads.closedThreads[key] = reason }
        }
    }
    val closedMessage = viewModel.commentClosedMessage ?: normalComments?.commentClosedMessage ?: pinComments?.commentClosedMessage
        ?: threads.closedMessage(resolvedContent) ?: threads.closedMessage(editorContent)
    val composerAllowed = !readOnly && (activeTab == CommentPanelTab.Normal || currentReply != null) && closedMessage == null && replyRestriction == null
    val initialChildComment = (viewModel as? RootCommentViewModel)?.initialChildComment
    var initialChildCommentHandled by rememberSaveable(viewModel) { mutableStateOf(false) }
    LaunchedEffect(viewModel, initialChildComment?.id, viewModel.allData.size) {
        if (!initialChildCommentHandled && initialChildComment != null) {
            val rootCommentId = initialChildComment.replyRootCommentId
            val rootComment = viewModel.allData.firstOrNull { it.id == rootCommentId }
            if (rootComment != null) {
                initialChildCommentHandled = true
                onInitialChildCommentResolved(
                    viewModel.createCommentItem(rootComment, rootContent),
                    initialChildComment,
                )
            }
        }
    }
    val commentBackgroundColor = MaterialTheme.colorScheme.surfaceContainerLow
    val commentInputBarColor = LocalAppSkinTokens.current.surfaceContainer
    val actionChipColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val actionChipIconColor = appPageActionColor()

    commentPendingDeletion?.let { target ->
        CommentScreenDeleteDialog(
            isDeletingComment = isDeletingComment,
            deleteCommentError = deleteCommentError?.invoke(),
            onDismissRequest = {
                if (!isDeletingComment) {
                    commentPendingDeletion = null
                    deleteCommentError = null
                }
            },
            onConfirm = confirm@{
                if (commentAccount.client !== commentClient) return@confirm
                isDeletingComment = true
                deleteCommentError = null
                viewModel.deleteComment(
                    commentData = target.item,
                    environment = paginationEnvironment,
                    ownComment = target.item.author.id == commentAccount.session.profile?.id,
                    onSuccess = {
                        isDeletingComment = false
                        commentPendingDeletion = null
                    },
                    onFailure = { message ->
                        isDeletingComment = false
                        deleteCommentError = message
                    },
                )
            },
            onCancel = {
                commentPendingDeletion = null
                deleteCommentError = null
            },
        )
    }

    val loadMore = remember(viewModel, activeListState) {
        derivedStateOf {
            val layoutInfo = activeListState.layoutInfo
            val totalItemsCount = layoutInfo.totalItemsCount
            val lastVisibleItemIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0

            val needsNextPage = (viewModel.hasLoaded && viewModel.allData.isEmpty()) ||
                (layoutInfo.visibleItemsInfo.isNotEmpty() && lastVisibleItemIndex >= totalItemsCount - 3)
            needsNextPage && !viewModel.isLoading && !viewModel.isEnd
        }
    }

    AccountLaunchedEffect(viewModel, forwardMode, loadMore.value) {
        if (!forwardMode && loadMore.value && viewModel.errorMessage == null) {
            viewModel.loadMore(paginationEnvironment)
        }
    }

    AccountLaunchedEffect(viewModel, forwardMode) {
        if (forwardMode) return@AccountLaunchedEffect
        if (viewModel.article.commentThreadKey() != resolvedContent.commentThreadKey()) {
            error("Internal Error: Detected content mismatch")
        }
        if (viewModel.errorMessage == null && !viewModel.hasLoaded && viewModel.allData.isEmpty()) {
            viewModel.loadMore(paginationEnvironment)
        }
    }
    val userMessages = rememberUserMessageSink()
    val attachmentsByThread = remember(resolvedContent, commentClient) { mutableMapOf<String, CommentComposerAttachments>() }
    val attachments = attachmentsByThread.getOrPut(editorContent.commentThreadKey()) { CommentComposerAttachments() }
    val commentStyle by rememberSetting(readingSettings, COMMENT_STYLE_PREFERENCE_KEY, COMMENT_STYLE_DEFAULT)
    val compact = commentStyle == COMMENT_STYLE_COMPACT
    var defaultSyncToPin by rememberSetting(readingSettings, "commentSyncToPinDefault", false)
    // 不显示同步选项时，既不能采用上次默认值，也不能沿用单次勾选。
    val syncToPin = if (compact || editorRoot is SegmentCommentHolder) null else attachments.syncOnce || defaultSyncToPin

    fun canAttachMedia(): Boolean {
        if (attachments.sender == null) return true
        userMessages.showShortMessage(CommentsStrings.attachmentsRequireCurrentAccount)
        return false
    }
    val coroutineScope = rememberCoroutineScope()
    val launchImagePicker = key(commentClient) {
        rememberImagePickerLauncher { selection ->
            if (commentAccount.client !== commentClient || attachments.uploadingImage || isSending || !canAttachMedia()) return@rememberImagePickerLauncher
            attachments.uploadingImage = true
            accountScope.launch {
                try {
                    val picked = selection.read()
                    val uploaded = uploadZhihuImage(
                        paginationEnvironment,
                        picked.bytes,
                        picked.mimeType,
                        picked.fileName,
                        ZhihuImageUploadSource.Comment,
                    )
                    attachments.images = listOf(
                        CommentImageAttachment(
                            url = uploaded.url,
                            width = uploaded.rawWidth,
                            height = uploaded.rawHeight,
                            isGif = picked.mimeType.equals("image/gif", ignoreCase = true) ||
                                picked.fileName?.endsWith(".gif", ignoreCase = true) == true,
                        ),
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    userMessages.showShortMessage(CommentsStrings.imageUploadFailed(e.message.orEmpty()))
                } finally {
                    attachments.uploadingImage = false
                }
            }
        }
    }

    /** 固定面板快照，避免点击表情后位置变化。 */
    val recentEmojis = remember { loadRecentCommentEmojis(readingSettings) }

    fun insertCommentEmoji(placeholder: String) {
        val text = commentFieldState.text
        val start = commentFieldState.selection.min.coerceIn(0, text.length)
        val end = commentFieldState.selection.max.coerceIn(start, text.length)
        commentFieldState.edit {
            replace(start, end, placeholder)
            selection = TextRange(start + placeholder.length)
        }
        recordRecentCommentEmoji(readingSettings, placeholder)
    }

    val stickerPanel = remember(commentClient, paginationEnvironment, userMessages, accountScope) {
        CommentStickerPanelState(paginationEnvironment, userMessages, accountScope)
    }
    // 选图器随账号而非弹出面板注册，系统窗口打开时不可卸载。
    val launchStickerPicker = key(commentClient) {
        rememberImagePickerLauncher { selection ->
            if (commentAccount.client === commentClient && !isSending) stickerPanel.upload(selection)
        }
    }
    LaunchedEffect(stickerPanel, showEmojiPicker) {
        if (showEmojiPicker) stickerPanel.loadGroups()
    }
    LaunchedEffect(stickerPanel, stickerPanel.emojiEntry, showEmojiPicker) {
        if (showEmojiPicker) stickerPanel.loadEntry(stickerPanel.emojiEntry)
    }

    @Composable
    fun threadVoice(thread: NavDestination) = key(thread, commentClient) {
        rememberCommentVoiceState(
            resolvedContent = thread,
            accountClient = commentClient,
            paginationEnvironment = paginationEnvironment,
            isSendingState = isSendingState,
            isCurrentAccount = { commentAccount.client === commentClient },
            coroutineScope = accountScope,
            userMessages = userMessages,
            onPickerLaunched = onPickerLaunched,
        )
    }
    val listVoice = threadVoice(resolvedContent)
    val voice = if (editorModel === viewModel) listVoice else threadVoice(editorContent)
    var showCommentTools by remember(commentClient) { mutableStateOf(false) }
    val commentToolsRequired = voice.recorder.isRecording ||
        voice.recorder.isBusy ||
        voice.recordedVoice != null ||
        voice.voiceUploadError != null ||
        voice.isUploadingVoice ||
        attachments.uploadingImage ||
        stickerPanel.isUploadingSticker ||
        attachments.images.isNotEmpty() ||
        attachments.stickers.isNotEmpty()
    val commentToolsVisible = (!compact && showCommentTools) || commentToolsRequired

    var showMentionPicker by remember(commentClient) { mutableStateOf(false) }
    val mentionQuery = remember(commentClient) { TextFieldState() }
    var mentionResults by remember(commentClient) { mutableStateOf<List<MentionCandidate>>(emptyList()) }
    var mentionLoading by remember(commentClient) { mutableStateOf(false) }

    val queryText = mentionQuery.text.toString()
    AccountLaunchedEffect(commentClient, showMentionPicker, queryText) {
        if (!showMentionPicker) return@AccountLaunchedEffect
        delay(300)
        mentionLoading = true
        try {
            mentionResults = fetchMentionCandidates(paginationEnvironment, queryText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            mentionResults = emptyList()
            userMessages.showShortMessage(CommentsStrings.userSearchFailed(e.message.orEmpty()))
        } finally {
            mentionLoading = false
        }
    }

    fun insertMention(user: MentionCandidate) {
        val text = commentFieldState.text
        val start = commentFieldState.selection.min.coerceIn(0, text.length)
        val end = commentFieldState.selection.max.coerceIn(start, text.length)
        val insert = "@${user.name} "
        commentFieldState.edit {
            replace(start, end, insert)
            selection = TextRange(start + insert.length)
        }
        attachments.mentions += CommentMention(user.id, user.name, user.urlToken)
        showMentionPicker = false
    }

    if (showMentionPicker) {
        CommentScreenMentionPicker(
            mentionQuery = mentionQuery,
            mentionLoading = mentionLoading,
            mentionResults = mentionResults,
            onSelect = ::insertMention,
            onDismiss = { showMentionPicker = false },
        )
    }

    fun canChangeReply(nextThread: NavDestination, notify: Boolean = true): Boolean {
        if (voice.recorder.isRecording || voice.recorder.isBusy) {
            if (notify) userMessages.showShortMessage(CommentsStrings.stopRecordingFirst)
            return false
        }
        if (nextThread != editorContent && voice.recordedVoice != null) {
            if (notify) userMessages.showShortMessage(CommentsStrings.removeVoice)
            return false
        }
        return !isSending && !voice.isUploadingVoice && !attachments.uploadingImage && !stickerPanel.isUploadingSticker
    }

    fun openQuickReply(thread: NavDestination, author: String?) {
        if (readOnly || replyRestriction != null || !canChangeReply(thread)) return
        (closedMessage ?: threads.closedMessage(thread))?.let {
            userMessages.showShortMessage(it)
            return
        }
        quickReply = QuickCommentReply(thread, author?.takeIf(String::isNotBlank))
        showEmojiPicker = false
        if (mobileComposer) composerOpen = true else focusInline = true
    }

    fun missingLocation(parent: CommentItem, row: CommentItem, thread: CommentHolder): Boolean =
        (sentenceMode || parent.item.resourceType == "segment" || row.item.resourceType == "segment") && thread.article !is SegmentCommentHolder

    fun replyToRow(parent: CommentItem, row: CommentItem) {
        val thread = row.clickTarget ?: (resolvedContent as? CommentHolder)?.copy(commentId = row.item.id) ?: return
        if (missingLocation(parent, row, thread)) {
            userMessages.showShortMessage(CommentsStrings.segmentReplyLocationMissing)
            return
        }
        openQuickReply(thread, row.item.author.name)
    }

    LaunchedEffect(quickReply, closedMessage) {
        if (quickReply != null && closedMessage != null) {
            composerOpen = false
            focusInline = false
            quickReply = null
            userMessages.showShortMessage(closedMessage)
        }
    }

    fun canSendComment(): Boolean = !isSending &&
        !voice.isUploadingVoice &&
        !attachments.uploadingImage &&
        !stickerPanel.isUploadingSticker &&
        !voice.recorder.isRecording &&
        !voice.recorder.isBusy &&
        (commentFieldState.text.isNotBlank() || attachments.images.isNotEmpty() || attachments.stickers.isNotEmpty() || voice.uploadedVoiceId != null)

    fun submitComment(onSent: () -> Unit) {
        if (commentAccount.client !== commentClient || !composerAllowed || currentReply !== quickReply || !canSendComment()) return

        val submittedText = commentFieldState.text.toString()
        val submittedStickers = attachments.stickers
        isSending = true
        editorModel.submitComment(
            content = editorContent,
            commentText = submittedText,
            environment = paginationEnvironment,
            images = attachments.images,
            stickers = submittedStickers,
            mentions = attachments.mentions,
            syncToPin = syncToPin == true,
            sender = attachments.sender,
            voiceId = voice.uploadedVoiceId,
            onFinished = {
                isSending = false
                editorModel.errorMessage?.let(userMessages::showShortMessage)
            },
        ) {
            // 等待确认时仍可编辑，也可能关闭后重新打开同一份草稿。
            val textChanged = !commentFieldState.text.contentEquals(submittedText)
            if (!textChanged) commentFieldState.clearText()
            attachments.clearAfterSend(submittedStickers, commentFieldState.text)
            voice.uploadedVoiceId?.let { voiceId ->
                voice.recordedVoice?.let { voice.submittedVoices[voiceId] = it }
                // 转码响应可能暂缺 URL，保留本地录音供已发送气泡立即播放。
                voice.recordedVoice = null
                voice.discardRecordedVoice()
            }
            val keepEditing = textChanged || attachments.stickers.isNotEmpty() || voice.recordedVoice != null
            if (!keepEditing && coroutineScope.isActive && currentReply === quickReply) {
                if (mobileComposer) attachments.sender = null
                onSent()
                quickReply = null
                showEmojiPicker = false
                if (editorModel === viewModel) coroutineScope.launch { activeListState.animateScrollToItem(0) }
            }
        }
    }

    val commentTitle = if (resolvedContent is CommentHolder) {
        CommentsStrings.replies
    } else if (forwardMode) {
        CommentsStrings.forwards
    } else {
        CommentsStrings.normalComments
    }
    val skin = LocalAppSkinTokens.current
    Box(
        modifier = Modifier.fillMaxSize().semantics { paneTitle = commentTitle },
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .align(Alignment.BottomCenter),
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            color = commentBackgroundColor,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
            ) {
                if (rootHeader != null) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        Box(Modifier.heightIn(max = maxHeight / 2)) { rootHeader() }
                    }
                }
                CommentScreenHeader(
                    commentTitle = commentTitle,
                    skin = skin,
                    loadedCount = if (forwardMode) checkNotNull(forwards).items.size else viewModel.allData.size,
                    sortOrder = viewModel.sortOrder.takeIf { !forwardMode && activeCommentItem == null && viewModel.supportsSorting },
                    onDismiss = onDismiss,
                    onSelectSort = { index ->
                        val order = if (index == 0) CommentSortOrder.SCORE else CommentSortOrder.TIME
                        if (order != viewModel.sortOrder) {
                            restoredListPosition = 0 to 0
                            restoredListPositionApplied = false
                            activeListState.requestScrollToItem(0)
                            viewModel.changeSortOrder(order, paginationEnvironment)
                        }
                        saveReadingPreferences(
                            readingSettings,
                            loadReadingPreferences(readingSettings).copy(
                                commentOrder = if (index == 0) ReadingCommentOrder.Score else ReadingCommentOrder.Time,
                            ),
                        )
                    },
                )
                if (hasSentenceTabs || hasForwards) {
                    CommentScreenTabs(
                        selected = activeTab,
                        hasSentences = hasSentenceTabs,
                        hasForwards = hasForwards,
                        normalCount = normalComments?.totalCommentCount,
                        sentenceCount = normalComments?.sentenceCommentCount ?: (viewModel as? RootCommentViewModel)?.sentenceCommentCount,
                        sentenceLowerBound = maxOf(sentenceLowerBound, (viewModel as? RootCommentViewModel)?.sentenceCommentLowerBound ?: 0),
                        forwardCount = forwards?.tab?.count,
                    ) { tab ->
                        if (tab == CommentPanelTab.Forward) {
                            showEmojiPicker = false
                            isCommentInputFocused = false
                        }
                        selectedTab = tab
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    if (forwardMode && forwards != null) {
                        key(forwards) {
                            CommentScreenForwardList(
                                forwards = forwards,
                                listState = forwardListState,
                                pageTurnTarget = pageTurnTarget,
                                readOnly = readOnly,
                                threads = threads,
                                onQuickReply = ::openQuickReply,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else {
                        CommentScreenList(
                            viewModel = viewModel,
                            paginationEnvironment = paginationEnvironment,
                            activeCommentItem = activeCommentItem,
                            readOnly = readOnly,
                            sentenceMode = sentenceMode,
                            activeListState = activeListState,
                            pageTurnTarget = pageTurnTarget,
                            voicePreviewPlayer = listVoice.previewPlayer,
                            submittedVoices = listVoice.submittedVoices,
                            sentenceQuotes = sentenceQuotes,
                            rootContent = rootContent,
                            actionChipColor = actionChipColor,
                            actionChipIconColor = actionChipIconColor,
                            onDeleteComment = { item ->
                                commentPendingDeletion = item
                                deleteCommentError = null
                            },
                            onCommentClick = when {
                                resolvedContent !is CommentHolder -> {
                                    { parent, commentItem ->
                                        val target = commentItem.clickTarget
                                        if (target != null) {
                                            val restriction = closedMessage ?: CommentsStrings.segmentReplyLocationMissing.takeIf { missingLocation(parent, commentItem, target) }
                                            onChildCommentClick(commentItem, restriction)
                                        }
                                    }
                                }

                                composerAllowed -> {
                                    ::replyToRow
                                }

                                else -> {
                                    null
                                }
                            },
                            onQuickReply = if (closedMessage == null && replyRestriction == null) ::replyToRow else null,
                            onRefresh = {
                                viewModel.refresh(paginationEnvironment)
                                if (activeCommentItem == null) {
                                    accountScope.launch { forwards?.loadTab(refresh = true) }
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (showPageTurnFab) {
                        PageTurnFab(preferenceName = "fabPageTurnComment", viewportTarget = pageTurnTarget)
                    }
                }

                if (replyRestriction != null) Text(replyRestriction, modifier = Modifier.padding(12.dp))
                if (!composerAllowed || (mobileComposer && !composerOpen && activeTab != CommentPanelTab.Normal)) return@Column
                val commentLinkTitles = remember(commentClient) { mutableStateMapOf<String, String>() }
                val requestedCommentLinks = remember(commentClient) { mutableSetOf<String>() }

                fun requestCommentLinkTitles(urls: List<String>) {
                    val missing = urls.filter {
                        it !in requestedCommentLinks && it !in commentLinkTitles
                    }
                    if (missing.isEmpty()) return
                    missing.forEach { requestedCommentLinks += it }
                    accountScope.launch {
                        try {
                            commentLinkTitles.putAll(fetchCommentLinkTitles(paginationEnvironment, missing))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            requestedCommentLinks.removeAll(missing.toSet())
                        }
                    }
                }
                val editor: @Composable () -> Unit = {
                    val focusManager = LocalFocusManager.current
                    val keyboardController = LocalSoftwareKeyboardController.current
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = if (mobileComposer && settingSkinIsMiuix()) Color.Transparent else commentInputBarColor,
                        contentColor = skin.onSurface,
                    ) {
                        Column {
                            val replyLabel = currentReply?.let { reply -> reply.author?.let { CommentsStrings.replyToAuthor(it) } ?: CommentsStrings.writeReply }
                            CommentScreenReplyBanner(replyLabel) {
                                if (canChangeReply(resolvedContent)) {
                                    quickReply = null
                                    if (activeTab != CommentPanelTab.Normal) composerOpen = false
                                }
                            }

                            CommentScreenPendingAttachments(
                                pendingImages = attachments.images,
                                pendingStickers = attachments.stickers,
                                onRemoveImage = { attachments.images -= it },
                                onRemoveSticker = { attachments.stickers -= it },
                            )

                            voice.recordedVoice?.takeUnless { voice.recorder.isBusy }?.let { recorded ->
                                CommentScreenVoicePreview(
                                    voice = recorded,
                                    voicePreviewPlayer = voice.previewPlayer,
                                    isUploadingVoice = voice.isUploadingVoice,
                                    uploadedVoiceId = voice.uploadedVoiceId,
                                    voiceUploadError = voice.voiceUploadError,
                                    isSending = isSending,
                                    uploadRecordedVoice = voice.uploadRecordedVoice,
                                    discardRecordedVoice = voice.discardRecordedVoice,
                                )
                            }

                            CommentScreenInputRow(
                                commentFieldState = commentFieldState,
                                commentInputFocusRequester = commentInputFocusRequester,
                                commentInputScrollState = commentInputScrollState,
                                mentions = attachments.mentions,
                                commentLinkTitles = commentLinkTitles,
                                requestCommentLinkTitles = ::requestCommentLinkTitles,
                                replyToAuthor = currentReply?.author,
                                showEmojiPicker = showEmojiPicker,
                                onShowEmojiPickerChange = { showEmojiPicker = it },
                                onInputFocusChange = { isCommentInputFocused = it },
                                isSending = isSending,
                                sendEnabled = canSendComment(),
                                onSend = {
                                    submitComment {
                                        focusManager.clearFocus(force = true)
                                        keyboardController?.hide()
                                        if (mobileComposer) composerOpen = false
                                    }
                                },
                            )

                            // 已选身份必须保持可见，不能因换样式把草稿改投另一个账号。
                            if (!compact || attachments.sender != null) {
                                CommentScreenOptionsRow(
                                    syncToPin = syncToPin,
                                    defaultSyncToPin = defaultSyncToPin,
                                    enabled = !isSending,
                                    onSyncToPinChange = { thisComment, byDefault ->
                                        attachments.syncOnce = thisComment && !byDefault
                                        defaultSyncToPin = byDefault
                                    },
                                    senderMenu = {
                                        CommentSenderMenu(commentAccount, attachments.sender, !isSending) { newSender ->
                                            if (newSender != null && commentToolsRequired) {
                                                userMessages.showShortMessage(CommentsStrings.removeAttachmentsBeforeSwitching)
                                            } else {
                                                attachments.sender = newSender
                                            }
                                        }
                                    },
                                    recentEmojis = recentEmojis,
                                    emojiInlineContent = emojiInlineContent,
                                    onEmojiClick = ::insertCommentEmoji,
                                    showCommentTools = showCommentTools,
                                    commentToolsRequired = commentToolsRequired,
                                    commentToolsVisible = commentToolsVisible,
                                    onToggleCommentTools = { showCommentTools = !showCommentTools },
                                )
                            }

                            if (commentToolsVisible) {
                                CommentScreenTools(
                                    voiceRecorder = voice.recorder,
                                    recordingElapsedMs = voice.recordingElapsedMs,
                                    isSending = isSending,
                                    isUploadingImage = attachments.uploadingImage,
                                    isUploadingVoice = voice.isUploadingVoice,
                                    uploadedVoiceId = voice.uploadedVoiceId,
                                    stopVoiceRecording = voice.stopVoiceRecording,
                                    requestVoicePermission = { if (canAttachMedia()) voice.requestVoicePermission() },
                                    launchImagePicker = {
                                        if (canAttachMedia()) {
                                            onPickerLaunched()
                                            launchImagePicker.launch()
                                        }
                                    },
                                    onMentionClick = {
                                        showMentionPicker = true
                                        mentionQuery.clearText()
                                    },
                                )
                            }

                            AnimatedVisibility(
                                visible = showEmojiPicker,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                CommentScreenEmojiPanel(
                                    panel = stickerPanel,
                                    commentEmojis = commentEmojis,
                                    emojiInlineContent = emojiInlineContent,
                                    onEmojiClick = ::insertCommentEmoji,
                                    onStickerClick = { sticker -> if (canAttachMedia()) attachments.stickers = listOf(sticker) },
                                    onUpload = {
                                        onPickerLaunched()
                                        launchStickerPicker.launch()
                                    },
                                )
                            }
                        }
                    }
                }
                if (!mobileComposer) {
                    editor()
                    if (focusInline) {
                        LaunchedEffect(currentReply) {
                            commentInputFocusRequester.requestFocus()
                            focusInline = false
                        }
                    }
                } else {
                    // 快捷回复仍在发送或有录音时不能切换，入口须预览点开后实际编辑的草稿。
                    val usePanelDraft = !composerOpen && editorContent != resolvedContent && canChangeReply(resolvedContent, notify = false)
                    val entryThread = if (usePanelDraft) resolvedContent else editorContent
                    val parent = activeCommentItem?.item
                    val entryAuthor = when {
                        entryThread !is CommentHolder -> null
                        currentReply != null && currentReply.thread == entryThread -> currentReply.author
                        parent != null && parent.id == entryThread.commentId -> parent.author.name.takeIf(String::isNotBlank)
                        else -> null
                    }
                    CommentScreenMobileComposer(
                        editorTitle = if (entryThread is CommentHolder) CommentsStrings.writeReply else CommentsStrings.writeComment,
                        entryDraft = if (usePanelDraft) threads.draftFor(resolvedContent) else commentFieldState,
                        replyAuthor = entryAuthor,
                        composerOpen = composerOpen,
                        onOpen = {
                            if (usePanelDraft && canChangeReply(resolvedContent)) quickReply = null
                            composerOpen = true
                        },
                        onClose = {
                            if (voice.previewPlayer.playingUrl == voice.recordedVoice?.filePath) voice.previewPlayer.stop()
                            showEmojiPicker = false
                            isCommentInputFocused = false
                            composerOpen = false
                            attachments.sender = null
                            attachments.syncOnce = false
                        },
                        showEmojiPicker = showEmojiPicker,
                        onHideEmojiPicker = { showEmojiPicker = false },
                        voiceRecorder = voice.recorder,
                        commentInputFocusRequester = commentInputFocusRequester,
                        commentInputBarColor = commentInputBarColor,
                        titleStyle = skin.title3,
                        userMessages = userMessages,
                        coroutineScope = coroutineScope,
                        editor = editor,
                    )
                }
            }
        }
    }
}

internal fun NavDestination.commentThreadKey(): String = when (this) {
    is Article -> "article:$type:$id"
    is Pin -> "pin:$id"
    is Question -> "question:$questionId"
    is SegmentCommentHolder -> "segment:$contentType:$contentId:$segmentId"
    is CommentHolder -> "comment:$commentId:${article.commentThreadKey()}"
    else -> "comment:${this::class.qualifiedName}:${hashCode()}"
}
