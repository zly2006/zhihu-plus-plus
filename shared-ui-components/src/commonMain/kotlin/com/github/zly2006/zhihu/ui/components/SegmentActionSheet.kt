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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.zly2006.zhihu.i18n.WidgetsStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SegmentActionSheet(state: SegmentActionSheetState) {
    val sheetState = rememberAppBottomSheetState()
    AppBottomSheet(onDismissRequest = state.onDismiss, sheetState = sheetState) {
        SegmentActionSheetContent(state, sheetState)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SegmentActionSheetContent(state: SegmentActionSheetState, sheetState: AppBottomSheetState? = null) {
    val highlight = state.highlight
    val textScrollState = rememberScrollState()
    val overflowTolerance = with(LocalDensity.current) { 1.dp.roundToPx() }
    val hasMeasuredOverflow = textScrollState.viewportSize > 0 &&
        textScrollState.maxValue > overflowTolerance
    val showTopDivider = hasMeasuredOverflow && textScrollState.value > overflowTolerance
    val showBottomDivider = hasMeasuredOverflow &&
        textScrollState.value < textScrollState.maxValue - overflowTolerance
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        content = {
            Text(
                text = WidgetsStrings.highlightedPassage,
                modifier = Modifier.layoutId("title"),
                style = MaterialTheme.typography.titleMedium,
            )
            if (showTopDivider) {
                HorizontalDivider(
                    modifier = Modifier
                        .layoutId("topDivider")
                        .testTag("segment_action_sheet_top_divider"),
                )
            }
            Text(
                text = "“${highlight.displayText}”",
                modifier = Modifier
                    .layoutId("text")
                    .verticalScroll(textScrollState),
                style = MaterialTheme.typography.bodyLarge,
                lineHeight = 24.sp,
            )
            if (showBottomDivider) {
                HorizontalDivider(
                    modifier = Modifier
                        .layoutId("bottomDivider")
                        .testTag("segment_action_sheet_bottom_divider"),
                )
            }
            Row(
                modifier = Modifier
                    .layoutId("actions")
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val actionColors = ButtonDefaults.filledTonalButtonColors()
                val actionColor = appPageActionColor()
                AppButton(
                    onClick = state.onLikeClick,
                    modifier = Modifier.weight(1f),
                    containerColor = actionColors.containerColor,
                    contentColor = actionColors.contentColor,
                ) {
                    AppIcon(
                        imageVector = if (highlight.meta.isLike) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                        contentDescription = if (highlight.meta.isLike) WidgetsStrings.unlike else WidgetsStrings.like,
                        tint = if (highlight.meta.isLike) actionColors.contentColor else actionColor,
                    )
                    Text(
                        text = highlight.meta.likeCount.toString(),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                AppButton(
                    onClick = state.onCommentClick,
                    modifier = Modifier.weight(1f),
                    containerColor = actionColors.containerColor,
                    contentColor = actionColors.contentColor,
                ) {
                    AppIcon(
                        imageVector = Icons.AutoMirrored.Outlined.Comment,
                        contentDescription = WidgetsStrings.comment,
                        tint = actionColor,
                    )
                    Text(
                        text = highlight.meta.commentCount.toString(),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                AppIconButton(onClick = state.onCopyClick) {
                    AppIcon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = WidgetsStrings.copyContent,
                        tint = actionColor,
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val spacing = 12.dp.roundToPx()
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val title = measurables.first { it.layoutId == "title" }.measure(looseConstraints)
        val textMeasurable = measurables.first { it.layoutId == "text" }
        val topDivider = measurables
            .firstOrNull { it.layoutId == "topDivider" }
            ?.measure(looseConstraints)
        val bottomDivider = measurables
            .firstOrNull { it.layoutId == "bottomDivider" }
            ?.measure(looseConstraints)
        val actions = measurables.first { it.layoutId == "actions" }.measure(looseConstraints)
        val naturalTextHeight = textMeasurable
            .maxIntrinsicHeight(constraints.maxWidth)
            .coerceAtMost(constraints.maxHeight)
        val naturalHeight = title.height + naturalTextHeight + actions.height + spacing * 2
        val sheetViewportHeight = if (naturalHeight > constraints.maxHeight / 2) sheetState?.contentViewportHeight(constraints.maxHeight) else null
        val layoutHeight = if (sheetViewportHeight != null) constraints.maxHeight else naturalHeight.coerceAtMost(constraints.maxHeight)
        val visibleHeight = sheetViewportHeight?.coerceIn(
            minimumValue = title.height + actions.height + spacing * 2,
            maximumValue = constraints.maxHeight,
        ) ?: layoutHeight
        val textTop = title.height + spacing
        val actionsTop = visibleHeight - actions.height
        val textBottom = actionsTop - spacing
        val textHeight = (textBottom - textTop).coerceAtLeast(0)
        val text = textMeasurable.measure(
            looseConstraints.copy(maxHeight = textHeight),
        )

        layout(constraints.maxWidth, layoutHeight) {
            title.placeRelative(0, 0)
            text.placeRelative(0, textTop)
            topDivider?.placeRelative(0, textTop - topDivider.height)
            bottomDivider?.placeRelative(0, textBottom - bottomDivider.height)
            actions.placeRelative(0, actionsTop)
        }
    }
}
