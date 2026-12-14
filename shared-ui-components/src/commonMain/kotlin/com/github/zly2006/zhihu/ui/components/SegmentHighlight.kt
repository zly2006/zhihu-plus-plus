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

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.staticCompositionLocalOf
import com.github.zly2006.zhihu.data.SegmentInfoMeta
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.ui.platform.rememberPlainTextClipboard
import com.github.zly2006.zhihu.util.SegmentHighlightSpan
import com.github.zly2006.zhihu.viewmodel.comment.SegmentCommentEvents
import com.hrm.markdown.parser.ast.ContainerNode
import com.hrm.markdown.parser.ast.Document
import com.hrm.markdown.parser.ast.Node
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 弹层须在选区子树外承载，避免跨窗口换算选择坐标。 */
val LocalSegmentCommentHost = staticCompositionLocalOf<(SegmentCommentHolder) -> Unit> {
    error("LocalSegmentCommentHost is not provided")
}

data class SegmentActionSheetState(
    val highlight: SegmentHighlightSpan,
    val onDismiss: () -> Unit,
    val onLikeClick: () -> Unit,
    val onCommentClick: () -> Unit,
    val onCopyClick: () -> Unit,
)

val LocalSegmentActionSheetHost = staticCompositionLocalOf<(SegmentActionSheetState?) -> Unit> {
    error("LocalSegmentActionSheetHost is not provided")
}

val LocalOnSegmentHighlightClick = staticCompositionLocalOf<((SegmentHighlightSpan) -> Unit)?> { null }

val LocalOnRequestContentRefresh = staticCompositionLocalOf<(() -> Unit)?> { null }

data class SegmentSelectionTarget(
    val contentId: String,
    val contentType: String,
)

val LocalSegmentSelectionTarget = staticCompositionLocalOf<SegmentSelectionTarget?> { null }

val LocalSegmentRemovedHighlights = staticCompositionLocalOf<SnapshotStateMap<String, Boolean>> {
    mutableStateMapOf()
}

/** 选区被已有划线包住时，使用包含它的最大完整范围，不用重复文字猜偏移。 */
fun findContainingSegmentForSelection(
    range: SegmentCreationRange,
    document: Document,
    metaStates: Map<String, SegmentInfoMeta> = emptyMap(),
    removedHighlights: Map<String, Boolean> = emptyMap(),
): SegmentHighlightSpan? {
    val matches = mutableListOf<SegmentHighlightSpan>()

    fun visit(node: Node) {
        if (node is com.hrm.markdown.parser.ast.Highlight) {
            val nodeText = node.children.readablePlainText()
            val original = node.attributes.toSegmentHighlightSpan(fallbackText = nodeText)
            val span = original?.let {
                val live = metaStates[it.threadKey()]
                it.copy(meta = it.meta.copy(isLike = live?.isLike ?: it.meta.isLike, likeCount = live?.likeCount ?: it.meta.likeCount))
            }
            val start = span?.startOffset
            val end = span?.endOffset
            if (span != null &&
                removedHighlights[span.threadKey()] != true &&
                span.paragraphId == range.paragraphId &&
                start != null &&
                end != null &&
                start <= range.startOffset &&
                end >= range.endOffset
            ) {
                matches += span
            }
        }
        if (node is ContainerNode) node.children.forEach(::visit)
    }
    document.children.forEach(::visit)
    val containing = matches
        .distinctBy(SegmentHighlightSpan::threadKey)
        .maxByOrNull { (it.endOffset ?: 0) - (it.startOffset ?: 0) } ?: return null
    if (!containing.meta.isSpan) return containing
    val key = containing.threadKey()
    return containing.withCompleteText(document.segmentHighlights().filter { it.threadKey() == key })
}

