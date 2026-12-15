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

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import com.github.zly2006.zhihu.comments.commentPanelContent
import com.github.zly2006.zhihu.i18n.AppStrings
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.EmptyDetail
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Login
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.navigation.isListPaneDestination
import com.github.zly2006.zhihu.navigation.isSystemContactUri
import com.github.zly2006.zhihu.navigation.resolveNavigationUrl
import com.github.zly2006.zhihu.reading.ReadingPlayerState
import com.github.zly2006.zhihu.reading.rememberReadingPlayerController
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.runtime.storage.filter.getContentFilterDatabase
import com.github.zly2006.zhihu.ui.comments.LocalCommentPanel
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppOverlayBlurController
import com.github.zly2006.zhihu.ui.components.AppOverlayHost
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.BindRefreshShortcutPanes
import com.github.zly2006.zhihu.ui.components.DEFAULT_PAGE_TRANSITION_PRESET
import com.github.zly2006.zhihu.ui.components.LocalAppGlassEnabled
import com.github.zly2006.zhihu.ui.components.LocalAppOverlayBlurController
import com.github.zly2006.zhihu.ui.components.LocalNavHostLifecycleOwner
import com.github.zly2006.zhihu.ui.components.appNavSwipeDismiss
import com.github.zly2006.zhihu.ui.components.appNavTransition
import com.github.zly2006.zhihu.ui.components.resolvePageTransitionPreset
import com.github.zly2006.zhihu.ui.navigation.AppNavDisplay
import com.github.zly2006.zhihu.ui.navigation.AppNavHost
import com.github.zly2006.zhihu.ui.navigation.LocalAppNavEntry
import com.github.zly2006.zhihu.ui.navigation.LocalNavEntryOverlayStack
import com.github.zly2006.zhihu.ui.navigation.NavEntryOverlayStack
import com.github.zly2006.zhihu.ui.navigation.rememberAppNavHost
import com.github.zly2006.zhihu.ui.state.AccountViewModelStoreProvider
import com.github.zly2006.zhihu.ui.subscreens.APP_BLUR_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.subscreens.FLOATING_BOTTOM_BAR_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.subscreens.PAGE_TRANSITION_PREFERENCE_KEY
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.viewmodel.filter.ContentFilterManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection

