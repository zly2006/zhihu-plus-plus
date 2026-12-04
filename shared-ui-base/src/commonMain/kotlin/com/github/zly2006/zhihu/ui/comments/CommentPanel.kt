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

package com.github.zly2006.zhihu.ui.comments

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.util.SegmentHighlightSpan

/** 评论目标及页面已有的作者策略、段评上下文；不持有窗口或账号状态。 */
data class CommentPanelTarget(
    val content: NavDestination,
    val isZhPlusAuthorContent: Boolean = false,
    val commentSegments: Map<String, SegmentHighlightSpan> = emptyMap(),
)

typealias CommentPanelContent = @Composable (
    target: CommentPanelTarget,
    showComments: Boolean,
    onDismiss: () -> Unit,
    rootHeader: (@Composable () -> Unit)?,
) -> Unit

/** 应用装配提供实现；在消费位置组合，沿用当前页面的生命周期、账号 store 和窗口层级。 */
val LocalCommentPanel = staticCompositionLocalOf<CommentPanelContent> {
    error("LocalCommentPanel is not provided")
}

/** 隐藏时仍保留组合，草稿和线程状态由原位评论宿主持有。 */
@Composable
fun CommentPanel(
    target: CommentPanelTarget,
    showComments: Boolean,
    onDismiss: () -> Unit,
    rootHeader: (@Composable () -> Unit)? = null,
) {
    LocalCommentPanel.current(target, showComments, onDismiss, rootHeader)
}
