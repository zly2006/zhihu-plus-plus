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

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Velocity
import kotlin.math.absoluteValue

object NoOpPagerNestedScrollConnection : NestedScrollConnection

/**
 * 子分页器到达边界后，将同轴拖动交给直接父分页器。
 *
 * 改编自 Apache-2.0 实现，来源为 https://github.com/CodeIdeal/nested-horizontal-pager。
 * 父子分页器禁用默认同轴嵌套滚动连接，由本连接独占交接。
 */
@Composable
fun rememberNestedHorizontalPagerConnection(
    parentState: PagerState,
    childState: PagerState,
): NestedScrollConnection {
    val minimumFlingVelocity = LocalViewConfiguration.current.minimumFlingVelocity

    return remember(parentState, childState, minimumFlingVelocity) {
        object : NestedScrollConnection {
            var parentDragActive = false

            fun scrollParent(deltaX: Float): Offset {
                if (!parentState.isBetweenPages() && !parentState.canScrollInGestureDirection(deltaX)) {
                    parentDragActive = false
                    return Offset.Zero
                }
                val consumed = -parentState.dispatchRawDelta(-deltaX)
                if (consumed.absoluteValue > 0f) parentDragActive = true
                return Offset(consumed, 0f)
            }

            suspend fun settleParent(velocityX: Float) {
                parentDragActive = false
                val targetPage = when {
                    velocityX < -minimumFlingVelocity && parentState.canScrollForward -> parentState.currentPage + 1
                    velocityX > minimumFlingVelocity && parentState.canScrollBackward -> parentState.currentPage - 1
                    else -> parentState.currentPage
                }.coerceIn(0, parentState.pageCount - 1)
                parentState.animateScrollToPage(targetPage)
            }

            fun shouldParentHandleFling(velocityX: Float): Boolean {
                val childAtBoundary = !childState.canScrollInGestureDirection(velocityX)
                val parentCanMove =
                    parentDragActive ||
                        parentState.canScrollInGestureDirection(velocityX) ||
                        parentState.isBetweenPages()
                return parentCanMove &&
                    (parentDragActive || childAtBoundary) &&
                    velocityX.absoluteValue >= minimumFlingVelocity
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.x == 0f) return Offset.Zero
                if (parentDragActive) return scrollParent(available.x)
                if (!childState.isScrollInProgress) return Offset.Zero
                return if (!childState.canScrollInGestureDirection(available.x)) {
                    scrollParent(available.x)
                } else {
                    Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput || available.x == 0f) return Offset.Zero
                return if (parentDragActive || parentState.canScrollInGestureDirection(available.x)) {
                    scrollParent(available.x)
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val childOwnsGesture = parentDragActive || childState.isScrollInProgress
                if (available.x == 0f || !childOwnsGesture || !shouldParentHandleFling(available.x)) {
                    return Velocity.Zero
                }
                settleParent(available.x)
                return available.copy(y = 0f)
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (available.x == 0f) {
                    // 子分页用尽横向速度后，下一次滚动仍须从子分页判定；不干预纵向 fling。
                    if (consumed.y == 0f && available.y == 0f) parentDragActive = false
                    return Velocity.Zero
                }
                val shouldSettle = parentDragActive || parentState.isBetweenPages()
                if (!shouldSettle && !shouldParentHandleFling(available.x)) {
                    return Velocity.Zero
                }
                settleParent(available.x)
                return available.copy(y = 0f)
            }
        }
    }
}

private fun PagerState.canScrollInGestureDirection(deltaX: Float): Boolean = when {
    deltaX < 0f -> canScrollForward
    deltaX > 0f -> canScrollBackward
    else -> false
}

private fun PagerState.isBetweenPages(): Boolean = currentPageOffsetFraction.absoluteValue >= 0.001f
