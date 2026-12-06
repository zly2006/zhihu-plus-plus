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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.rememberObservedSetting
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_FAB_OPACITY
import com.github.zly2006.zhihu.ui.subscreens.PREF_FAB_OPACITY
import kotlinx.coroutines.launch

internal class ListRefreshViewport(
    val scrollState: LazyListState,
    val reverseLayout: Boolean,
)

internal val LocalListRefreshViewports = compositionLocalOf<SnapshotStateList<ListRefreshViewport>?> { null }

/** 按可用窗口而非单栏判断；窄分屏即便运行在平板上也没有浮钮。 */
@Composable
fun listFloatingControlsEnabled(): Boolean {
    val window = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) {
        val width = window.width.toDp()
        val height = window.height.toDp()
        width >= 600.dp && height >= 480.dp && platformAllowsListFloatingControls(tabletSized = height >= 600.dp)
    }
}

@Composable
internal expect fun platformAllowsListFloatingControls(tabletSized: Boolean): Boolean

internal fun browserAllowsListFloatingControls(mobile: Boolean, finePointer: Boolean, tabletSized: Boolean): Boolean =
    if (mobile) tabletSized else finePointer

/** 起点按实际滚动方向判断：倒序列表的索引 0 在底部。 */
@Composable
fun BoxScope.ListNavigationButton(
    scrollState: ScrollableState?,
    isRefreshing: Boolean,
    refreshEnabled: Boolean,
    showRefreshButton: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "list_refresh_button",
    reverseLayout: Boolean = false,
    floatingControlsEnabled: Boolean = listFloatingControlsEnabled(),
    defaultBottomGap: Dp = 0.dp,
) {
    val placementState = rememberSaveableStateHolder()
    if (!floatingControlsEnabled || (scrollState == null && !showRefreshButton)) return
    val canGoBack = scrollState != null &&
        scrollState.canScrollBackward &&
        scrollState.lastScrolledBackward &&
        (scrollState is LazyListState || scrollState is ScrollState)
    val showRefresh = showRefreshButton && scrollState?.canScrollBackward != true
    val scope = rememberCoroutineScope()
    val scale = rememberFloatingControlScale()
    Box(Modifier.matchParentSize().then(modifier).padding(start = AppDimens.Space16, end = AppDimens.Space16, bottom = AppDimens.Space16)) {
        placementState.SaveableStateProvider("position") {
            DraggableFloatingPlacement(
                modifier = Modifier,
                initiallyOnLeft = LocalLayoutDirection.current == LayoutDirection.Rtl,
                defaultBottomGap = defaultBottomGap,
            ) { draggableModifier ->
                if (!canGoBack && !showRefresh) {
                    // 隐藏时保留同栏拖放位置，但不阻挡列表的命中测试。
                    Spacer(Modifier.size(floatingControlTouchSize(scale)))
                    return@DraggableFloatingPlacement
                }
                val settings = rememberSettingsStore()
                val opacity by rememberObservedSetting(settings, PREF_FAB_OPACITY) {
                    getInt(PREF_FAB_OPACITY, DEFAULT_FAB_OPACITY).coerceIn(10, 100) / 100f
                }
                val refreshing = showRefresh && isRefreshing
                val label = when {
                    refreshing -> WidgetsStrings.refreshing
                    showRefresh -> WidgetsStrings.refresh
                    reverseLayout -> WidgetsStrings.backToLatest
                    else -> WidgetsStrings.backToTop
                }
                // 长按用于拖动，不再挂长按提示；名称由无障碍标签提供。
                ScaledFloatingControl(scale = scale) {
                    AppFilledTonalIconButton(
                        onClick = {
                            if (showRefresh) {
                                if (refreshEnabled && !isRefreshing) onRefresh()
                            } else {
                                scope.launch {
                                    when (scrollState) {
                                        is LazyListState -> scrollState.animateScrollToItem(0)
                                        is ScrollState -> scrollState.animateScrollTo(0)
                                        else -> Unit
                                    }
                                }
                            }
                        },
                        enabled = canGoBack || (refreshEnabled && !isRefreshing),
                        modifier = draggableModifier
                            .size(AppDimens.TouchTarget)
                            .alpha(opacity)
                            .testTag(testTag)
                            .semantics { contentDescription = label },
                    ) {
                        if (refreshing) {
                            AppSpinner(size = AppDimens.IconSizeMedium, color = LocalContentColor.current)
                        } else {
                            AppIcon(
                                imageVector = when {
                                    showRefresh -> Icons.Default.Refresh
                                    reverseLayout -> Icons.Default.VerticalAlignBottom
                                    else -> Icons.Default.VerticalAlignTop
                                },
                                contentDescription = null,
                            )
                        }
                    }
                }
            }
        }
    }
}
