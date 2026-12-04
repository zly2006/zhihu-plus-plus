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

package com.github.zly2006.zhihu.markdown

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalUriHandler
import com.github.zly2006.zhihu.data.SegmentInfoMeta
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.platform.rememberImageGalleryOpener
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.comments.CommentPanel
import com.github.zly2006.zhihu.ui.comments.CommentPanelTarget
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.LocalOnRequestContentRefresh
import com.github.zly2006.zhihu.ui.components.LocalOnSegmentHighlightClick
import com.github.zly2006.zhihu.ui.components.LocalSegmentActionSheetHost
import com.github.zly2006.zhihu.ui.components.LocalSegmentCommentHost
import com.github.zly2006.zhihu.ui.components.LocalSegmentMetaStates
import com.github.zly2006.zhihu.ui.components.LocalSegmentRemovedHighlights
import com.github.zly2006.zhihu.ui.components.LocalSegmentSelectionTarget
import com.github.zly2006.zhihu.ui.components.SegmentActionSheet
import com.github.zly2006.zhihu.ui.components.SegmentActionSheetContent
import com.github.zly2006.zhihu.ui.components.SegmentActionSheetState
import com.github.zly2006.zhihu.ui.components.SegmentCreationRange
import com.github.zly2006.zhihu.ui.components.SegmentHighlightInteractionHost
import com.github.zly2006.zhihu.ui.components.createSegmentReactions
import com.github.zly2006.zhihu.ui.components.findContainingSegmentForSelection
import com.github.zly2006.zhihu.ui.components.threadKey
import com.github.zly2006.zhihu.ui.components.toSegmentCommentHolder
import com.github.zly2006.zhihu.ui.components.toSegmentHighlightSpan
import com.github.zly2006.zhihu.ui.components.toggleSegmentLike
import com.github.zly2006.zhihu.ui.rememberObservedSetting
import com.github.zly2006.zhihu.ui.subscreens.PREF_BLOCK_SPACING
import com.github.zly2006.zhihu.ui.subscreens.PREF_FONT_SIZE
import com.github.zly2006.zhihu.ui.subscreens.PREF_LINE_HEIGHT
import com.github.zly2006.zhihu.util.SegmentHighlightSpan
import com.github.zly2006.zhihu.viewmodel.comment.SegmentCommentEvents
import com.hrm.markdown.parser.ast.Document
import com.hrm.markdown.renderer.InlineElementKinds
import com.hrm.markdown.renderer.MarkdownInlineElementClickEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** 阅读宿主已统一限制标题、正文和操作栏宽度时，渲染器不再二次缩窄。 */
val LocalMarkdownWidthManagedByHost = staticCompositionLocalOf { false }

/** 段评弹层占用独立窗口时，正文让出翻页目标，避免全局翻页按钮被遮挡。 */
val LocalOnSegmentCommentsVisibleChange = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

/** [onContentReadyChange] 在正文可渲染且完成布局后通知就绪；正文、字体或引擎替换时先撤销就绪。 */
@Composable
fun RenderMarkdown(
    html: String,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    selectable: Boolean = true,
    enableScroll: Boolean = true,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    useTiqianRenderer: Boolean = false,
    searchState: MarkdownSearchState? = null,
    sourceHtml: String? = html,
    segmentCommentSnapshot: SegmentCommentEvents.Snapshot? = null,
    onContentReadyChange: ((Boolean) -> Unit)? = null,
) {
    val document = remember(html) { htmlToMdAst(html) }
    RenderMarkdownDocument(
        document = document,
        sourceMarkdown = null,
        sourceHtml = sourceHtml,
        segmentCommentSnapshot = segmentCommentSnapshot,
        onContentReadyChange = onContentReadyChange,
        modifier = modifier,
        scrollState = scrollState,
        selectable = selectable,
        enableScroll = enableScroll,
        header = header,
        footer = footer,
        useTiqianRenderer = useTiqianRenderer,
        searchState = searchState,
    )
}

