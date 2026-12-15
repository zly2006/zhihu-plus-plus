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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.currentCompositeKeyHashCode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.zly2006.zhihu.account.accountIdentityKey
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.CommentNavigationHandoff
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.CommentPanelTab
import com.github.zly2006.zhihu.ui.CommentScreen
import com.github.zly2006.zhihu.ui.commentThreadKey
import com.github.zly2006.zhihu.ui.navigation.LocalNavEntryOverlayHost
import com.github.zly2006.zhihu.ui.platform.PlatformPredictiveBackHandler
import com.github.zly2006.zhihu.ui.platform.exportTestTagsForUiAutomation
import com.github.zly2006.zhihu.viewmodel.CommentItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

/** Android 的系统栏和 IME 由评论窗口布局共同避让，不能依赖底层 Activity 的 adjustResize。 */
internal expect val commentDialogProperties: DialogProperties

/** 只决定评论编辑器是否另开面板，不改变根评论和子评论列表的呈现。 */
internal expect fun prefersCommentComposerSheet(): Boolean

/** 优先挂在当前导航条目覆盖层，跳转新页并返回时保留原位；无导航条目时回退独立窗口。 */
@Composable
private fun CommentDialogSheet(
    onDismissRequest: () -> Unit,
    overlayKey: String,
    content: @Composable (MutableState<Boolean>, () -> Unit) -> Unit,
) {
    val emojiPickerState = remember { mutableStateOf(false) }
    val latestOnDismiss by rememberUpdatedState(onDismissRequest)
    val scope = rememberCoroutineScope()
    // 同一次访问恢复组合时，面板已经打开，只有主动打开才播放入场。
    var entered by rememberSaveable(overlayKey) { mutableStateOf(false) }
    val progress = remember(overlayKey) { Animatable(if (entered) 1f else 0f) }
    var dismissJob by remember(overlayKey) { mutableStateOf<Job?>(null) }
    LaunchedEffect(progress) {
        if (!entered) {
            entered = true
            progress.animateTo(1f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
        }
    }
    val handleDismiss: () -> Unit = {
        if (emojiPickerState.value) {
            emojiPickerState.value = false
        } else if (dismissJob?.isActive != true) {
            dismissJob = scope.launch {
                progress.animateTo(0f, tween(durationMillis = 200, easing = FastOutLinearInEasing))
                latestOnDismiss()
            }
        }
    }
    val sheetBody: @Composable () -> Unit = {
        AppScaffold(
            modifier = if (platformName == "Android") Modifier.safeDrawingPadding() else Modifier,
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            Box(
                modifier = Modifier
                    .exportTestTagsForUiAutomation()
                    .fillMaxSize()
                    .drawBehind { drawRect(Color.Black.copy(alpha = 0.32f * progress.value)) },
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClickLabel = CommentsStrings.closeComments,
                            onClick = handleDismiss,
                        ),
                )
                Box(
                    modifier = Modifier
                        .widthIn(max = AppDimens.ArticleReadingMaxWidth)
                        .fillMaxWidth()
                        .fillMaxHeight(0.92f)
                        .graphicsLayer { translationY = size.height * (1f - progress.value) },
                ) {
                    CompositionLocalProvider(LocalPageTurnPane provides null) {
                        content(emojiPickerState, handleDismiss)
                    }
                }
            }
        }
    }
    val overlayHost = LocalNavEntryOverlayHost.current
    if (overlayHost != null) {
        overlayHost.Overlay(key = overlayKey) {
            PlatformPredictiveBackHandler(
                enabled = true,
                onProgress = { fraction ->
                    if (!emojiPickerState.value && dismissJob?.isActive != true) {
                        scope.launch { progress.snapTo(1f - fraction.coerceIn(0f, 1f)) }
                    }
                },
                onCancel = {
                    if (!emojiPickerState.value && dismissJob?.isActive != true) {
                        scope.launch { progress.animateTo(1f) }
                    }
                },
                onBack = handleDismiss,
            )
            sheetBody()
        }
    } else {
        RegisterOverlayBlur()
        AppWindowDialog(
            onDismissRequest = handleDismiss,
            properties = commentDialogProperties,
        ) {
            sheetBody()
        }
    }
}

