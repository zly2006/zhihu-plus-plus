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

package com.github.zly2006.zhihu.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.navigation.EmptyDetail
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.navigation.isDetailPaneDestination
import com.github.zly2006.zhihu.navigation.isListPaneDestination
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.components.AppBottomBar
import com.github.zly2006.zhihu.ui.components.AppNavigationRail
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTextContextMenuSkin
import com.github.zly2006.zhihu.ui.components.LocalPageTurnPane
import com.github.zly2006.zhihu.ui.components.PageTurnFab
import com.github.zly2006.zhihu.ui.components.PageTurnPane
import com.github.zly2006.zhihu.ui.components.refreshShortcutPane
import com.github.zly2006.zhihu.ui.navigation.AppNavEntry
import com.github.zly2006.zhihu.ui.navigation.AppNavHost
import com.github.zly2006.zhihu.ui.subscreens.FLOATING_BOTTOM_BAR_STYLE_PREFERENCE_KEY

/** 主栈和详情栈共用的条目外框：登记来源列表并限制栏宽，主页可显示侧边栏。 */
@Composable
internal fun ZhihuMainListEntryFrame(
    entry: AppNavEntry,
    navHost: AppNavHost,
    paneState: ZhihuMainPaneState,
    layout: ZhihuMainPaneLayout,
    tabs: ZhihuMainTabs,
    listPaneWidth: Dp,
    navigate: (NavDestination) -> Unit,
    inDetailStack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val destination = entry.destination
    val stackState = if (inDetailStack) paneState.detailStack else paneState.mainStack
    val splitStack = if (inDetailStack) layout.showDetailStackListDetail else layout.showMainStackListDetail
    val listEntry = if (inDetailStack) layout.stacks.detailListEntry else layout.stacks.mainListEntry
    val sourceEntry = remember(entry.id, listEntry?.id) { navHost.listEntryForMainDetail(detailEntryId = entry.id) }
    DisposableEffect(entry.id, sourceEntry?.id) {
        if (sourceEntry != null) {
            stackState.renderedListEntry = sourceEntry
            stackState.renderedDetailEntryId = entry.id
        }
        onDispose {
            if (stackState.renderedDetailEntryId == entry.id) {
                stackState.renderedListEntry = null
                stackState.renderedDetailEntryId = null
            }
        }
    }
    val isSplitListEntry = if (splitStack) {
        entry.id == listEntry?.id
    } else {
        !inDetailStack && layout.isLargeLandscape && destination.isListPaneDestination()
    }

    val ownsListTag = when {
        layout.showDetailStackListDetail -> inDetailStack && isSplitListEntry
        layout.hasMainReadingListContext || inDetailStack -> false
        layout.showMainStackListDetail -> isSplitListEntry
        else -> entry.id == navHost.topEntryId
    }

    /** 退场页按自身目的地测量，不能随新栈顶撑满窗口；同栈分栏时由转场提供栏宽。 */
    val entryPaneModifier = if (isSplitListEntry && !splitStack) {
        Modifier.width(listPaneWidth).fillMaxHeight()
    } else {
        Modifier.fillMaxSize()
    }
    // 主分页和侧栏共用横向安全区。分栏内侧紧贴分隔条，子页面也不应再次避让窗口末端。
    val tabInsets = if (destination == MainTabs) {
        val safe = WindowInsets.safeDrawing
        val innerEdge = if (isSplitListEntry) Modifier.consumeWindowInsets(safe.only(WindowInsetsSides.End)) else Modifier
        innerEdge.windowInsetsPadding(safe.only(WindowInsetsSides.Horizontal))
    } else {
        Modifier
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        Row(
            entryPaneModifier
                .clipToBounds()
                .refreshShortcutPane(entry.id)
                .then(if (ownsListTag) Modifier.testTag("list_pane") else Modifier)
                .then(tabInsets),
        ) {
            if (layout.sideRailEligible && destination == MainTabs) {
                val currentBottomDestination = tabs.pages.getOrNull(tabs.state.pagerState.targetPage)?.bottomDestination
                AppNavigationRail(
                    modifier = Modifier
                        .fillMaxHeight()
                        .onSizeChanged {
                            paneState.navigationRailWidth = with(density) { it.width.toDp() }
                        }.testTag("nav_rail"),
                    items = mainTabBarItems(tabs.pages, currentBottomDestination, tabs.onTabClick),
                )
            }
            Box(Modifier.weight(1f).fillMaxSize()) {
                val parentNavigator = LocalNavigator.current
                CompositionLocalProvider(
                    LocalPageTurnPane provides remember(navHost, entry.id) { PageTurnPane() },
                    LocalIsSplitListPane provides isSplitListEntry,
                    LocalIsDualPaneReading provides (
                        (splitStack || if (inDetailStack) layout.showListDetail else layout.showMainReadingListContext) && destination.isDetailPaneDestination()
                    ),
                    LocalNavigator provides if (splitStack && entry.id == listEntry?.id) {
                        Navigator(
                            onNavigate = { navigate(it) },
                            onNavigateBack = {
                                while (navHost.topEntryId != entry.id && navHost.back()) { }
                                navHost.back()
                            },
                            onReplace = { route ->
                                val replacement = navHost.replace(entry, route)
                                if (!inDetailStack && replacement != null) paneState.replaceDetailOwner(entry.id, replacement.id)
                            },
                        )
                    } else {
                        parentNavigator
                    },
                ) {
                    AppTextContextMenuSkin(content)
                    if (destination != MainTabs && destination != EmptyDetail) PanePageTurnFab()
                }
            }
        }
    }
}

