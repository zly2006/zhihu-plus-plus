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

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.feed.BaseFeedViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** 桌面快捷键和独立刷新入口的输入偏好，不作为列表浮钮的窗口条件。 */
@Composable
expect fun platformPrefersRefreshButton(): Boolean

private val mobileBrowserUa = Regex("Android|iPhone|iPad|iPod|Mobile|Tablet", RegexOption.IGNORE_CASE)
private val desktopBrowserUa = Regex("Windows|Macintosh|Mac OS X|Linux|X11|CrOS", RegexOption.IGNORE_CASE)

internal fun isMobileBrowserUa(ua: String, mobileHint: Boolean, touchPoints: Int): Boolean =
    mobileHint || mobileBrowserUa.containsMatchIn(ua) || (touchPoints > 1 && ua.contains("Macintosh", ignoreCase = true))

internal fun browserPrefersRefreshButton(ua: String, mobileHint: Boolean, touchPoints: Int, fine: Boolean, coarse: Boolean): Boolean =
    !isMobileBrowserUa(ua, mobileHint, touchPoints) && (fine || (!coarse && (touchPoints == 0 || desktopBrowserUa.containsMatchIn(ua))))

/** 空态也接入皮肤的原生嵌套滚动，不伪造可滚动的内容。 */
@Composable
fun Modifier.emptyRefreshViewport(): Modifier = scrollable(rememberScrollableState { 0f }, Orientation.Vertical)

val LocalPullToRefreshViewModel = compositionLocalOf<BaseFeedViewModel?> {
    null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedPullToRefresh(
    viewModel: BaseFeedViewModel,
    padding: PaddingValues = PaddingValues(0.dp),
    showRefreshButton: Boolean = true,
    refreshButtonTag: String = "list_refresh_button",
    scrollState: ScrollableState? = null,
    reverseLayout: Boolean = false,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    FeedPullToRefresh(
        viewModel = viewModel,
        environment = rememberPageEnvironment(viewModel.allowGuestAccess),
        padding = padding,
        showRefreshButton = showRefreshButton,
        refreshButtonTag = refreshButtonTag,
        scrollState = scrollState,
        reverseLayout = reverseLayout,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedPullToRefresh(
    viewModel: BaseFeedViewModel,
    environment: PaginationEnvironment,
    padding: PaddingValues = PaddingValues(0.dp),
    showRefreshButton: Boolean = true,
    refreshButtonTag: String = "list_refresh_button",
    registerKeyboardRefresh: Boolean = true,
    scrollState: ScrollableState? = null,
    reverseLayout: Boolean = false,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val scope = rememberCoroutineScope()
    AppPullToRefreshBox(
        isRefreshing = viewModel.isPullToRefresh,
        onRefresh = {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                viewModel.pullToRefresh(environment)
            }
        },
        refreshEnabled = !viewModel.isLoading,
        showRefreshButton = showRefreshButton,
        refreshButtonTag = refreshButtonTag,
        registerKeyboardRefresh = registerKeyboardRefresh,
        scrollState = scrollState,
        reverseLayout = reverseLayout,
        contentPadding = padding,
        modifier = Modifier.fillMaxSize(),
    ) { remainingPadding ->
        CompositionLocalProvider(LocalPullToRefreshViewModel provides viewModel) {
            content(remainingPadding)
        }
    }
}
