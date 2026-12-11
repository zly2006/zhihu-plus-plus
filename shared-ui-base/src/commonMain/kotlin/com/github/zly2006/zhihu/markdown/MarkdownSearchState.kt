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

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.hrm.markdown.renderer.MarkdownTextSearchState
import com.hrm.markdown.renderer.rememberMarkdownTextSearchBringIntoViewSpec
import com.hrm.markdown.renderer.rememberMarkdownTextSearchState

@Composable
fun rememberMarkdownSearchState(contentKey: String): MarkdownSearchState = key(contentKey) {
    val state = rememberMarkdownTextSearchState()
    remember(state) { MarkdownSearchState(state) }
}

private val MarkdownSearchMatchColor = Color(0xFFFFEB3B).copy(alpha = 0.35f)
private val MarkdownSearchActiveMatchColor = Color(0xFFFFC107).copy(alpha = 0.7f)

class MarkdownSearchState internal constructor(
    internal val rendererState: MarkdownTextSearchState,
) {
    init {
        rendererState.highlightAllMatches = true
        rendererState.allMatchHighlightColor = MarkdownSearchMatchColor
        rendererState.highlightColor = MarkdownSearchActiveMatchColor
    }

    val matchCount: Int get() = rendererState.matches.size

    fun setQuery(query: String) = rendererState.setQuery(query)

    suspend fun reveal(index: Int): Boolean = rendererState.matches.getOrNull(index)?.let { rendererState.reveal(it) } ?: false

    fun clear() = rendererState.clear()

    @Composable
    fun rememberBringIntoViewSpec(obscuredTopPx: Float, obscuredBottomPx: Float, fallback: BringIntoViewSpec): BringIntoViewSpec =
        rememberMarkdownTextSearchBringIntoViewSpec(rendererState, obscuredTopPx, obscuredBottomPx, fallback)
}
