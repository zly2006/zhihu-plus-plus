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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.account.LoginScreen
import com.github.zly2006.zhihu.filter.ContentOpenFrom
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.CollectionContent
import com.github.zly2006.zhihu.navigation.Collections
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.Daily
import com.github.zly2006.zhihu.navigation.Follow
import com.github.zly2006.zhihu.navigation.History
import com.github.zly2006.zhihu.navigation.Home
import com.github.zly2006.zhihu.navigation.HotList
import com.github.zly2006.zhihu.navigation.Login
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.MyCollections
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.navigation.OnlineHistory
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.ProjectedPanes
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.Search
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.navigation.SentenceSimilarityTest
import com.github.zly2006.zhihu.navigation.TopLevelDestination
import com.github.zly2006.zhihu.navigation.Topic
import com.github.zly2006.zhihu.navigation.Video
import com.github.zly2006.zhihu.navigation.WriteAnswer
import com.github.zly2006.zhihu.navigation.WritePin
import com.github.zly2006.zhihu.navigation.ZhihuNavController
import com.github.zly2006.zhihu.navigation.ZhihuNavEntry
import com.github.zly2006.zhihu.navigation.isAccountDetailDestination
import com.github.zly2006.zhihu.navigation.isDetailPaneDestination
import com.github.zly2006.zhihu.navigation.isReadingDestination
import com.github.zly2006.zhihu.navigation.loginNavigationRequestFlow
import com.github.zly2006.zhihu.navigation.matchesReadingItem
import com.github.zly2006.zhihu.navigation.projectZhihuPanes
import com.github.zly2006.zhihu.platform.PlatformBackHandler
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import com.github.zly2006.zhihu.reading.rememberReadingPlayerController
import com.github.zly2006.zhihu.reading.saveReadingPlaybackSpeed
import com.github.zly2006.zhihu.theme.LocalUiBackdrop
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.NoOpUiBackdrop
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.rememberUiBackdrop
import com.github.zly2006.zhihu.ui.components.AppMainNavigationBar
import com.github.zly2006.zhihu.ui.components.AppNavigationItem
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.CompactReadingPlayerButton
import com.github.zly2006.zhihu.ui.components.NoOpPagerNestedScrollConnection
import com.github.zly2006.zhihu.ui.components.ReadingPlayerBar
import com.github.zly2006.zhihu.ui.components.ReadingQueueSheet
import com.github.zly2006.zhihu.ui.subscreens.AppearanceSettingsScreen
import com.github.zly2006.zhihu.ui.subscreens.BlockedFeedHistoryScreen
import com.github.zly2006.zhihu.ui.subscreens.ColorSchemeScreen
import com.github.zly2006.zhihu.ui.subscreens.ContentFilterSettingsScreen
import com.github.zly2006.zhihu.ui.subscreens.DeveloperSettingsScreen
import com.github.zly2006.zhihu.ui.subscreens.IdentityManagementScreen
import com.github.zly2006.zhihu.ui.subscreens.OpenSourceLicensesScreen
import com.github.zly2006.zhihu.ui.subscreens.ReadingSettingsScreen
import com.github.zly2006.zhihu.ui.subscreens.SettingsSearchScreen
import com.github.zly2006.zhihu.ui.subscreens.SystemAndUpdateSettingsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed class MainTabPage(
    val bottomDestination: TopLevelDestination,
    val key: String,
) {
    data object HomePage : MainTabPage(Home, "home")

    data object FollowPage : MainTabPage(Follow, "follow")

    data object HotListPage : MainTabPage(HotList, "hotlist")

    data object DailyPage : MainTabPage(Daily, "daily")

    data object OnlineHistoryPage : MainTabPage(OnlineHistory, "online_history")

    data object MyCollectionsPage : MainTabPage(MyCollections, "my_collections")

    data object AccountPage : MainTabPage(Account, "account")
}

internal val LocalReadingPlayerOverlayPadding = staticCompositionLocalOf { 0.dp }