/** 主页条目：分页内容加底栏。 */
@Composable
internal fun ZhihuMainTabsSurface(
    tabs: ZhihuMainTabs,
    isActive: Boolean,
    showBottomBar: Boolean,
    autoHideBottomBar: Boolean,
    floatingBottomBar: Boolean,
    bottomPadding: Dp,
    showHomeTopActions: Boolean,
) {
    // 底栏与列表属于同一条目，返回过程中保留完整的来源页和内容边界。
    val playerPadding = LocalReadingPlayerOverlayPadding.current
    val settings = rememberSettingsStore()
    val floatingStyle by rememberObservedSetting(settings, FLOATING_BOTTOM_BAR_STYLE_PREFERENCE_KEY) {
        getString(FLOATING_BOTTOM_BAR_STYLE_PREFERENCE_KEY, "default")
    }
    AppScaffold(
        modifier = Modifier.fillMaxSize().testTag("main_tabs_surface").nestedScroll(tabs.state.bottomBarScrollConnection),
        bottomBar = {
            Box(Modifier.padding(bottom = playerPadding).heightIn(min = bottomPadding)) {
                if (showBottomBar) {
                    val currentBottomDestination = tabs.pages.getOrNull(tabs.state.pagerState.targetPage)?.bottomDestination
                    AnimatedVisibility(
                        modifier = Modifier.fillMaxWidth().onSizeChanged { if (it.height > 0) tabs.state.navigationBarHeightPx = it.height },
                        visible = !autoHideBottomBar || tabs.state.isBottomBarVisible,
                        enter = slideInVertically(tween(200)) { it },
                        exit = slideOutVertically(tween(200)) { it },
                    ) {
                        AppBottomBar(
                            items = mainTabBarItems(tabs.pages, currentBottomDestination, tabs.onTabClick),
                            floating = floatingBottomBar,
                            floatingStyle = floatingStyle,
                            bottomPadding = bottomPadding,
                        )
                    }
                }
            }
        },
    ) { mainPadding ->
        // 当前栏的朗读面板已计入 mainPadding，列表和浮动控件只预留一次。
        CompositionLocalProvider(LocalReadingPlayerOverlayPadding provides 0.dp) {
            MainTabsPager(
                pagerState = tabs.state.pagerState,
                pages = tabs.pages,
                isActive = isActive,
                scrollToTopTrigger = tabs.state.scrollToTopTrigger,
                innerPadding = mainPadding,
                showHomeTopActions = showHomeTopActions,
            )
            // 翻页按钮按完整底栏避让，底栏自动隐藏时不跟着移动。
            val barHeight = with(LocalDensity.current) { tabs.state.navigationBarHeightPx.toDp() }
            val pageTurnBottom = if (showBottomBar) {
                maxOf(mainPadding.calculateBottomPadding(), playerPadding + maxOf(bottomPadding, barHeight))
            } else {
                mainPadding.calculateBottomPadding()
            }
            val direction = LocalLayoutDirection.current
            Box(
                Modifier.fillMaxSize().padding(
                    start = mainPadding.calculateStartPadding(direction),
                    top = mainPadding.calculateTopPadding(),
                    end = mainPadding.calculateEndPadding(direction),
                    bottom = pageTurnBottom,
                ),
            ) { PageTurnFab() }
        }
    }
}

/** 两栏之间可拖动的分隔条：拖动和微调按当前可见比例计算，松手后把比例写入设置。 */
@Composable
internal fun ZhihuMainPaneDivider(
    modifier: Modifier,
    paneState: ZhihuMainPaneState,
    settings: SettingsStore,
    containerWidth: Dp,
    minimumListWidth: Dp,
    minimumDetailWidth: Dp,
) {
    val usableWidthPx = with(LocalDensity.current) { (containerWidth - LIST_DETAIL_DIVIDER_WIDTH).toPx() }

    fun visibleRatio(ratio: Float) = visibleListPaneRatio(containerWidth, ratio, minimumListWidth, minimumDetailWidth)

    fun adjustBy(delta: Float) {
        if (delta == 0f) return
        val before = visibleRatio(paneState.listPaneRatio)
        val after = visibleRatio(before + delta)
        if (after != before) paneState.previewListPaneRatio = after
    }

    DisposableEffect(paneState) {
        onDispose { paneState.previewListPaneRatio = null }
    }
    ListDetailDivider(
        modifier = modifier,
        onDrag = { deltaPx -> if (usableWidthPx > 0f) adjustBy(deltaPx / usableWidthPx) },
        onAdjustBy = ::adjustBy,
        onDragStopped = {
            paneState.previewListPaneRatio?.let { ratio ->
                settings.putFloat(LANDSCAPE_LIST_PANE_RATIO_KEY, visibleRatio(ratio))
                paneState.previewListPaneRatio = null
            }
        },
    )
}

/** 覆盖时保留活组合与原栏宽，不以零宽重排正文；不放置隐藏页，返回只恢复原布局。 */
@Composable
internal fun Modifier.retainVisibleConstraints(visible: Boolean): Modifier {
    var visibleConstraints by remember { mutableStateOf<Constraints?>(null) }
    return this.layout { measurable, constraints ->
        if (visible) visibleConstraints = constraints
        val placeable = measurable.measure(if (visible) constraints else visibleConstraints ?: constraints)
        layout(if (visible) placeable.width else 0, if (visible) placeable.height else 0) {
            if (visible) placeable.placeRelative(0, 0)
        }
    }
}