/** 主栈与详情栏按访问 ID 持有状态；换肤和偏好重读不重建返回栈。 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ZhihuMain(
    modifier: Modifier = Modifier,
    navHost: AppNavHost,
    tabsState: ZhihuMainTabsState,
    navigationCoordinator: ZhihuMainNavigationCoordinator,
    openWebPage: ((String) -> Unit)? = null,
    enableLandscapeListDetail: Boolean = false,
    isListDetailCapable: Boolean = true,
    showMainNavigationBar: Boolean = true,
    showHomeTopActions: Boolean = true,
    blocklistSettingsNlpContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { PlatformNlpSettingsContent() },
    accountSheetVisible: Boolean = false,
    onDismissAccountSheet: () -> Unit = {},
) = BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val containerWidth = maxWidth
    val layoutDirection = LocalLayoutDirection.current
    val bottomPadding = ScaffoldDefaults.contentWindowInsets.asPaddingValues().calculateBottomPadding()
    val preferenceState = tabsState.preferences
    val autoHideBottomBar = preferenceState.autoHideBottomBar
    val reloadBottomBarPreferences = preferenceState::reload
    val readingPlayer = rememberReadingPlayerController()
    val readingPlayerState = readingPlayer?.state?.value ?: remember { ReadingPlayerState() }
    val settings = rememberSettingsStore()
    LaunchedEffect(Unit) {
        try {
            ContentFilterManager(getContentFilterDatabase().contentFilterDao()).clearExpiredViews()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("ZhihuMain", "Failed to expire feed exposures", e)
        }
    }
    val floatingBottomBar by rememberObservedSetting(settings, FLOATING_BOTTOM_BAR_PREFERENCE_KEY) {
        getBoolean(FLOATING_BOTTOM_BAR_PREFERENCE_KEY, false)
    }
    val appBlurEnabled by rememberObservedSetting(settings, APP_BLUR_PREFERENCE_KEY) {
        getBoolean(APP_BLUR_PREFERENCE_KEY, false)
    }
    val predictiveBackEnabled by rememberObservedSetting(settings, "enable_predictive_back") {
        getBoolean("enable_predictive_back", true)
    }
    val pageTransition by rememberObservedSetting(settings, PAGE_TRANSITION_PREFERENCE_KEY) {
        resolvePageTransitionPreset(getString(PAGE_TRANSITION_PREFERENCE_KEY, DEFAULT_PAGE_TRANSITION_PRESET))
    }
    val navTransition = appNavTransition(pageTransition, enabled = predictiveBackEnabled)
    val navEffects = navDisplayEffects(pageTransition == "aosp" && predictiveBackEnabled).let { effects ->
        if (predictiveBackEnabled) effects else effects.copy(enableCornerClip = false, dimAmount = 0f)
    }
    val overlayBlurController = remember { AppOverlayBlurController() }
    val overlayBlurRadius by animateDpAsState(
        targetValue = if (appBlurEnabled && overlayBlurController.openedOverlayCount > 0) AppDimens.OverlayBlurRadius else 0.dp,
        animationSpec = tween(180),
        label = "overlayBlurRadius",
    )

    val paneStateHolder = rememberSaveableStateHolder()
    val detailHost = rememberAppNavHost(EmptyDetail)
    val paneState = rememberZhihuMainPaneState(settings, detailHost)
    val readingUi = rememberZhihuMainReadingPlayerUiState(readingPlayerState)
    val density = LocalDensity.current

    val panes = zhihuMainPaneLayout(
        navHost = navHost,
        detailHost = detailHost,
        paneState = paneState,
        containerWidth = containerWidth,
        containerHeight = maxHeight,
        showMainNavigationBar = showMainNavigationBar,
        floatingBottomBar = floatingBottomBar,
        enableLandscapeListDetail = enableLandscapeListDetail,
        isListDetailCapable = isListDetailCapable,
        landscapeListDetailEnabled = preferenceState.landscapeListDetailEnabled,
    )
    val stacks = panes.stacks
    val currentDestination = stacks.currentDestination
    val detailEntryId = detailHost.topEntryId
    val refreshPrimaryEntry = if (panes.showDetailPane || panes.hasMainReadingListContext) detailEntryId else stacks.currentEntryId
    val refreshSecondaryEntry = when {
        (panes.showListDetail && panes.showDetailPane) || panes.showMainReadingListContext -> stacks.currentEntryId
        panes.showMainStackListDetail && currentDestination != Login -> stacks.mainListEntry?.id
        panes.showDetailStackListDetail -> stacks.detailListEntry?.id
        else -> null
    }
    val overlayStack = remember { NavEntryOverlayStack() }
    val overlayEntry = overlayStack.topEntryId(refreshPrimaryEntry, refreshSecondaryEntry)
    val swipeBack = if (predictiveBackEnabled && overlayEntry == null) {
        appNavSwipeDismiss(layoutDirection == LayoutDirection.Rtl)
    } else {
        NavSwipeDirection.None
    }
    BindRefreshShortcutPanes(refreshPrimaryEntry, refreshSecondaryEntry) {
        overlayEntry == null &&
            navHost.topEntryId == stacks.currentEntryId &&
            detailHost.topEntryId == detailEntryId &&
            paneState.detailOwnerEntryId == stacks.detailOwnerEntryId &&
            overlayBlurController.openedOverlayCount == 0 &&
            (refreshSecondaryEntry == null || navHost.containsEntry(refreshSecondaryEntry) || detailHost.containsEntry(refreshSecondaryEntry))
    }
    val mainPaneLifecycleOwner = rememberLifecycleOwner(
        maxLifecycle = if (panes.mainPaneVisible) Lifecycle.State.RESUMED else Lifecycle.State.CREATED,
    )

    /** 先处理可见的最上层面板，再按两栏页面的打开顺序返回。 */
    val detailPaneTakesBack = panes.detailPaneVisible &&
        panes.hasOpenSecondaryDetail &&
        (overlayEntry?.let(detailHost::containsEntry) ?: panes.detailPaneHandlesBack)
    val mainPaneDispatcherOwner = rememberNavigationEventDispatcherOwner(
        enabled = panes.mainPaneVisible && !detailPaneTakesBack,
        parent = LocalNavigationEventDispatcherOwner.current,
    )
    LaunchedEffect(stacks.currentEntryId, stacks.detailOwnerEntryId, detailEntryId) {
        // 主栈退掉打开详情的页面后，详情栈只退到仍有来源的那一层。
        while (paneState.detailOwnerEntryId?.let(navHost::containsEntry) == false && detailHost.back()) { }
        paneState.pruneDetailOwners()
    }
    val router = remember(navHost, detailHost, paneState, panes, navigationCoordinator) {
        ZhihuMainRouter(navHost, detailHost, paneState, panes, navigationCoordinator)
    }

    val isReadingPlayerExpanded = readingPlayerState.hasSession &&
        (panes.isOnReadingDetail || readingUi.isExpandedByUser)
    val shouldCompactPlayerOnBackgroundInteraction by rememberUpdatedState(
        readingUi.isExpandedByUser && !panes.isOnReadingDetail,
    )
    val readingPlayerOverlayPadding = if (isReadingPlayerExpanded) with(density) { readingUi.heightPx.toDp() } else 0.dp
    ZhihuMainReadingPlayerEffects(
        ui = readingUi,
        readingPlayerState = readingPlayerState,
        currentDestination = currentDestination,
        isOnArticle = panes.isOnArticle,
        onOpenReadingDestination = { router.openReadingDestination(it, onlyIfReading = true) },
    )

    val tabs = rememberZhihuMainTabs(
        state = tabsState,
        navHost = navHost,
        layout = panes,
        animatePageScroll = predictiveBackEnabled,
        onTabClicked = { readingUi.isExpandedByUser = false },
    )
    val playerEntryId = if (panes.showDetailPane || (panes.hasMainReadingListContext && !panes.isLargeLandscape)) {
        detailHost.topEntryId
    } else {
        stacks.currentEntryId
    }
    val compactBottomBarHeight = if (readingPlayerState.hasSession && !isReadingPlayerExpanded) {
        maxOf(
            playerEntryId?.let { readingUi.bottomBarHeightReaders[it]?.invoke() } ?: 0.dp,
            if (playerEntryId == stacks.currentEntryId && panes.showMainNavigation && showMainNavigationBar && !panes.sideRailEligible && (!autoHideBottomBar || tabs.state.isBottomBarVisible)) {
                with(density) { tabs.state.navigationBarHeightPx.toDp() }
            } else {
                0.dp
            },
        )
    } else {
        0.dp
    }
    LocalMainNavigationBinding.current?.let { bind ->
        if (tabsState.startupHandled) SideEffect { bind(detailHost, paneState) }
    }

    val mainPaneNavigator = Navigator(
        onNavigate = navigateWithWebPageOpener(openWebPage, router::navigateFromMainPane),
        onNavigateBack = navHost::back,
        onReplace = router::replaceFromMainPane,
    )

    val platformUriHandler = LocalUriHandler.current
    val messages = rememberUserMessageSink()
    CompositionLocalProvider(
        LocalNavigator provides mainPaneNavigator,
        LocalCommentPanel provides commentPanelContent,
        // 由读取链接的页面决定导航栏位，包括组件库自动处理的 URL 注解。
        LocalUriHandler providesComputed {
            val onNavigate = LocalNavigator.currentValue.onNavigate
            object : UriHandler {
                override fun openUri(uri: String) {
                    val destination = resolveNavigationUrl(uri)
                    when {
                        destination != null -> {
                            onNavigate(destination)
                        }

                        isSystemContactUri(uri) -> {
                            runCatching { platformUriHandler.openUri(uri) }
                                .onFailure { messages.showShortMessage(AppStrings.linkNoApp) }
                        }

                        else -> {
                            messages.showShortMessage(AppStrings.unsupportedLink)
                        }
                    }
                }
            }
        },
        LocalAppOverlayBlurController provides overlayBlurController,
        LocalNavEntryOverlayStack provides overlayStack,
        LocalAppGlassEnabled provides appBlurEnabled,
        LocalReadingPlayerBottomBarHeightReaders provides readingUi.bottomBarHeightReaders,
        LocalReadingPlayerOverlayPadding providesComputed {
            if (playerEntryId != null && LocalAppNavEntry.currentValue?.id == playerEntryId) readingPlayerOverlayPadding else 0.dp
        },
        LocalReadingPlayerOverlayOffsetState providesComputed {
            if (playerEntryId != null && LocalAppNavEntry.currentValue?.id == playerEntryId) readingUi.overlayOffsetState else null
        },
        LocalNavHostLifecycleOwner provides LocalLifecycleOwner.current,
    ) {
        AppOverlayHost {
            Box(Modifier.fillMaxSize().blur(overlayBlurRadius)) {
                val listPaneWidth = if (panes.isLargeLandscape) {
                    normalizedListPaneWidth(containerWidth, paneState.listPaneRatio, panes.minimumListWidth, panes.minimumDetailWidth)
                } else {
                    containerWidth
                }

                /** 两栏共用取整后的像素预算，避免独立舍入在细线旁留下缝隙。 */
                val detailPaneWidth = with(density) {
                    (containerWidth.roundToPx() - listPaneWidth.roundToPx() - LIST_DETAIL_DIVIDER_WIDTH.roundToPx())
                        .coerceAtLeast(0)
                        .toDp()
                }
                val detailPaneStart = containerWidth - detailPaneWidth
                Box(Modifier.retainVisibleConstraints(panes.mainPaneVisible)) {
                    paneStateHolder.SaveableStateProvider("list") {
                        AppScaffold(
                            modifier = Modifier.fillMaxSize(),
                        ) { innerPadding ->
                            CompositionLocalProvider(
                                LocalArticleNavHost provides navHost,
                                LocalLifecycleOwner provides mainPaneLifecycleOwner,
                                LocalNavigationEventDispatcherOwner provides mainPaneDispatcherOwner,
                                LocalNavigator provides mainPaneNavigator,
                                LocalSelectedContentDestination provides panes.selectedContentDestination,
                            ) {
                                AppNavDisplay(
                                    navHost = navHost,
                                    modifier = (if (panes.showListDetail) Modifier.width(listPaneWidth).fillMaxHeight() else Modifier.fillMaxSize()).afterEachGesture {
                                        if (shouldCompactPlayerOnBackgroundInteraction) {
                                            delay(100)
                                            readingUi.isExpandedByUser = false
                                        }
                                    },
                                    onBack = navHost::onBack,
                                    transition = navTransition,
                                    effects = if (panes.isLargeLandscape) navEffects.copy(enableCornerClip = false, dimAmount = 0f) else navEffects,
                                    interactiveEntryId = if (panes.showMainStackListDetail && currentDestination != Login) stacks.mainListEntry?.id else null,
                                    entryTransition = if (panes.isLargeLandscape) {
                                        { entry, base ->
                                            val entryIndex = navHost.pageEntries.indexOfFirst { it.id == entry.id }
                                            val isRight = entry.destination != Login &&
                                                (panes.showMainStackListDetail || panes.showMainReadingListContext) &&
                                                (entryIndex < 0 || entryIndex >= stacks.mainDetailStartIndex)
                                            listDetailEntryTransition(
                                                base = base,
                                                isLeft = panes.showMainStackListDetail && entry.id == stacks.mainListEntry?.id,
                                                isRight = isRight,
                                                paneWidth = when {
                                                    isRight -> detailPaneWidth
                                                    entry.destination.isListPaneDestination() -> listPaneWidth
                                                    else -> containerWidth
                                                },
                                                detailPaneStart = detailPaneStart,
                                                effects = navEffects,
                                                layoutDirection = layoutDirection,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    entryWrapper = { entry, content ->
                                        AccountViewModelStoreProvider {
                                            ZhihuMainListEntryFrame(
                                                entry = entry,
                                                navHost = navHost,
                                                paneState = paneState,
                                                layout = panes,
                                                tabs = tabs,
                                                listPaneWidth = listPaneWidth,
                                                navigate = navigateWithWebPageOpener(openWebPage) { destination ->
                                                    navigationCoordinator.navigate(destination, targetHost = navHost)
                                                },
                                                content = content,
                                            )
                                        }
                                    },
                                ) {
                                    entry<MainTabs>(swipeDismiss = NavSwipeDirection.None) {
                                        ZhihuMainTabsSurface(
                                            tabs = tabs,
                                            isActive = panes.isMainTabsPaneVisible,
                                            showBottomBar = showMainNavigationBar && !panes.sideRailEligible,
                                            autoHideBottomBar = autoHideBottomBar,
                                            floatingBottomBar = floatingBottomBar,
                                            bottomPadding = bottomPadding,
                                            showHomeTopActions = showHomeTopActions,
                                        )
                                    }
                                    mainStackPages(
                                        navHost = navHost,
                                        currentDestination = currentDestination,
                                        innerPadding = innerPadding,
                                        swipeBack = swipeBack,
                                        reloadBottomBarPreferences = reloadBottomBarPreferences,
                                        blocklistSettingsNlpContent = blocklistSettingsNlpContent,
                                    )
                                }
                            }
                        }
                    }
                }

                if (panes.showListDetail || panes.showDetailPane || panes.showMainStackListDetail || panes.hasMainReadingListContext || panes.hasOpenSecondaryDetail || stacks.detailTop == null) {
                    paneStateHolder.SaveableStateProvider("detail") {
                        // 隐藏时保存导航子树，独立窗口随所属页面暂停；改宽只调整原宿主布局。
                        Box(if (panes.showListDetail || panes.showDetailPane || panes.showMainStackListDetail || panes.hasMainReadingListContext) Modifier.fillMaxSize() else Modifier.size(0.dp)) {
                            if (!panes.showMainStackListDetail || panes.hasOpenSecondaryDetail) {
                                ZhihuMainDetailPane(
                                    visible = panes.detailPaneVisible,
                                    handlesBack = detailPaneTakesBack,
                                    paneState = paneState,
                                    layout = panes,
                                    tabs = tabs,
                                    listPaneWidth = listPaneWidth,
                                    detailPaneWidth = detailPaneWidth,
                                    detailPaneStart = detailPaneStart,
                                    modifier = when {
                                        panes.showDetailStackListDetail -> {
                                            Modifier.fillMaxSize()
                                        }

                                        panes.showMainReadingListContext -> {
                                            Modifier
                                                .align(Alignment.CenterStart)
                                                .width(listPaneWidth)
                                                .fillMaxHeight()
                                                .testTag("list_pane")
                                        }

                                        panes.hasMainReadingListContext -> {
                                            Modifier.fillMaxSize().testTag("list_pane")
                                        }

                                        panes.showListDetail -> {
                                            Modifier
                                                .align(Alignment.CenterEnd)
                                                .width(detailPaneWidth)
                                                .fillMaxHeight()
                                        }

                                        else -> {
                                            Modifier.fillMaxSize()
                                        }
                                    },
                                    detailHost = detailHost,
                                    navigator = Navigator(
                                        onNavigate = navigateWithWebPageOpener(openWebPage, router::navigateFromDetailPane),
                                        onNavigateBack = detailHost::back,
                                        onReplace = router::replaceFromDetailPane,
                                    ),
                                    selectedContentDestination = panes.selectedContentDestination,
                                    navTransition = navTransition,
                                    navEffects = navEffects,
                                    swipeBack = swipeBack,
                                    reloadBottomBarPreferences = reloadBottomBarPreferences,
                                    blocklistSettingsNlpContent = blocklistSettingsNlpContent,
                                )
                            }
                        }
                    }
                }

                // 与两栏同级且后绘制，使拖拽层先命中并向下共享输入；浮动栏仍在它之上。
                if (currentDestination != Login && panes.hasSplitPanes) {
                    ZhihuMainPaneDivider(
                        modifier = Modifier.align(Alignment.CenterStart).offset(x = listPaneWidth),
                        paneState = paneState,
                        settings = settings,
                        containerWidth = containerWidth,
                        minimumListWidth = panes.minimumListWidth,
                        minimumDetailWidth = panes.minimumDetailWidth,
                    )
                }

                if (readingPlayer != null) {
                    val playerPane = when {
                        panes.showListDetail && !panes.showDetailPane -> {
                            Modifier
                                .align(Alignment.CenterStart)
                                .width(listPaneWidth)
                                .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                        }

                        currentDestination != Login && panes.hasSplitPanes -> {
                            Modifier
                                .align(Alignment.CenterEnd)
                                .width(detailPaneWidth)
                                .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                        }

                        else -> {
                            Modifier.fillMaxWidth()
                        }
                    }
                    // 展开条和可拖动的紧凑条共用栏位安全区，底部由各自的底栏避让逻辑处理。
                    Box(
                        playerPane
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)),
                    ) {
                        ZhihuMainReadingPlayerBar(
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomPadding).fillMaxWidth(),
                            compactBottomBarHeight = compactBottomBarHeight,
                            ui = readingUi,
                            readingPlayer = readingPlayer,
                            readingPlayerState = readingPlayerState,
                            settings = settings,
                            isExpanded = isReadingPlayerExpanded,
                            isOnReadingDetail = panes.isOnReadingDetail,
                        )
                    }
                }
            }

            AccountSettingSheet(
                visible = accountSheetVisible,
                onDismissRequest = onDismissAccountSheet,
            )

            if (readingPlayer != null) {
                ZhihuMainReadingQueueSheet(
                    ui = readingUi,
                    readingPlayer = readingPlayer,
                    readingPlayerState = readingPlayerState,
                    isOnReadingDetail = panes.isOnReadingDetail,
                    onOpenDestination = { router.openReadingDestination(it) },
                    onOpenSettings = {
                        if (currentDestination !is Account.ReadingPlaybackSettings) {
                            navigationCoordinator.navigate(Account.ReadingPlaybackSettings(), targetHost = navHost)
                        }
                    },
                )
            }
            ZhihuMainAccountDialogs(
                showExpiryPrompt = currentDestination != Login,
                onRelogin = { navigationCoordinator.navigate(Login, targetHost = navHost) },
            )
        }
    }
}
