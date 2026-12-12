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

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.github.zly2006.zhihu.data.SegmentInfoMeta
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.markdown.SEGMENT_SELECTION_BLOCK_ATTRIBUTE
import com.github.zly2006.zhihu.markdown.SegmentSelectionRange
import com.github.zly2006.zhihu.markdown.expandPlainTextSegmentSelection
import com.github.zly2006.zhihu.markdown.validatePlainTextSegmentSelection
import com.github.zly2006.zhihu.util.SegmentHighlightSpan
import com.hrm.markdown.parser.ast.ContainerNode
import com.hrm.markdown.parser.ast.Document
import com.hrm.markdown.parser.ast.Node
import com.hrm.markdown.parser.ast.Paragraph
import com.hrm.markdown.renderer.MarkdownSelectionActions
import com.hrm.markdown.renderer.MarkdownSelectionInfo

internal expect val hrmSelectionToolbarPopupProperties: PopupProperties

@Composable
fun SegmentSelectionToolbar(
    info: MarkdownSelectionInfo,
    actions: MarkdownSelectionActions,
    document: Document,
    sourceHtml: String?,
    onCreateSegment: (SegmentCreationRange?, Boolean) -> Unit,
    containingSegmentOf: ((SegmentCreationRange) -> SegmentHighlightSpan?)? = null,
    onCancelLike: ((SegmentCreationRange?) -> Unit)? = null,
) {
    val selection = remember(info, document) {
        val paragraphs = mutableListOf<Paragraph>()

        fun collect(node: Node) {
            if (node is Paragraph) paragraphs += node
            if (node is ContainerNode) node.children.forEach(::collect)
        }
        collect(document)
        info.ranges.map { selected ->
            val block = selected.blockAttributes[SEGMENT_SELECTION_BLOCK_ATTRIBUTE]
            SegmentSelectionRange(
                paragraph = paragraphs.singleOrNull {
                    block != null &&
                        it.blockAttributes[SEGMENT_SELECTION_BLOCK_ATTRIBUTE] == block &&
                        it.blockAttributes["data-pid"] == selected.blockAttributes["data-pid"]
                },
                blockText = selected.blockText,
                startOffset = selected.startInBlock,
                endOffset = selected.endInBlock,
            )
        }
    }
    val range = remember(info, document, sourceHtml, selection) {
        sourceHtml?.let { validatePlainTextSegmentSelection(it, document, info.text, selection) }?.let {
            SegmentCreationRange(it.paragraphId, it.startOffset, it.endOffset, it.text)
        }
    }

    val containing = range?.let { containingSegmentOf?.invoke(it) }
    val selectedBlock = info.ranges.singleOrNull()
    /** 仅在工具栏初次出现时对齐已有划线；拖动中再次 selectRange 会结束 HRM 正在处理的手柄手势。 */
    LaunchedEffect(actions) {
        val start = containing?.startOffset
        val end = containing?.endOffset
        val selected = selection.singleOrNull()
        if (range != null &&
            selectedBlock != null &&
            selected != null &&
            sourceHtml != null &&
            start != null &&
            end != null &&
            (start != range.startOffset || end != range.endOffset)
        ) {
            expandPlainTextSegmentSelection(sourceHtml, document, selected, start, end)?.let {
                actions.selectRange(selectedBlock.blockStableId, it.startOffset, it.endOffset)
            }
        }
    }

    fun createAndFinish(openCommentEditor: Boolean) {
        actions.dismiss()
        onCreateSegment(range, openCommentEditor)
    }

    /** 向下弹出时，行底以下仍是手柄的触摸区，不属于菜单。 */
    val targetHeight = LocalViewConfiguration.current.minimumTouchTargetSize.height
    val bounds = info.boundsInWindow
    val boundsWithHandles = bounds.copy(bottom = bounds.bottom + with(LocalDensity.current) { targetHeight.toPx() / 2f })
    AppContextMenuPopup(
        popupPositionProvider = remember(boundsWithHandles) { SelectionToolbarPositionProvider(boundsWithHandles) },
        onDismissRequest = actions::dismiss,
        properties = hrmSelectionToolbarPopupProperties,
    ) {
        SegmentSelectionMenu(
            actions = buildSegmentSelectionMenuActions(
                selectedText = info.text,
                liked = containing?.meta?.isLike == true,
                onCopy = actions::copySelection,
                onSelectAll = actions::selectAll,
                onLike = { createAndFinish(openCommentEditor = false) },
                onComment = { createAndFinish(openCommentEditor = true) },
                onCancelLike = onCancelLike?.let { cancel ->
                    { _ ->
                        actions.dismiss()
                        cancel(range)
                    }
                },
            ),
        )
    }
}

class SegmentSelectionMenuItem(
    val label: String,
    val onClick: () -> Unit,
)

data class SegmentDecorationState(
    val visible: Boolean,
    val mine: Boolean,
    val hasComments: Boolean,
)

fun resolveSegmentDecorationState(
    meta: SegmentInfoMeta?,
    removed: Boolean,
    localCommentDelta: Int = 0,
    localOwnCommentDelta: Int = 0,
): SegmentDecorationState {
    if (removed) return SegmentDecorationState(visible = false, mine = false, hasComments = false)
    return SegmentDecorationState(
        visible = true,
        mine = meta != null && (meta.isLike || (meta.commentCount + localCommentDelta > 0 && meta.myCommentCount + localOwnCommentDelta > 0)),
        hasComments = meta != null && meta.commentCount + localCommentDelta > 0,
    )
}

/** 调用方负责关闭菜单。 */
fun buildSegmentSelectionMenuActions(
    selectedText: String,
    liked: Boolean,
    onCopy: () -> Unit,
    onSelectAll: () -> Unit,
    onLike: ((String) -> Unit)?,
    onComment: ((String) -> Unit)?,
    onCancelLike: ((String) -> Unit)?,
): List<SegmentSelectionMenuItem> = buildList {
    add(SegmentSelectionMenuItem(WidgetsStrings.copy, onCopy))
    add(SegmentSelectionMenuItem(WidgetsStrings.selectAll, onSelectAll))
    if (liked && onCancelLike != null) {
        add(SegmentSelectionMenuItem(WidgetsStrings.unlike) { onCancelLike(selectedText) })
    } else if (onLike != null) {
        add(SegmentSelectionMenuItem(WidgetsStrings.like) { onLike(selectedText) })
    }
    if (onComment != null) {
        add(SegmentSelectionMenuItem(WidgetsStrings.comment) { onComment(selectedText) })
    }
}

@Composable
fun SegmentSelectionMenu(actions: List<SegmentSelectionMenuItem>) {
    if (settingSkinIsMiuix()) {
        AppDropdownMenuContent(Modifier.testTag("segment_selection_menu")) {
            actions.forEachIndexed { index, action ->
                AppDropdownMenuItem(
                    text = { Text(action.label) },
                    onClick = action.onClick,
                    modifier = Modifier.testTag("segment_selection_menu_item_$index"),
                )
            }
        }
        return
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (action in actions) {
                TextButton(onClick = action.onClick) {
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
