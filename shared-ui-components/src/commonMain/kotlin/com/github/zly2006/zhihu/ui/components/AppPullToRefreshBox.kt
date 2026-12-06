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

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp

/** 显式视口优先；未指定时只绑定本容器内唯一的分页列表。 */
@Composable
fun AppPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    refreshEnabled: Boolean = true,
    showRefreshButton: Boolean = true,
    refreshButtonTag: String = "list_refresh_button",
    registerKeyboardRefresh: Boolean = true,
    scrollState: ScrollableState? = null,
    reverseLayout: Boolean = false,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val refresh = { if (refreshEnabled && !isRefreshing) onRefresh() }
    if (registerKeyboardRefresh) RegisterRefreshShortcut(refresh)
    val floatingControlsEnabled = listFloatingControlsEnabled()
    val viewports = remember { mutableStateListOf<ListRefreshViewport>() }
    val layoutDirection = LocalLayoutDirection.current
    val listPadding = if (!floatingControlsEnabled || !showRefreshButton) {
        contentPadding
    } else {
        PaddingValues(
            start = contentPadding.calculateStartPadding(layoutDirection),
            top = contentPadding.calculateTopPadding(),
            end = contentPadding.calculateEndPadding(layoutDirection),
            bottom = contentPadding.calculateBottomPadding() + floatingControlTouchSize(rememberFloatingControlScale()) + AppDimens.Space16 * 2,
        )
    }
    // 列表可延伸到外层底栏下；悬浮按钮的额外留白不是整条视口的遮挡。
    val inheritedObstruction = LocalAppContentPadding.current
    val obscuredPadding = PaddingValues(
        start = maxOf(inheritedObstruction.calculateStartPadding(layoutDirection), contentPadding.calculateStartPadding(layoutDirection)),
        top = maxOf(inheritedObstruction.calculateTopPadding(), contentPadding.calculateTopPadding()),
        end = maxOf(inheritedObstruction.calculateEndPadding(layoutDirection), contentPadding.calculateEndPadding(layoutDirection)),
        bottom = maxOf(inheritedObstruction.calculateBottomPadding(), contentPadding.calculateBottomPadding()),
    )
    AppRefreshGestureBox(isRefreshing, refresh, modifier, contentPadding, refreshEnabled) {
        CompositionLocalProvider(
            LocalListRefreshViewports provides viewports.takeIf { floatingControlsEnabled && scrollState == null },
            LocalAppContentPadding provides obscuredPadding,
        ) {
            content(listPadding)
        }
        val viewport = viewports.singleOrNull()
        ListNavigationButton(
            scrollState = scrollState ?: viewport?.scrollState,
            reverseLayout = if (scrollState != null) reverseLayout else viewport?.reverseLayout ?: reverseLayout,
            isRefreshing = isRefreshing,
            refreshEnabled = refreshEnabled,
            showRefreshButton = showRefreshButton && (scrollState != null || viewports.size <= 1),
            onRefresh = refresh,
            modifier = Modifier.padding(contentPadding),
            testTag = refreshButtonTag,
            floatingControlsEnabled = floatingControlsEnabled,
        )
    }
}