@Composable
fun RenderMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    selectable: Boolean = true,
    enableScroll: Boolean = true,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    useTiqianRenderer: Boolean = false,
    searchState: MarkdownSearchState? = null,
) {
    val document = remember(markdown) { markdownToMdAst(markdown) }
    RenderMarkdownDocument(
        document = document,
        sourceMarkdown = markdown,
        sourceHtml = null,
        segmentCommentSnapshot = null,
        onContentReadyChange = null,
        modifier = modifier,
        scrollState = scrollState,
        selectable = selectable,
        enableScroll = enableScroll,
        header = header,
        footer = footer,
        useTiqianRenderer = useTiqianRenderer,
        searchState = searchState,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RenderMarkdownDocument(
    document: Document,
    sourceMarkdown: String?,
    sourceHtml: String?,
    segmentCommentSnapshot: SegmentCommentEvents.Snapshot?,
    onContentReadyChange: ((Boolean) -> Unit)?,
    modifier: Modifier,
    scrollState: ScrollState,
    selectable: Boolean,
    enableScroll: Boolean,
    header: (@Composable () -> Unit)?,
    footer: (@Composable () -> Unit)?,
    useTiqianRenderer: Boolean,
    searchState: MarkdownSearchState?,
) {
    val previewImageUrls = remember(document) { document.previewImageUrls() }
    val uriHandler = LocalUriHandler.current
    val openImageGallery = rememberImageGalleryOpener()
    val settings = rememberSettingsStore()
    val accountStore = rememberZhihuAccountStore()
    val fontSize by rememberObservedSetting(settings, PREF_FONT_SIZE) { getInt(PREF_FONT_SIZE, 100) }
    val lineHeight by rememberObservedSetting(settings, PREF_LINE_HEIGHT) { getInt(PREF_LINE_HEIGHT, 160) }
    val blockSpacing by rememberObservedSetting(settings, PREF_BLOCK_SPACING) { getInt(PREF_BLOCK_SPACING, 100) }
    val mathFont = rememberCustomMathFont(settings)
    val canRenderContent = mathFont == CustomMathFontState.Default || mathFont is CustomMathFontState.Loaded
    val currentOnContentReadyChange by rememberUpdatedState(onContentReadyChange)

    /** 内容替换后即使尺寸相同，也要重新确认这一版正文已布局。 */
    val contentReadyModifier = remember(document, mathFont, useTiqianRenderer) {
        Modifier.onGloballyPositioned { currentOnContentReadyChange?.invoke(true) }
    }
    DisposableEffect(document, mathFont, useTiqianRenderer) {
        currentOnContentReadyChange?.invoke(false)
        onDispose { currentOnContentReadyChange?.invoke(false) }
    }
    val creationClient = accountStore.client
    val creationTarget = LocalSegmentSelectionTarget.current

    /** 菜单关闭和高亮刷新不取消请求；换号、换正文才释放旧请求及反馈。 */
    val creationScope = key(creationClient, creationTarget, sourceHtml, sourceMarkdown) { rememberCoroutineScope() }
    var segmentCommentTarget by remember(creationScope) { mutableStateOf<SegmentCommentHolder?>(null) }
    // 首次打开后保持真实面板原位，关闭时不丢草稿，也不绕过列表重置。
    var lastSegmentCommentTarget by remember(creationScope) { mutableStateOf<SegmentCommentHolder?>(null) }
    val currentOnSegmentCommentsVisibleChange by rememberUpdatedState(LocalOnSegmentCommentsVisibleChange.current)

    /** 同步交接正文和段评的翻页目标，避免延后通知造成空帧。 */
    fun setSegmentCommentTarget(target: SegmentCommentHolder?) {
        if (segmentCommentTarget == target) return
        if (target != null) lastSegmentCommentTarget = target
        segmentCommentTarget = target
        currentOnSegmentCommentsVisibleChange(target != null)
    }
    DisposableEffect(creationScope) {
        onDispose { setSegmentCommentTarget(null) }
    }
    var segmentActionSheetState by remember(creationScope) { mutableStateOf<SegmentActionSheetState?>(null) }
    val segmentMetaStates: SnapshotStateMap<String, SegmentInfoMeta> = remember(creationScope) { mutableStateMapOf() }
    val removedSegmentHighlights: SnapshotStateMap<String, Boolean> = remember(creationScope) { mutableStateMapOf() }
    LaunchedEffect(document, creationScope) {
        val activeMetas = renderMarkdownActiveSegmentMetas(document)
        /** 服务端可能回传旧正文；取消标记保留到划线从响应消失。 */
        removedSegmentHighlights.keys.filter { it !in activeMetas }.forEach(removedSegmentHighlights::remove)
        segmentMetaStates.keys
            .filter { key ->
                val server = activeMetas[key]
                val local = segmentMetaStates[key]
                server == null || (server.isLike == local?.isLike && server.likeCount == local.likeCount)
            }.forEach(segmentMetaStates::remove)
    }
    val requestContentRefresh = LocalOnRequestContentRefresh.current

    /** 在下方上下文提供者内消费评论目标，才能读取本正文的评论宿主。 */
    var pendingCommentTarget by remember(creationScope) { mutableStateOf<SegmentCommentHolder?>(null) }
    val creationEnvironment = rememberPageEnvironment(allowGuestAccess = false)
    var segmentError by remember(creationScope) { mutableStateOf<(() -> String)?>(null) }
    var processingSegment by remember(creationScope) { mutableStateOf(false) }

    suspend fun ensureSegmentRequestIsCurrent() {
        currentCoroutineContext().ensureActive()
        if (accountStore.client !== creationClient) throw CancellationException("段评操作所属账号已切换")
    }

    val onCreateSegment: (SegmentCreationRange?, Boolean) -> Unit = { range, openCommentEditor ->
        val target = creationTarget
        val existing = range
            ?.let { findContainingSegmentForSelection(it, document, segmentMetaStates, removedSegmentHighlights) }
            ?.takeIf { it.contentId == target?.contentId && it.contentType == target?.contentType }
        when {
            processingSegment -> segmentError = { ReaderStrings.segmentBusy }
            target == null -> segmentError = { ReaderStrings.segmentUnsupported }
            sourceHtml == null -> segmentError = { ReaderStrings.segmentSourceMissing }
            range == null || range.text.isBlank() -> segmentError = { ReaderStrings.segmentSelectionInvalid }
            (existing == null || openCommentEditor) && range.text.length < 5 -> segmentError = { ReaderStrings.segmentSelectionTooShort }
            !accountStore.session.login -> segmentError = { ReaderStrings.segmentSignInRequired }
            existing != null && openCommentEditor -> {
                pendingCommentTarget = existing.toSegmentCommentHolder()
                if (pendingCommentTarget == null) segmentError = { ReaderStrings.segmentLocationMissing }
            }
            existing?.meta?.isLike == true -> segmentError = { ReaderStrings.segmentAlreadyLiked }
            else -> {
                segmentError = null
                processingSegment = true
                creationScope.launch {
                    try {
                        ensureSegmentRequestIsCurrent()
                        if (existing != null) {
                            val updated = toggleSegmentLike(creationEnvironment, existing)
                            ensureSegmentRequestIsCurrent()
                            val existingKey = existing.threadKey()
                            segmentMetaStates[existingKey] = updated
                            removedSegmentHighlights.remove(existingKey)
                            requestContentRefresh?.invoke()
                            return@launch
                        }
                        val (_, segId) = createSegmentReactions(creationEnvironment, target, listOf(range)).single()
                        ensureSegmentRequestIsCurrent()
                        segmentError = null
                        val createdKey = listOf(target.contentType, target.contentId, segId).joinToString("|")
                        removedSegmentHighlights.remove(createdKey)
                        segmentMetaStates.remove(createdKey)
                        if (openCommentEditor) {
                            pendingCommentTarget = SegmentCommentHolder(
                                contentId = target.contentId,
                                contentType = target.contentType,
                                segmentId = segId,
                                segmentContent = range.text,
                                paragraphId = range.paragraphId,
                                startOffset = range.startOffset,
                                endOffset = range.endOffset,
                            )
                        }
                        requestContentRefresh?.invoke()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        ensureSegmentRequestIsCurrent()
                        segmentError = { ReaderStrings.segmentActionFailed(error.message?.takeIf(String::isNotBlank) ?: ReaderStrings.pleaseRetry) }
                    } finally {
                        processingSegment = false
                    }
                }
            }
        }
    }
    val onCancelSegmentLike: (SegmentCreationRange?) -> Unit = { range ->
        val liked = range?.let { findContainingSegmentForSelection(it, document, segmentMetaStates, removedSegmentHighlights) }?.takeIf { it.meta.isLike }
        when {
            processingSegment -> segmentError = { ReaderStrings.segmentBusy }
            !accountStore.session.login -> segmentError = { ReaderStrings.segmentSignInRequired }
            range == null -> segmentError = { ReaderStrings.segmentNotFound }
            liked == null -> segmentError = { ReaderStrings.segmentChanged }
            else -> {
                segmentError = null
                processingSegment = true
                creationScope.launch {
                    try {
                        ensureSegmentRequestIsCurrent()
                        val updated = toggleSegmentLike(creationEnvironment, liked)
                        ensureSegmentRequestIsCurrent()
                        segmentError = null
                        val key = liked.threadKey()
                        segmentMetaStates[key] = updated
                        val commentDelta = segmentCommentSnapshot?.effectiveDelta(liked.meta.segIds) ?: 0
                        if (updated.likeCount == 0 && updated.commentCount + commentDelta <= 0) {
                            removedSegmentHighlights[key] = true
                        }
                        requestContentRefresh?.invoke()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        ensureSegmentRequestIsCurrent()
                        segmentError = { ReaderStrings.segmentUnlikeFailed(error.message?.takeIf(String::isNotBlank) ?: ReaderStrings.pleaseRetry) }
                    } finally {
                        processingSegment = false
                    }
                }
            }
        }
    }
    val containingSegmentProvider: (SegmentCreationRange) -> SegmentHighlightSpan? = { range ->
        findContainingSegmentForSelection(range, document, segmentMetaStates, removedSegmentHighlights)
    }
    CompositionLocalProvider(
        LocalSegmentCommentHost provides { target ->
            segmentActionSheetState?.onDismiss?.invoke()
            setSegmentCommentTarget(target)
        },
        LocalSegmentActionSheetHost provides { state ->
            if (state == null && segmentActionSheetState != null) setSegmentCommentTarget(null)
            segmentActionSheetState = state
        },
        LocalSegmentMetaStates provides segmentMetaStates,
        LocalSegmentRemovedHighlights provides removedSegmentHighlights,
    ) {
        val openSegmentComments = LocalSegmentCommentHost.current
        LaunchedEffect(pendingCommentTarget) {
            pendingCommentTarget?.let { target ->
                pendingCommentTarget = null
                openSegmentComments(target)
            }
        }
        SegmentHighlightInteractionHost(
            document,
            segmentMetaStates,
            segmentCommentSnapshot,
            onError = { message -> segmentError = { message } },
            onOpenQuotedComments = ::setSegmentCommentTarget,
        ) {
            Box(
                modifier = if (canRenderContent && onContentReadyChange != null) {
                    modifier.then(contentReadyModifier)
                } else {
                    modifier
                },
            ) {
                NoDoubleClickSelectionScope {
                    if (MathFontStatus(mathFont)) return@NoDoubleClickSelectionScope
                    val onSegmentClick = LocalOnSegmentHighlightClick.current
                    val onInlineElementClick: (MarkdownInlineElementClickEvent) -> Unit = { event ->
                        if (event.kind == InlineElementKinds.Highlight) {
                            /** 非跨段划线缺少 display-text 属性，事件文本用于补全引文。 */
                            event.attributes
                                .toSegmentHighlightSpan(fallbackText = event.text)
                                ?.let { onSegmentClick?.invoke(it) }
                        }
                    }
                    val segmentUnderlineColor = MaterialTheme.colorScheme.outlineVariant
                    val segmentCommentColor = MaterialTheme.colorScheme.primary
                    val segmentCommentPainter = rememberVectorPainter(Icons.AutoMirrored.Filled.Comment)
                    RenderMarkdownContent(
                        document = document,
                        sourceMarkdown = sourceMarkdown,
                        sourceHtml = sourceHtml,
                        segmentCommentSnapshot = segmentCommentSnapshot,
                        scrollState = scrollState,
                        selectable = selectable,
                        enableScroll = enableScroll,
                        header = header,
                        footer = footer,
                        useTiqianRenderer = useTiqianRenderer,
                        searchState = searchState,
                        previewImageUrls = previewImageUrls,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        blockSpacing = blockSpacing,
                        settings = settings,
                        mathFont = mathFont,
                        onLinkClick = uriHandler::openUri,
                        onInlineElementClick = onInlineElementClick,
                        segmentUnderlineColor = segmentUnderlineColor,
                        segmentCommentColor = segmentCommentColor,
                        segmentCommentPainter = segmentCommentPainter,
                        openImageGallery = openImageGallery,
                        onCreateSegment = onCreateSegment,
                        containingSegmentProvider = containingSegmentProvider,
                        onCancelSegmentLike = onCancelSegmentLike,
                        removedSegmentHighlights = removedSegmentHighlights,
                        segmentMetaStates = segmentMetaStates,
                    )
                }
            }
        }
    }
    lastSegmentCommentTarget?.let { target ->
        CommentPanel(
            showComments = segmentCommentTarget != null,
            onDismiss = {
                segmentActionSheetState?.onDismiss?.invoke()
                setSegmentCommentTarget(null)
            },
            target = CommentPanelTarget(target),
            rootHeader = segmentActionSheetState?.let { state -> { SegmentActionSheetContent(state) } },
        )
    }
    if (segmentCommentTarget == null) {
        segmentActionSheetState?.let { state -> SegmentActionSheet(state) }
    }
    segmentError?.let { message ->
        AppDialog(
            title = ReaderStrings.segmentNotice,
            summary = message(),
            confirmText = ReaderStrings.gotIt,
            onDismissRequest = { segmentError = null },
            onConfirm = { segmentError = null },
        )
    }
}