/**
 * Zhihu++ 的共享应用主壳。
 *
 * 主壳通过唯一的 [ZhihuNavController] 维护全应用单条逻辑返回栈，并由 [ZhihuNavHost] 按窗口尺寸
 * 投影为单栏或左右双栏布局。顶层 tab 收拢在 [MainTabs] 内部，由主 pager 承载；设置页退出时仅 reload
 * [preferenceState]，不重建导航宿主。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ZhihuMain(
    modifier: Modifier = Modifier,
    navController: ZhihuNavController,
    enableLandscapeListDetail: Boolean = false,
    isListDetailCapable: Boolean = true,
    preferenceState: ZhihuMainPreferenceState,
    isDarkTheme: Boolean,
    articleContent: @Composable (Article, ZhihuNavEntry) -> Unit,
    showMainNavigationBar: Boolean = true,
    showHomeTopActions: Boolean = true,
    onCurrentMainTabDestinationChange: (TopLevelDestination) -> Unit = {},
    sentenceSimilarityContent: @Composable () -> Unit = {
        error("$platformName 暂不支持句子相似度测试")
    },
    blocklistSettingsNlpContent: @Composable (onNavigateBack: () -> Unit) -> Unit = {
        error("$platformName 暂不支持 NLP 智能屏蔽设置")
    },
) = BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val containerWidth = maxWidth
    val isLargeLandscape = canShowLandscapeListDetail(
        enabled = enableLandscapeListDetail,
        deviceSupportsListDetail = isListDetailCapable,
        preferenceEnabled = preferenceState.landscapeListDetailEnabled,
        width = containerWidth,
        height = maxHeight,
    )
    val bottomPadding = ScaffoldDefaults.contentWindowInsets.asPaddingValues().calculateBottomPadding()
    val tapToScrollToTopEnabled = preferenceState.tapToScrollToTopEnabled
    val autoHideBottomBar = preferenceState.autoHideBottomBar
    val collectionDirectBrowseEnabled = preferenceState.collectionDirectBrowseEnabled
    val selectedBottomBarItemKeys = preferenceState.selectedBottomBarItemKeys
    val startDestination = preferenceState.startDestination
    val reloadBottomBarPreferences = preferenceState::reload
    val readingPlayer = rememberReadingPlayerController()
    val readingPlayerState by readingPlayer.state
    val settings = rememberSettingsStore()
    val density = LocalDensity.current
    val currentOnMainTabDestinationChange by rememberUpdatedState(onCurrentMainTabDestinationChange)

    val backStack = navController.currentBackStack
    val currentEntry = backStack.last()
    val projected = remember(backStack, isLargeLandscape) {
        projectZhihuPanes(backStack, isLargeLandscape)
    }
    val selectedContentDestination = (projected as? ProjectedPanes.DualPane)
        ?.right
        ?.destination
        ?.takeIf { it.isReadingDestination() }
    val isOnlyOnMainTabs = projected.activeEntries.singleOrNull()?.destination == MainTabs

    var showReadingQueue by remember { mutableStateOf(false) }
    var isReadingPlayerExpandedByUser by remember { mutableStateOf(false) }
    var readingPlayerHeightPx by remember { mutableIntStateOf(0) }
    val readingPlayerOverlayOffsetState = remember { ReadingPlayerOverlayOffsetState() }
    val readingAutoFollowBlocker = remember { ReadingAutoFollowBlocker() }
    val latestIsLargeLandscape by rememberUpdatedState(isLargeLandscape)

    var previousReadingItem by remember { mutableStateOf(readingPlayerState.currentItem) }
    var pendingAutoFollowFromItem by remember { mutableStateOf<ReadingQueueItem?>(null) }
    val currentReadingItem = readingPlayerState.currentItem
    val isViewingCurrentReadingItem =
        (currentReadingItem != null && projected.activeEntries.any { it.destination.matchesReadingItem(currentReadingItem) }) ||
            (
                pendingAutoFollowFromItem != null &&
                    projected.activeEntries.any { it.destination.matchesReadingItem(pendingAutoFollowFromItem!!) }
            )
    val isReadingPlayerExpanded = readingPlayerState.hasSession &&
        (isViewingCurrentReadingItem || isReadingPlayerExpandedByUser)
    val shouldCompactPlayerOnBackgroundInteraction by rememberUpdatedState(
        isReadingPlayerExpandedByUser && !isViewingCurrentReadingItem,
    )
    val readingPlayerOverlayPadding = when {
        !readingPlayerState.hasSession -> 0.dp
        !isReadingPlayerExpanded -> 0.dp
        readingPlayerHeightPx > 0 -> with(density) { readingPlayerHeightPx.toDp() } + 16.dp
        else -> 16.dp
    }

    LaunchedEffect(readingPlayerState.hasSession) {
        if (!readingPlayerState.hasSession) {
            showReadingQueue = false
            isReadingPlayerExpandedByUser = false
            pendingAutoFollowFromItem = null
            readingPlayerOverlayOffsetState.resetOffset()
        }
    }
    LaunchedEffect(readingPlayerState.currentItem?.key) {
        val prevItem = previousReadingItem
        val currentItem = readingPlayerState.currentItem
        val itemChanged = prevItem != null && currentItem != null && prevItem.key != currentItem.key
        previousReadingItem = currentItem
        if (itemChanged && !readingAutoFollowBlocker.isBlocked && !showReadingQueue) {
            pendingAutoFollowFromItem = prevItem
            try {
                withFrameNanos { }
                if (!readingAutoFollowBlocker.isBlocked && !showReadingQueue) {
                    navController.openReadingDestination(
                        destination = currentItem.toDestination(readingPlayerState.sourceId),
                        isLargeLandscape = latestIsLargeLandscape,
                        previousPlayingItem = prevItem,
                        autoFollowOnly = true,
                    )
                }
            } finally {
                pendingAutoFollowFromItem = null
            }
        }
    }

    // 离开文章页时恢复系统状态栏（只在实际切换时触发）
    val isOnArticle = projected.activeEntries.any { it.destination is Article }
    LaunchedEffect(currentEntry.id) {
        isReadingPlayerExpandedByUser = false
        if (!isOnArticle) readingPlayerOverlayOffsetState.clearRoute()
    }
    var wasOnArticle by remember { mutableStateOf(false) }
    if (!isOnArticle && wasOnArticle) {
        LeaveImmersiveModeCleanup()
    }
    SideEffect {
        wasOnArticle = isOnArticle
    }

    var scrollToTopTrigger by remember { mutableIntStateOf(0) }
    var isBottomBarVisible by remember { mutableStateOf(true) }
    LaunchedEffect(currentEntry.id) { isBottomBarVisible = true }
    val bottomBarScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                when {
                    available.y < -3f -> isBottomBarVisible = false
                    available.y > 3f -> isBottomBarVisible = true
                }
                return Offset.Zero
            }
        }
    }

    val allBottomBarItems = listOf(
        Triple(Home, "主页", Icons.Filled.Home),
        Triple(Follow, "关注", Icons.Filled.Group),
        Triple(HotList, "热榜", Icons.Filled.Whatshot),
        Triple(Daily, "日报", Icons.Filled.Newspaper),
        Triple(OnlineHistory, "历史", Icons.Filled.History),
        Triple(MyCollections, "收藏夹", Icons.Filled.Bookmarks),
        Triple(Account, "账号", Icons.Filled.ManageAccounts),
    )
    val bottomBarItems = selectedBottomBarItemKeys.mapNotNull { key ->
        allBottomBarItems.firstOrNull { it.first.name == key }
    }

    val mainTabPages = remember(bottomBarItems) {
        bottomBarItems.flatMap { item ->
            when (item.first) {
                Home -> listOf(MainTabPage.HomePage)
                Follow -> listOf(MainTabPage.FollowPage)
                HotList -> listOf(MainTabPage.HotListPage)
                Daily -> listOf(MainTabPage.DailyPage)
                OnlineHistory -> listOf(MainTabPage.OnlineHistoryPage)
                MyCollections -> listOf(MainTabPage.MyCollectionsPage)
                Account -> listOf(MainTabPage.AccountPage)
                else -> emptyList()
            }
        }
    }

    fun pageIndexForDestination(destination: TopLevelDestination): Int = mainTabPages
        .indexOfFirst {
            it.bottomDestination::class == destination::class
        }.takeIf { it >= 0 } ?: mainTabPages
        .indexOfFirst {
            it.bottomDestination::class == startDestination::class
        }.takeIf { it >= 0 } ?: 0

    val mainPagerState = rememberPagerState(
        initialPage = pageIndexForDestination(startDestination),
        pageCount = { mainTabPages.size },
    )
    val coroutineScope = rememberCoroutineScope()

    var currentMainTabDestination by remember { mutableStateOf(startDestination) }

    fun navigateTopLevel(destination: TopLevelDestination) {
        if (destination == Account) {
            navController.popSecondaryAboveMainTabs { it.isDetailPaneDestination() }
        } else {
            navController.popSecondaryAboveMainTabs { it.isAccountDetailDestination() }
        }
        val targetPage = pageIndexForDestination(destination)
        coroutineScope.launch {
            mainPagerState.animateScrollToPage(targetPage)
        }
    }

    LaunchedEffect(navController) {
        loginNavigationRequestFlow.collect {
            navController.navigate(Login, launchSingleTop = true)
        }
    }

    LaunchedEffect(mainPagerState.currentPage, mainTabPages) {
        mainTabPages.getOrNull(mainPagerState.currentPage)?.bottomDestination?.let { destination ->
            currentMainTabDestination = destination
            navController.currentMainTabOpenFrom = destination.openFrom
            currentOnMainTabDestinationChange(destination)
        }
    }

    LaunchedEffect(currentMainTabDestination) {
        if (currentMainTabDestination == Account) {
            // 阅读详情归属于打开它的信息流，切到账号页时不保留到设置分栏中。
            navController.popSecondaryAboveMainTabs { it.isDetailPaneDestination() }
        } else {
            navController.popSecondaryAboveMainTabs { it.isAccountDetailDestination() }
        }
    }

    val startPageIndex = pageIndexForDestination(startDestination)
    PlatformBackHandler(
        enabled = isOnlyOnMainTabs && mainPagerState.currentPage != startPageIndex,
    ) {
        coroutineScope.launch {
            mainPagerState.animateScrollToPage(startPageIndex)
        }
    }

    val pendingMainTabTarget = navController.pendingMainTabTarget
    LaunchedEffect(pendingMainTabTarget, mainTabPages) {
        pendingMainTabTarget?.let { destination ->
            mainPagerState.scrollToPage(pageIndexForDestination(destination))
            navController.consumePendingMainTabTarget(destination)
        }
    }

    LaunchedEffect(mainTabPages) {
        if (mainTabPages.isNotEmpty()) {
            val currentDestinationStillVisible = mainTabPages.any {
                it.bottomDestination::class == currentMainTabDestination::class
            }
            val targetDestination = if (currentDestinationStillVisible) {
                currentMainTabDestination
            } else {
                startDestination
            }
            val targetPage = pageIndexForDestination(targetDestination)
            if (mainPagerState.currentPage != targetPage || mainPagerState.currentPage !in mainTabPages.indices) {
                mainPagerState.scrollToPage(targetPage)
            }
        }
    }

    var listPaneRatio by remember {
        mutableFloatStateOf(
            settings.getFloat(LANDSCAPE_LIST_PANE_RATIO_KEY, DEFAULT_LIST_PANE_RATIO),
        )
    }
    val listPaneWidth = if (projected is ProjectedPanes.DualPane) {
        normalizedListPaneWidth(containerWidth, listPaneRatio)
    } else {
        containerWidth
    }

    val overlayUiStyle = LocalUiStyle.current
    val overlayBackdrop = rememberUiBackdrop(
        style = overlayUiStyle,
        enabled = overlayUiStyle == UiStyle.LiquidGlass && isReadingPlayerExpanded,
    )

    Box(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(overlayBackdrop.source),
        ) {
            CompositionLocalProvider(
                LocalUiBackdrop provides NoOpUiBackdrop,
                LocalSelectedContentDestination provides selectedContentDestination,
                LocalReadingPlayerOverlayPadding provides readingPlayerOverlayPadding,
                LocalReadingPlayerOverlayOffsetState provides readingPlayerOverlayOffsetState,
                LocalReadingAutoFollowBlocker provides readingAutoFollowBlocker,
            ) {
                ZhihuNavHost(
                    navController = navController,
                    isLargeLandscape = isLargeLandscape,
                    listPaneWidth = listPaneWidth,
                    isAccountMainTab = currentMainTabDestination == Account,
                    onDragDivider = { deltaPx ->
                        val usableWidthPx = with(density) {
                            (containerWidth - LIST_DETAIL_DIVIDER_WIDTH).toPx()
                        }
                        if (usableWidthPx > 0f) {
                            listPaneRatio = (listPaneRatio + deltaPx / usableWidthPx).coerceIn(0f, 1f)
                        }
                    },
                    onAdjustDividerBy = { ratioDelta ->
                        listPaneRatio = (listPaneRatio + ratioDelta).coerceIn(0f, 1f)
                    },
                    onDragDividerStopped = {
                        val normalizedWidth = normalizedListPaneWidth(containerWidth, listPaneRatio)
                        listPaneRatio = normalizedWidth.value /
                            (containerWidth - LIST_DETAIL_DIVIDER_WIDTH).value
                        settings.putFloat(LANDSCAPE_LIST_PANE_RATIO_KEY, listPaneRatio)
                    },
                    onNavigateTopLevel = ::navigateTopLevel,
                    modifier = Modifier.pointerInput(Unit) {
                        while (true) {
                            awaitPointerEventScope {
                                awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                while (
                                    awaitPointerEvent(PointerEventPass.Final)
                                        .changes
                                        .any { it.pressed }
                                ) {
                                    // 等手势完成后再重组，避免取消同一次背景点击或滚动。
                                }
                            }
                            if (shouldCompactPlayerOnBackgroundInteraction) {
                                delay(100)
                                isReadingPlayerExpandedByUser = false
                            }
                        }
                    },
                ) { entry ->
                    when (val destination = entry.destination) {
                        MainTabs -> {
                            AppScaffold(
                                modifier = Modifier.nestedScroll(bottomBarScrollConnection),
                                bottomBar = {
                                    if (showMainNavigationBar) {
                                        val currentBottomDestination = mainTabPages
                                            .getOrNull(mainPagerState.targetPage)
                                            ?.bottomDestination
                                        AnimatedVisibility(
                                            visible = !autoHideBottomBar || isBottomBarVisible,
                                            enter = slideInVertically(tween(200)) { it },
                                            exit = slideOutVertically(tween(200)) { it },
                                        ) {
                                            AppMainNavigationBar(
                                                items = bottomBarItems.map { (tabDestination, label, icon) ->
                                                    val selected = currentBottomDestination?.let {
                                                        it::class == tabDestination::class
                                                    } == true
                                                    val unselectedIcon = when (tabDestination) {
                                                        Home -> Icons.Outlined.Home
                                                        Follow -> Icons.Outlined.Group
                                                        HotList -> Icons.Outlined.Whatshot
                                                        Daily -> Icons.Outlined.Newspaper
                                                        OnlineHistory -> Icons.Outlined.History
                                                        MyCollections -> Icons.Outlined.Bookmarks
                                                        Account -> Icons.Outlined.ManageAccounts
                                                        else -> icon
                                                    }
                                                    AppNavigationItem(
                                                        label = label,
                                                        icon = icon,
                                                        unselectedIcon = unselectedIcon,
                                                        selected = selected,
                                                        tag = "nav_tab_${tabDestination.name.lowercase()}",
                                                        onClick = {
                                                            isReadingPlayerExpandedByUser = false
                                                            if (!selected) {
                                                                navigateTopLevel(tabDestination)
                                                            } else if (tapToScrollToTopEnabled) {
                                                                scrollToTopTrigger++
                                                            }
                                                        },
                                                    )
                                                },
                                                bottomPadding = bottomPadding,
                                                isDarkTheme = isDarkTheme,
                                            )
                                        }
                                    }
                                },
                            ) { scaffoldPadding ->
                                val layoutDirection = LocalLayoutDirection.current
                                val isLiquidGlass = overlayUiStyle == UiStyle.LiquidGlass
                                val innerPadding = if (isLiquidGlass) {
                                    scaffoldPadding
                                } else {
                                    PaddingValues(
                                        start = scaffoldPadding.calculateStartPadding(layoutDirection),
                                        top = scaffoldPadding.calculateTopPadding(),
                                        end = scaffoldPadding.calculateEndPadding(layoutDirection),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (isLiquidGlass) {
                                                Modifier
                                            } else {
                                                Modifier.padding(bottom = scaffoldPadding.calculateBottomPadding())
                                            },
                                        ),
                                ) {
                                    MainTabsPager(
                                        pagerState = mainPagerState,
                                        pages = mainTabPages,
                                        scrollToTopTrigger = scrollToTopTrigger,
                                        innerPadding = innerPadding,
                                        collectionDirectBrowseEnabled = collectionDirectBrowseEnabled,
                                        showHomeTopActions = showHomeTopActions,
                                    )
                                }
                            }
                        }
                        Login -> LoginScreen(
                            onLoginComplete = { navController.popBackStack() },
                            onOpenTelemetrySettings = {
                                navController.navigate(
                                    Account.SystemAndUpdateSettings("allowTelemetry"),
                                    source = Login,
                                )
                            },
                        )
                        is Question -> QuestionScreen(destination)
                        is Topic -> TopicScreen(destination)
                        is WriteAnswer -> WriteAnswerScreen(destination)
                        is WritePin -> WritePinScreen(destination)
                        is Article -> articleContent(destination, entry)
                        History -> AppScaffold { padding -> LegacyLocalHistoryScreen(padding) }
                        is Search -> SearchScreen(destination)
                        is Collections -> CollectionScreen(urlToken = destination.userToken)
                        is CollectionContent -> CollectionContentScreen(destination.collectionId)
                        is Person -> PeopleScreen(destination)
                        is Pin -> PinScreen(destination)
                        Account.RecommendSettings.Blocklist -> BlocklistSettingsScreen(blocklistSettingsNlpContent)
                        Account.RecommendSettings.BlockedFeedHistory -> BlockedFeedHistoryScreen()
                        is Account.AppearanceSettings -> AppearanceSettingsScreen(
                            setting = destination.setting,
                            onExit = reloadBottomBarPreferences,
                        )
                        is Account.RecommendSettings -> ContentFilterSettingsScreen(destination.setting)
                        Account.IdentityManagement -> IdentityManagementScreen()
                        is Account.SystemAndUpdateSettings -> SystemAndUpdateSettingsScreen(setting = destination.setting)
                        Account.ReadingSettings -> ReadingSettingsScreen()
                        Account.SettingsSearch -> SettingsSearchScreen()
                        Account.OpenSourceLicenses -> OpenSourceLicensesScreen()
                        Account.DeveloperSettings -> DeveloperSettingsScreen()
                        Account.DeveloperSettings.ColorScheme -> ColorSchemeScreen()
                        Notification -> NotificationScreen()
                        is Notification.Entry -> NotificationTimelineScreen(destination.entryName, destination.title)
                        Notification.Invitations -> NotificationTimelineScreen("invite", "邀请回答")
                        is Notification.Message -> PrivateMessageScreen(destination)
                        is Notification.NotificationSettings -> NotificationSettingsScreen(setting = destination.setting)
                        SentenceSimilarityTest -> sentenceSimilarityContent()
                        is CommentHolder, is SegmentCommentHolder, is Video -> Unit
                    }
                }
            }
        }

        AnimatedVisibility(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = if (projected is ProjectedPanes.DualPane && projected.right != null) {
                        listPaneWidth + LIST_DETAIL_DIVIDER_WIDTH
                    } else {
                        0.dp
                    },
                    bottom = bottomPadding + 16.dp + if (
                        isOnlyOnMainTabs && showMainNavigationBar && (!autoHideBottomBar || isBottomBarVisible)
                    ) {
                        64.dp
                    } else {
                        0.dp
                    },
                ).fillMaxWidth(),
            visible = isReadingPlayerExpanded,
            enter = fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.92f),
            exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.92f),
        ) {
            CompositionLocalProvider(LocalUiBackdrop provides overlayBackdrop) {
                ReadingPlayerBar(
                    state = readingPlayerState,
                    onPrevious = readingPlayer::playPrevious,
                    onTogglePlayPause = readingPlayer::togglePlayPause,
                    onNext = readingPlayer::playNext,
                    onStop = readingPlayer::stop,
                    onOpenQueue = { showReadingQueue = true },
                    onPlaybackSpeedChange = { speed ->
                        saveReadingPlaybackSpeed(settings, speed)
                        readingPlayer.setPlaybackSpeed(speed)
                    },
                    onBackgroundInteraction = {
                        if (!isViewingCurrentReadingItem) isReadingPlayerExpandedByUser = false
                    },
                    isViewingCurrentItem = isViewingCurrentReadingItem,
                    onOpenCurrentItem = {
                        readingPlayerState.currentItem?.let { item ->
                            isReadingPlayerExpandedByUser = false
                            navController.openReadingDestination(
                                destination = item.toDestination(readingPlayerState.sourceId),
                                isLargeLandscape = latestIsLargeLandscape,
                                previousPlayingItem = previousReadingItem,
                                autoFollowOnly = false,
                            )
                        }
                    },
                    modifier = Modifier
                        .onSizeChanged { readingPlayerHeightPx = it.height }
                        .graphicsLayer {
                            translationY = readingPlayerOverlayOffsetState.verticalOffsetPx
                        },
                )
            }
        }

        AnimatedVisibility(
            visible = readingPlayerState.hasSession && !isReadingPlayerExpanded,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(160)),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                CompactReadingPlayerButton(
                    state = readingPlayerState,
                    onExpand = { isReadingPlayerExpandedByUser = true },
                )
            }
        }
    }

    if (showReadingQueue && readingPlayerState.hasSession) {
        ReadingQueueSheet(
            state = readingPlayerState,
            onDismissRequest = {
                showReadingQueue = false
                if (!isViewingCurrentReadingItem) isReadingPlayerExpandedByUser = false
            },
            onItemClick = { index, item ->
                val prevItem = previousReadingItem
                previousReadingItem = item
                if (index != readingPlayerState.currentIndex) {
                    readingPlayer.playAt(index)
                }
                showReadingQueue = false
                isReadingPlayerExpandedByUser = false
                navController.openReadingDestination(
                    destination = item.toDestination(readingPlayerState.sourceId),
                    isLargeLandscape = latestIsLargeLandscape,
                    previousPlayingItem = prevItem,
                    autoFollowOnly = false,
                )
            },
            onOpenSettings = {
                showReadingQueue = false
                isReadingPlayerExpandedByUser = false
                if (navController.currentDestination != Account.ReadingSettings) {
                    navController.navigate(Account.ReadingSettings)
                }
            },
        )
    }
}

/**
 * 渲染可配置底部导航主壳内的页面。
 *
 * 每个页面都接收主壳给出的 [innerPadding]，保证系统栏、底部栏和子页面之间的留白一致。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MainTabsPager(
    pagerState: PagerState,
    pages: List<MainTabPage>,
    scrollToTopTrigger: Int,
    innerPadding: PaddingValues,
    collectionDirectBrowseEnabled: Boolean,
    showHomeTopActions: Boolean,
) {
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        pageNestedScrollConnection = NoOpPagerNestedScrollConnection,
    ) { pageIndex ->
        val page = pages.getOrNull(pageIndex) ?: return@HorizontalPager
        when (page) {
            MainTabPage.HomePage -> HomeScreen(
                scrollToTopTrigger = scrollToTopTrigger,
                innerPadding = innerPadding,
                showTopActions = showHomeTopActions,
                isActive = pagerState.currentPage == pageIndex,
            )
            MainTabPage.FollowPage -> FollowScreen(
                scrollToTopTrigger = scrollToTopTrigger,
                innerPadding = innerPadding,
                parentPagerState = pagerState,
                isActive = pagerState.currentPage == pageIndex,
            )
            MainTabPage.HotListPage -> HotListScreen(
                innerPadding = innerPadding,
                scrollToTopTrigger = scrollToTopTrigger,
                isActive = pagerState.currentPage == pageIndex,
            )
            MainTabPage.DailyPage -> DailyScreen(
                scrollToTopTrigger = scrollToTopTrigger,
                isActive = pagerState.currentPage == pageIndex,
                navigationPadding = innerPadding,
            )
            MainTabPage.OnlineHistoryPage -> OnlineHistoryScreen(
                scrollToTopTrigger = scrollToTopTrigger,
                isActive = pagerState.currentPage == pageIndex,
                navigationPadding = innerPadding,
            )
            MainTabPage.MyCollectionsPage -> MyCollectionsTopLevelPage(
                scrollToTopTrigger = scrollToTopTrigger,
                innerPadding = innerPadding,
                collectionDirectBrowseEnabled = collectionDirectBrowseEnabled,
                isActive = pagerState.currentPage == pageIndex,
            )
            MainTabPage.AccountPage -> AccountSettingScreen(
                innerPadding = innerPadding,
                isActive = pagerState.currentPage == pageIndex,
            )
        }
    }
}

@Composable
private fun MyCollectionsTopLevelPage(
    scrollToTopTrigger: Int,
    innerPadding: PaddingValues,
    collectionDirectBrowseEnabled: Boolean,
    isActive: Boolean,
) {
    val account = rememberAccountSettingsAccountState().value
    if (collectionDirectBrowseEnabled) {
        CollectionBrowseScreen(
            urlToken = account.urlToken,
            contentPadding = innerPadding,
            showBackButton = false,
            scrollToTopTrigger = scrollToTopTrigger,
            isActive = isActive,
        )
    } else {
        CollectionScreen(
            urlToken = account.urlToken,
            contentPadding = innerPadding,
            showBackButton = false,
            isActive = isActive,
        )
    }
}

private val TopLevelDestination.openFrom: String?
    get() = when (this) {
        Home -> ContentOpenFrom.HOME_FEED
        OnlineHistory -> ContentOpenFrom.HISTORY
        else -> null
    }
