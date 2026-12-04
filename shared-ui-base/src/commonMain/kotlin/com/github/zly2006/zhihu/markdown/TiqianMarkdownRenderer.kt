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
import androidx.compose.runtime.Composable
import com.github.zly2006.zhihu.ui.components.SegmentCreationRange
import com.github.zly2006.zhihu.util.SegmentHighlightSpan
import com.github.zly2006.zhihu.viewmodel.comment.SegmentCommentEvents
import com.hrm.markdown.parser.ast.Document

expect val isTiqianMarkdownRendererAvailable: Boolean

@Composable
expect fun PlatformTiqianMarkdown(
    document: Document,
    sourceMarkdown: String?,
    sourceHtml: String? = null,
    segmentCommentSnapshot: SegmentCommentEvents.Snapshot? = null,
    imageUrls: List<String>,
    scrollState: ScrollState,
    selectable: Boolean,
    enableScroll: Boolean,
    fontSizeScale: Float,
    lineHeightFromFontSize: Float,
    blockSpacingScale: Float,
    mathFontFamilyId: String?,
    mathFont: CustomMathFontState,
    onLinkClick: (String) -> Unit,
    header: (@Composable () -> Unit)?,
    footer: (@Composable () -> Unit)?,
    onCreateSegment: ((SegmentCreationRange?, Boolean) -> Unit)? = null,
    containingSegmentOf: ((SegmentCreationRange) -> SegmentHighlightSpan?)? = null,
    onCancelSegmentLike: ((SegmentCreationRange?) -> Unit)? = null,
    searchState: MarkdownSearchState? = null,
)

/**
 * 设置项里的「提椠」品牌标题：提椠前端可用的平台给「提椠」两字加拼音行间注（tí qiàn），
 * 其余平台回落为纯文本。文字整体为前缀 + 提椠 + 后缀。
 */
@Composable
expect fun TiqianBrandTitle(prefix: String, suffix: String)
