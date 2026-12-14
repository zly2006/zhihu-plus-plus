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

package com.github.zly2006.zhihu.ui.article

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

@Stable
internal class ArticleBottomBarState {
    val offset = Animatable(0f)
    var heightPx by mutableFloatStateOf(0f)
    var isScrollingUp by mutableStateOf(false)
    var showSlot by mutableStateOf(false)
        internal set
    internal var navigationBarHeightPx by mutableFloatStateOf(0f)
    internal var previousDirectionScrollValue by mutableIntStateOf(0)
    internal var previousOffsetScrollValue by mutableIntStateOf(0)
    internal var isSnapping by mutableStateOf(false)

    val visibleHeightPx by derivedStateOf {
        if (showSlot) {
            (heightPx - offset.value).coerceIn(0f, heightPx)
        } else {
            0f
        }
    }
    val obscuredHeightPx by derivedStateOf { navigationBarHeightPx + visibleHeightPx }
}

@Composable
internal fun rememberArticleBottomBarState(
    scrollState: ScrollState,
    autoHide: Boolean,
    scrollDeltaThreshold: Float,
    showSlot: Boolean,
    navigationBarHeightPx: Float,
): ArticleBottomBarState {
    val state = remember { ArticleBottomBarState() }

    SideEffect {
        state.showSlot = showSlot
        state.navigationBarHeightPx = navigationBarHeightPx
    }
    LaunchedEffect(autoHide) {
        if (!autoHide) state.offset.snapTo(0f)
    }
    LaunchedEffect(scrollState, autoHide) {
        snapshotFlow { scrollState.value }.collectLatest { currentScroll ->
            if (abs(currentScroll - state.previousDirectionScrollValue) > scrollDeltaThreshold) {
                state.isScrollingUp = currentScroll < state.previousDirectionScrollValue
                state.previousDirectionScrollValue = currentScroll
            }

            if (!state.isSnapping) {
                val delta = currentScroll - state.previousOffsetScrollValue
                if (autoHide && state.heightPx > 0f) {
                    val deltaBasedOffset = (state.offset.value + delta).coerceIn(0f, state.heightPx)
                    val distanceFromBottom = (scrollState.maxValue - currentScroll).coerceAtLeast(0)
                    if (distanceFromBottom < state.heightPx.toInt()) {
                        val distanceBasedOffset = distanceFromBottom.toFloat().coerceIn(0f, state.heightPx)
                        state.offset.snapTo(minOf(distanceBasedOffset, deltaBasedOffset))
                    } else {
                        state.offset.snapTo(deltaBasedOffset)
                    }
                }
            }
            state.previousOffsetScrollValue = currentScroll
        }
    }

    LaunchedEffect(scrollState, autoHide) {
        snapshotFlow { scrollState.isScrollInProgress }.collectLatest { isScrollInProgress ->
            if (isScrollInProgress) return@collectLatest
            val target = if (autoHide && state.heightPx > 0f) {
                if (state.offset.value > state.heightPx / 2) state.heightPx else 0f
            } else {
                state.offset.value
            }
            if (target != state.offset.value) {
                try {
                    state.isSnapping = true
                    state.offset.animateTo(target, tween(150))
                } finally {
                    state.isSnapping = false
                }
            }
        }
    }

    return state
}

@Composable
internal fun rememberBottomBarAvoidingBringIntoViewSpec(
    obscuredBottomPx: Float,
    obscuredTopPx: Float? = null,
): BringIntoViewSpec {
    val density = LocalDensity.current
    val topInset by rememberUpdatedState(obscuredTopPx ?: with(density) { 110.dp.toPx() })
    val bottomInset by rememberUpdatedState(obscuredBottomPx)
    return remember {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float,
            ): Float {
                val effectiveContainerSize = (containerSize - bottomInset).coerceAtLeast(0f)
                val effectiveContainerTop = topInset.coerceAtMost(effectiveContainerSize)
                val trailingEdge = offset + size
                return when {
                    offset >= effectiveContainerTop && trailingEdge <= effectiveContainerSize -> {
                        0f
                    }

                    offset < effectiveContainerTop && trailingEdge > effectiveContainerSize -> {
                        0f
                    }

                    abs(offset - effectiveContainerTop) < abs(trailingEdge - effectiveContainerSize) -> {
                        offset - effectiveContainerTop
                    }

                    else -> {
                        trailingEdge - effectiveContainerSize
                    }
                }
            }
        }
    }
}