/** 草稿、子目标和滚动状态跨关闭与导航保存，调用方不要条件性卸载此组件。 */
@Composable
internal fun CommentScreenComponent(
    showComments: Boolean,
    onDismiss: () -> Unit,
    content: NavDestination,
    isZhPlusAuthorContent: Boolean = false,
    commentSegments: Map<String, com.github.zly2006.zhihu.util.SegmentHighlightSpan> = emptyMap(),
    threads: CommentThreadState = rememberCommentThreadState(content),
    rootHeader: (@Composable () -> Unit)? = null,
) {
    val settings = rememberSettingsStore()
    var pendingCommentId by rememberSaveable(content) {
        mutableStateOf(CommentNavigationHandoff.consumeCommentId(content))
    }
    val entryLifecycle = LocalLifecycleOwner.current.lifecycle
    val hostLifecycle = LocalNavHostLifecycleOwner.current?.lifecycle
    var entryOnTop by remember(entryLifecycle, hostLifecycle) {
        mutableStateOf(
            hostLifecycle == null ||
                hostLifecycle.currentState != Lifecycle.State.RESUMED ||
                entryLifecycle.currentState == Lifecycle.State.RESUMED,
        )
    }
    var externalPickerActive by remember { mutableStateOf(false) }
    LaunchedEffect(entryLifecycle, hostLifecycle) {
        merge(entryLifecycle.currentStateFlow, hostLifecycle?.currentStateFlow ?: entryLifecycle.currentStateFlow).collect {
            if (entryLifecycle.currentState == Lifecycle.State.RESUMED) externalPickerActive = false
            // 宿主暂停或选图保持组合；仅前台页面覆盖隐藏窗口，不执行 dismiss。
            if (hostLifecycle == null || hostLifecycle.currentState == Lifecycle.State.RESUMED) {
                entryOnTop = entryLifecycle.currentState == Lifecycle.State.RESUMED
            }
        }
    }
    val commentsWanted = showComments || pendingCommentId != null
    val usesNavEntryOverlay = LocalNavEntryOverlayHost.current != null
    val commentsVisible = commentsWanted && (usesNavEntryOverlay || entryOnTop || (hostLifecycle == null && externalPickerActive))
    var authorCommentPolicyAcknowledged by remember {
        mutableStateOf(settings.getBoolean(ZH_PLUS_AUTHOR_COMMENT_POLICY_ACKNOWLEDGED_KEY, false))
    }
    val contentStateKey = content.commentThreadKey()
    val panelKey = "$contentStateKey:${currentCompositeKeyHashCode.hashCode()}"
    val commentClient = rememberZhihuAccountStore().client
    val accountId = commentClient.load().accountIdentityKey() ?: "guest"
    val childCommentSaver = remember(accountId) { activeChildCommentSaver(accountId) }
    var childPanel by rememberSaveable(contentStateKey, commentClient, saver = childCommentSaver) {
        mutableStateOf<ChildCommentPanel?>(null)
    }
    val tabState = rememberSaveable(contentStateKey, commentClient, pendingCommentId) { mutableStateOf(CommentPanelTab.Normal) }
    var rootListResetToken by rememberSaveable(contentStateKey) { mutableIntStateOf(0) }
    val forwardListState = rememberSaveable(contentStateKey, commentClient, rootListResetToken, saver = LazyListState.Saver) {
        LazyListState()
    }
    val sentenceListState = rememberSaveable(contentStateKey, rootListResetToken, saver = LazyListState.Saver) {
        LazyListState()
    }
    val rootListState = rememberSaveable(
        contentStateKey,
        rootListResetToken,
        saver = LazyListState.Saver,
    ) {
        LazyListState()
    }
    val child = childPanel
    val childTarget = child?.parent?.clickTarget
    val childDraftKey = childTarget?.commentThreadKey()
    var childListResetToken by rememberSaveable(contentStateKey) { mutableIntStateOf(0) }
    val childListState = rememberSaveable(
        contentStateKey,
        childDraftKey,
        childListResetToken,
        saver = LazyListState.Saver,
    ) {
        LazyListState()
    }

    fun dismissRootComments() {
        pendingCommentId = null
        childPanel = null
        rootListResetToken += 1
        childListResetToken += 1
        onDismiss()
    }

    fun dismissChildComments() {
        childPanel = null
        childListResetToken += 1
    }

    val voicePlayer = key(commentClient) { rememberVoiceCommentPlayer() }
    CompositionLocalProvider(LocalVoiceCommentPlayer provides voicePlayer) {
        if (commentsVisible) {
            CommentDialogSheet(onDismissRequest = ::dismissRootComments, overlayKey = "$panelKey:root") { emojiPickerState, requestDismiss ->
                CommentScreen(
                    content = { content },
                    onDismiss = requestDismiss,
                    initialCommentId = pendingCommentId,
                    viewModelKeyPrefix = "$panelKey:root",
                    onChildCommentClick = { commentItem, restriction ->
                        if (commentItem.clickTarget != null) {
                            childPanel = ChildCommentPanel(commentItem, replyRestriction = restriction)
                        }
                    },
                    threads = threads,
                    listState = rootListState,
                    readOnly = isZhPlusAuthorContent && !authorCommentPolicyAcknowledged,
                    commentSegments = commentSegments,
                    tabState = tabState,
                    sentenceListState = sentenceListState,
                    forwardListState = forwardListState,
                    pageTurnEnabled =
                        child == null &&
                            (authorCommentPolicyAcknowledged || !isZhPlusAuthorContent),
                    showPageTurnFab = true,
                    onInitialChildCommentResolved = { rootComment, childComment ->
                        childPanel = ChildCommentPanel(rootComment, initialComment = childComment)
                    },
                    rootHeader = rootHeader,
                    emojiPickerState = emojiPickerState,
                    onPickerLaunched = { externalPickerActive = true },
                )
            }
        }

        if (commentsVisible && childTarget != null) {
            CommentDialogSheet(onDismissRequest = ::dismissChildComments, overlayKey = "$panelKey:child") { emojiPickerState, requestDismiss ->
                CommentScreen(
                    content = { childTarget },
                    onDismiss = requestDismiss,
                    activeCommentItem = child.parent,
                    viewModelKeyPrefix = "$panelKey:child",
                    onChildCommentClick = { _, _ -> },
                    threads = threads,
                    parentReplyRestriction = child.replyRestriction,
                    listState = childListState,
                    readOnly = isZhPlusAuthorContent && !authorCommentPolicyAcknowledged,
                    commentSegments = commentSegments,
                    initialComment = child.initialComment,
                    pageTurnEnabled = true,
                    showPageTurnFab = true,
                    emojiPickerState = emojiPickerState,
                    onPickerLaunched = { externalPickerActive = true },
                )
            }
        }
    }

    if (commentsVisible && isZhPlusAuthorContent && !authorCommentPolicyAcknowledged) {
        CommentAuthorPolicyDialog { authorCommentPolicyAcknowledged = true }
    }
}