@Composable
fun SegmentHighlightInteractionHost(
    document: Document,
    metaStates: SnapshotStateMap<String, SegmentInfoMeta> = remember { mutableStateMapOf() },
    commentSnapshot: SegmentCommentEvents.Snapshot? = null,
    onError: (String) -> Unit = {},
    onOpenQuotedComments: ((SegmentCommentHolder) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val environment = rememberPageEnvironment(allowGuestAccess = false)
    val accountStore = rememberZhihuAccountStore()
    val copyPlainText = rememberPlainTextClipboard()
    val coroutineScope = rememberCoroutineScope()
    val removedHighlights = LocalSegmentRemovedHighlights.current
    val requestContentRefresh = LocalOnRequestContentRefresh.current
    var selectedHighlight by remember(document, commentSnapshot) { mutableStateOf<SegmentHighlightSpan?>(null) }
    val openSegmentComments = LocalSegmentCommentHost.current
    val showSegmentActionSheet = LocalSegmentActionSheetHost.current
    val highlights = remember(document) { document.segmentHighlights() }
    val onSegmentHighlightClick: (SegmentHighlightSpan) -> Unit = remember(highlights, commentSnapshot, removedHighlights) {
        click@{ span ->
            val key = span.threadKey()
            if (removedHighlights[key] == true) return@click
            val fragments = highlights.filter { it.threadKey() == key }

            /** 点击事件可能只含单个视觉 run，请求必须沿原始属性取完整片段。 */
            val original = fragments.firstOrNull {
                it.paragraphId == span.paragraphId && it.startOffset == span.startOffset && it.endOffset == span.endOffset
            } ?: span
            selectedHighlight = original.withCompleteText(fragments)
        }
    }

    CompositionLocalProvider(
        LocalOnSegmentHighlightClick provides onSegmentHighlightClick,
        content = content,
    )

    val selected = selectedHighlight
    val selectedKey = selected?.threadKey()
    val baseMeta = selected?.meta?.let { original ->
        selectedKey?.let(metaStates::get)?.let { updated ->
            original.copy(isLike = updated.isLike, likeCount = updated.likeCount)
        } ?: original
    }
    val localDelta = selected?.meta?.segIds?.let { commentSnapshot?.effectiveDelta(it) } ?: 0
    val ownDelta = selected?.meta?.segIds?.let { commentSnapshot?.effectiveDelta(it, ownComments = true) } ?: 0
    val selectedMeta = baseMeta?.copy(
        commentCount = (baseMeta.commentCount + localDelta).coerceAtLeast(0),
        myCommentCount = (baseMeta.myCommentCount + ownDelta).coerceAtLeast(0),
    )
    LaunchedEffect(selected, selectedMeta) {
        if (selected == null || selectedKey == null || selectedMeta == null) {
            showSegmentActionSheet(null)
            return@LaunchedEffect
        }
        val commentTarget = selected.copy(meta = selectedMeta).toSegmentCommentHolder()
        if (selectedMeta.commentCount > 0 && commentTarget != null && onOpenQuotedComments == null) {
            selectedHighlight = null
            showSegmentActionSheet(null)
            openSegmentComments(commentTarget)
            return@LaunchedEffect
        }
        showSegmentActionSheet(
            SegmentActionSheetState(
                highlight = selected.copy(meta = selectedMeta),
                onDismiss = {
                    selectedHighlight = null
                    showSegmentActionSheet(null)
                },
                onLikeClick = {
                    if (!accountStore.session.login) {
                        onError(WidgetsStrings.segmentLoginRequired)
                    } else {
                        coroutineScope.launch {
                            try {
                                val updatedMeta = toggleSegmentLike(environment, selected.copy(meta = baseMeta))
                                metaStates[selectedKey] = updatedMeta
                                if (updatedMeta.isLike) removedHighlights.remove(selectedKey)
                                if (!updatedMeta.isLike &&
                                    updatedMeta.likeCount == 0 &&
                                    updatedMeta.commentCount + localDelta <= 0
                                ) {
                                    removedHighlights[selectedKey] = true
                                    requestContentRefresh?.invoke()
                                }
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                onError(WidgetsStrings.segmentActionFailed(error.message ?: WidgetsStrings.tryAgain))
                            }
                        }
                    }
                },
                onCommentClick = {
                    when {
                        commentTarget == null -> {
                            onError(WidgetsStrings.missingParagraphLocation)
                        }

                        onOpenQuotedComments != null -> {
                            onOpenQuotedComments(commentTarget)
                        }

                        else -> {
                            selectedHighlight = null
                            showSegmentActionSheet(null)
                            openSegmentComments(commentTarget)
                        }
                    }
                },
                onCopyClick = {
                    copyPlainText(WidgetsStrings.highlightedPassage, selected.displayText)
                    selectedHighlight = null
                    showSegmentActionSheet(null)
                },
            ),
        )
        if (selectedMeta.commentCount > 0 && commentTarget != null) {
            onOpenQuotedComments?.invoke(commentTarget)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            showSegmentActionSheet(null)
        }
    }
}

fun Map<String, String>.toSegmentHighlightSpan(fallbackText: String? = null): SegmentHighlightSpan? {
    val segIds = get("data-highlight-id")
        .orEmpty()
        .split(',')
        .map(String::trim)
        .filter(String::isNotEmpty)
    if (segIds.isEmpty()) return null
    val text = get("data-highlight-display-text")?.takeIf(String::isNotBlank) ?: fallbackText.orEmpty()
    return SegmentHighlightSpan(
        text = text,
        displayText = text,
        meta = SegmentInfoMeta(
            segIds = segIds,
            isLike = get("data-highlight-is-like")?.toBoolean() ?: false,
            likeCount = get("data-highlight-like-count")?.toIntOrNull() ?: 0,
            commentCount = get("data-highlight-comment-count")?.toIntOrNull() ?: 0,
            myCommentCount = get("data-highlight-my-comment-count")?.toIntOrNull() ?: 0,
            isSpan = get("data-highlight-is-span")?.toBoolean() ?: false,
        ),
        sourceUrl = get("data-highlight-source-url"),
        contentId = get("data-highlight-content-id"),
        contentType = get("data-highlight-content-type"),
        paragraphId = get("data-highlight-pid"),
        startOffset = get("data-highlight-start-offset")?.toIntOrNull(),
        endOffset = get("data-highlight-end-offset")?.toIntOrNull(),
    )
}

fun SegmentHighlightSpan.threadKey(): String = listOf(
    contentType.orEmpty(),
    contentId.orEmpty(),
    meta.segIds.joinToString(","),
).joinToString("|")

private fun List<Node>.readablePlainText(): String = joinToString("") { it.readableText() }

private fun Node.readableText(): String = when (this) {
    is com.hrm.markdown.parser.ast.Text -> literal
    is com.hrm.markdown.parser.ast.SoftLineBreak -> " "
    is com.hrm.markdown.parser.ast.HardLineBreak -> "\n"
    is ContainerNode -> children.readablePlainText()
    is com.hrm.markdown.parser.ast.LeafNode -> literal
}

private fun Document.segmentHighlights(): List<SegmentHighlightSpan> {
    val fragments = mutableListOf<SegmentHighlightSpan>()

    fun visit(node: Node) {
        if (node is com.hrm.markdown.parser.ast.Highlight) {
            val text = node.children.readablePlainText()
            node.attributes.toSegmentHighlightSpan(fallbackText = text)?.let {
                fragments += it.copy(text = text)
            }
        }
        if (node is ContainerNode) node.children.forEach(::visit)
    }
    visit(this)
    return fragments
}

/** 跨段既有划线按原切片连接；段间换行仅用于引文展示，不充当创建坐标。 */
private fun SegmentHighlightSpan.withCompleteText(fragments: List<SegmentHighlightSpan>): SegmentHighlightSpan {
    if (fragments.isEmpty()) return this
    val display = fragments.firstOrNull { it.displayText != it.text }?.displayText ?: buildString {
        var previousParagraph: String? = null
        fragments.forEach { fragment ->
            if (isNotEmpty() && previousParagraph != fragment.paragraphId) append("\n\n")
            append(fragment.text)
            previousParagraph = fragment.paragraphId
        }
    }
    return copy(text = fragments.joinToString("") { it.text }, displayText = display)
}

fun SegmentHighlightSpan.toSegmentCommentHolder(): SegmentCommentHolder? {
    val contentId = contentId ?: return null
    val contentType = contentType ?: return null
    val segmentId = meta.segIds.joinToString(",").takeIf { it.isNotBlank() } ?: return null
    return SegmentCommentHolder(
        contentId = contentId,
        contentType = contentType,
        segmentId = segmentId,
        segmentContent = displayText,
        paragraphId = paragraphId ?: return null,
        startOffset = startOffset ?: return null,
        endOffset = endOffset ?: return null,
    )
}