@Composable
internal fun CommentAuthorPolicyDialog(onAcknowledged: () -> Unit) {
    val settings = rememberSettingsStore()
    AppAlertDialog(
        modifier = Modifier.testTag(ZH_PLUS_AUTHOR_COMMENT_POLICY_DIALOG_TAG),
        onDismissRequest = {},
        title = { Text(CommentsStrings.commentGuidelines) },
        text = {
            Column {
                Text(CommentsStrings.commentGuidelinesFeedback)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = CommentsStrings.commentGuidelinesTopic,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        confirmButton = {
            AppTextButton(
                modifier = Modifier.testTag(ZH_PLUS_AUTHOR_COMMENT_POLICY_CONFIRM_TAG),
                onClick = {
                    settings.putBoolean(ZH_PLUS_AUTHOR_COMMENT_POLICY_ACKNOWLEDGED_KEY, true)
                    onAcknowledged()
                },
            ) {
                Text(CommentsStrings.acknowledgeGuidelines)
            }
        },
    )
}

internal const val ZH_PLUS_AUTHOR_COMMENT_POLICY_ACKNOWLEDGED_KEY = "zhPlusAuthorCommentPolicyAcknowledged"
internal const val ZH_PLUS_AUTHOR_COMMENT_POLICY_DIALOG_TAG = "zh_plus_author_comment_policy_dialog"
internal const val ZH_PLUS_AUTHOR_COMMENT_POLICY_CONFIRM_TAG = "zh_plus_author_comment_policy_confirm"

/** 按线程共享草稿，发送中和禁评状态仅在当前账号会话内有效。 */
internal class CommentThreadState internal constructor(
    private val drafts: MutableMap<String, TextFieldState>,
) {
    private val sendingByDraft = mutableMapOf<TextFieldState, MutableState<Boolean>>()
    internal val closedThreads = mutableStateMapOf<String, String>()

    internal fun draftFor(thread: NavDestination): TextFieldState = drafts.getOrPut(thread.commentThreadKey()) { TextFieldState() }

    internal fun sendingFor(draft: TextFieldState): MutableState<Boolean> = sendingByDraft.getOrPut(draft) { mutableStateOf(false) }

    internal fun closedMessage(thread: NavDestination): String? = closedThreads[thread.commentThreadKey()]
        ?: (thread as? CommentHolder)?.let { closedThreads[it.article.commentThreadKey()] }
}

@Composable
internal fun rememberCommentThreadState(content: NavDestination): CommentThreadState {
    val key = content.commentThreadKey()
    val accounts = rememberZhihuAccountStore()
    val accountId = accounts.session.accountIdentityKey() ?: "guest"
    val drafts = rememberSaveable(key, saver = commentDraftsSaver) { mutableMapOf<String, MutableMap<String, TextFieldState>>() }
    val accountDrafts = drafts.getOrPut(accountId) { mutableMapOf() }
    return remember(key, accounts.client, accountDrafts) { CommentThreadState(accountDrafts) }
}

/** 只保存分账号的文字，不把附件、发送身份或业务缓存带到新客户端。 */
private val commentDraftsSaver = Saver<MutableMap<String, MutableMap<String, TextFieldState>>, List<String>>(
    save = { accounts ->
        buildList {
            accounts.forEach { (accountId, drafts) ->
                drafts.forEach { (thread, state) ->
                    val text = state.text.toString()
                    if (text.isNotEmpty()) addAll(listOf(accountId, thread, text))
                }
            }
        }
    },
    restore = { saved ->
        mutableMapOf<String, MutableMap<String, TextFieldState>>().apply {
            saved.chunked(3).forEach { (accountId, thread, text) ->
                getOrPut(accountId) { mutableMapOf() }[thread] = TextFieldState(text, TextRange(text.length))
            }
        }
    },
)

private data class ChildCommentPanel(
    val parent: CommentItem,
    val initialComment: DataHolder.Comment? = null,
    val replyRestriction: String? = null,
)

private fun activeChildCommentSaver(accountId: String) = Saver<MutableState<ChildCommentPanel?>, List<String>>(
    save = { state ->
        val panel = state.value
        val target = panel?.parent?.clickTarget
        if (target == null) {
            emptyList()
        } else {
            listOf(
                accountId,
                ZhihuJson.json.encodeToString(panel.parent.item),
                ZhihuJson.json.encodeToString(target),
                ZhihuJson.json.encodeToString(panel.initialComment),
                ZhihuJson.json.encodeToString(panel.replyRestriction),
            )
        }
    },
    restore = { saved ->
        mutableStateOf(
            if (saved.size != 5 || saved[0] != accountId) {
                null
            } else {
                runCatching {
                    ChildCommentPanel(
                        parent = CommentItem(
                            item = ZhihuJson.json.decodeFromString<DataHolder.Comment>(saved[1]),
                            clickTarget = ZhihuJson.json.decodeFromString<CommentHolder>(saved[2]),
                        ),
                        initialComment = ZhihuJson.json.decodeFromString<DataHolder.Comment?>(saved[3]),
                        replyRestriction = ZhihuJson.json.decodeFromString<String?>(saved[4]),
                    )
                }.getOrNull()
            },
        )
    },
)
