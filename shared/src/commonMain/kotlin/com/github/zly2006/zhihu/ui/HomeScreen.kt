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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowCircleUp
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MarkUnreadChatAlt
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.account.ZhihuRequestProfile
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.MOBILE_NOTIFICATION_MESSAGE_URL
import com.github.zly2006.zhihu.data.MobileNotificationMessageOverview
import com.github.zly2006.zhihu.data.RecommendationMode
import com.github.zly2006.zhihu.data.target
import com.github.zly2006.zhihu.filter.RemoteHistorySync
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Search
import com.github.zly2006.zhihu.navigation.WritePin
import com.github.zly2006.zhihu.navigation.requestLoginNavigation
import com.github.zly2006.zhihu.notification.HOME_NOTIFICATION_REFRESH_INTERVAL_MILLIS
import com.github.zly2006.zhihu.notification.HomeNotificationAction
import com.github.zly2006.zhihu.notification.OnlineHomeNotification
import com.github.zly2006.zhihu.notification.OnlineHomeNotificationRepository
import com.github.zly2006.zhihu.notification.rememberNotificationSettingsStore
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.UserMessageDuration
import com.github.zly2006.zhihu.platform.rememberAppPrivateDirectory
import com.github.zly2006.zhihu.platform.rememberExternalUrlOpener
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.platform.rememberWebViewUrlOpener
import com.github.zly2006.zhihu.reading.RegisterReadingQueueSource
import com.github.zly2006.zhihu.theme.LocalUiBackdrop
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.NoOpUiBackdrop
import com.github.zly2006.zhihu.theme.SuppressModalOverlayEffect
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.isLiquidGlassSupported
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens
import com.github.zly2006.zhihu.ui.components.AnnouncementCard
import com.github.zly2006.zhihu.ui.components.AnnouncementCardDefaults
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppCircularProgressIndicator
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppFloatingActionButton
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.BlockByKeywordsDialog
import com.github.zly2006.zhihu.ui.components.DraggableRefreshButton
import com.github.zly2006.zhihu.ui.components.FeedAuthorBlockConfirmDialog
import com.github.zly2006.zhihu.ui.components.FeedAuthorBlockRequest
import com.github.zly2006.zhihu.ui.components.FeedAuthorBlockType
import com.github.zly2006.zhihu.ui.components.FeedCard
import com.github.zly2006.zhihu.ui.components.FeedPullToRefresh
import com.github.zly2006.zhihu.ui.components.LiquidButton
import com.github.zly2006.zhihu.ui.components.MyModalBottomSheet
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.ProgressIndicatorFooter
import com.github.zly2006.zhihu.ui.components.feedKeywordExtractionAvailable
import com.github.zly2006.zhihu.ui.components.liquidTopBarScrollScrim
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_FAB_OPACITY
import com.github.zly2006.zhihu.ui.subscreens.PREF_FAB_OPACITY
import com.github.zly2006.zhihu.ui.subscreens.SystemUpdateState
import com.github.zly2006.zhihu.ui.subscreens.rememberSystemUpdateController
import com.github.zly2006.zhihu.util.Log
import com.github.zly2006.zhihu.util.json
import com.github.zly2006.zhihu.viewmodel.QUALITY_FILTER_MODE_PREFERENCE_KEY
import com.github.zly2006.zhihu.viewmodel.QualityFilterMode
import com.github.zly2006.zhihu.viewmodel.feed.BaseFeedViewModel
import com.github.zly2006.zhihu.viewmodel.feed.HomeFeedInteractionViewModel
import com.github.zly2006.zhihu.viewmodel.feed.HomeFeedViewModel
import com.github.zly2006.zhihu.viewmodel.local.LocalHomeFeedViewModel
import com.github.zly2006.zhihu.viewmodel.rememberPaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.za.AndroidHomeFeedViewModel
import com.github.zly2006.zhihu.viewmodel.za.MixedHomeFeedViewModel
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.json.Json
import kotlin.time.Clock

const val PREFERENCE_NAME = "com.github.zly2006.zhihu_preferences"
const val ARTICLE_USE_WEBVIEW_PREFERENCE_KEY = "webviewRenderLegacy"
const val HOME_TOP_ACTIONS_TAG = "home_top_actions"
const val HOME_SEARCH_BUTTON_TAG = "home_search_button"
const val HOME_CREATE_FAB_TAG = "home_create_fab"
const val HOME_CREATE_MENU_TAG = "home_create_menu"
const val HOME_WRITE_QUESTION_BUTTON_TAG = "home_write_question_button"
const val HOME_WRITE_ANSWER_BUTTON_TAG = "home_write_answer_button"
const val HOME_WRITE_PIN_BUTTON_TAG = "home_write_pin_button"
const val HOME_NOTIFICATION_BUTTON_TAG = "home_notification_button"
const val HOME_NOTIFICATION_BUTTON_CONTENT_TAG = "home_notification_button_content"
const val HOME_NOTIFICATION_BADGE_TAG = "home_notification_badge"
const val HOME_ACCOUNT_BUTTON_TAG = "home_account_button"
const val HOME_FEED_LIST_TAG = "home_feed_list"
const val HOME_REFRESH_BUTTON_TAG = "home_refresh_button"
const val HOME_AUTHOR_POLL_ANNOUNCEMENT_TAG = "home_author_poll_announcement"
const val HOME_ONLINE_NOTIFICATION_TAG = "home_online_notification"
const val HOME_PIN_ANNOUNCEMENT_READ_KEY_PREFIX = "readHomePinAnnouncement_"
private const val MAX_HOME_PIN_ANNOUNCEMENTS = 3

fun homeAuthorPollAnnouncementTag(pinId: Long): String = "$HOME_AUTHOR_POLL_ANNOUNCEMENT_TAG:$pinId"

fun homeOnlineNotificationTag(uuid: String): String = "$HOME_ONLINE_NOTIFICATION_TAG:$uuid"

fun homePinAnnouncementReadKey(pinId: Long): String = "$HOME_PIN_ANNOUNCEMENT_READ_KEY_PREFIX$pinId"

// Pager can dispose this page while its feed ViewModels survive. Keep the header rows and
// synchronization owner alive too, so restoring a saved list index does not shift the visible card.
private class HomeScreenState(
    settings: SettingsStore,
) : ViewModel() {
    val remoteHistory = RemoteHistorySync(settings)
    val onlineNotifications = mutableStateOf(emptyList<OnlineHomeNotification>())
    val authorPinAnnouncements = mutableStateOf(emptyList<HomePinAnnouncement>())
    val dismissedUpdateVersion = mutableStateOf<String?>(null)
}

/**
 * 首页信息流页面。
 *
 * 页面顶部承载搜索、通知、账号入口等高频操作，主体是可分页的推荐信息流，底部可按设置显示可拖动刷新 FAB。
 * 设计上首页同时响应推荐算法、Duo3 账号入口迁移、更新公告、在线通知、作者动态和未读通知等状态，因此 UI 改动时要同时检查
 * `recommendationMode`、`duo3_home_account`、`showRefreshFab` 和账号面板相关路径。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    scrollToTopTrigger: Int,
    innerPadding: PaddingValues,
    showTopActions: Boolean = true,
    isActive: Boolean = true,
) {
    val readingPlayerOverlayPadding = LocalReadingPlayerOverlayPadding.current
    val navigator = LocalNavigator.current
    val baseEnvironment = rememberPaginationEnvironment(allowGuestAccess = true)
    val settings = rememberSettingsStore()
    val homeState: HomeScreenState = viewModel { HomeScreenState(settings) }
    val remoteHistory = homeState.remoteHistory
    val paginationEnvironment = remember(baseEnvironment, remoteHistory) { remoteHistory.feedEnvironment(baseEnvironment) }
    val appPrivateDirectory = rememberAppPrivateDirectory()
    val notificationSettings = rememberNotificationSettingsStore()
    val userMessages = rememberUserMessageSink()
    val openExternalUrl = rememberExternalUrlOpener()
    val openWebViewUrl = rememberWebViewUrlOpener()
    val lifecycleOwner = LocalLifecycleOwner.current

    val duo3HomeAccount = settings.getBoolean("duo3_home_account", false)
    val showRefreshFab = settings.getBoolean("showRefreshFab", true)
    val autoRefreshOnStartup = settings.getBoolean(AUTO_REFRESH_HOME_ON_STARTUP_PREFERENCE_KEY, true)
    val showUnreadBadge = notificationSettings.getUnreadBadgeEnabled()
    var showAccountBottomSheet by remember { mutableStateOf(false) }
    var showCreateMenu by remember { mutableStateOf(false) }
    val createMenuBlurRadius by animateDpAsState(
        targetValue = if (showCreateMenu) 8.dp else 0.dp,
        animationSpec = tween(durationMillis = 200),
        label = "createMenuBlurRadius",
    )

    // 获取当前推荐算法设置
    val currentRecommendationMode =
        RecommendationMode.entries.find {
            it.key == settings.getString("recommendationMode", RecommendationMode.MIXED.key)
        } ?: RecommendationMode.MIXED
    val startupCacheFile = remember(appPrivateDirectory, currentRecommendationMode) {
        Path(appPrivateDirectory, homeFeedStartupCacheFileName(currentRecommendationMode))
    }

    val account = rememberAccountSettingsAccountState().value
    if (account.login && !account.hasRequiredCookie) {
        AppAlertDialog(
            onDismissRequest = {},
            title = { Text("Cookie 不完整") },
            text = { Text("当前登录信息缺少必要的 Cookie d_c0，请重新登录。") },
            confirmButton = {
                AppTextButton(onClick = ::requestLoginNavigation) {
                    Text("重新登录")
                }
            },
        )
    }
    val updateState by rememberSystemUpdateController().state.collectAsState()
    val updateAnnouncement = updateState as? SystemUpdateState.UpdateAvailable
    val versionName = rememberAppVersionInfo().substringBefore(' ').takeIf { it.firstOrNull()?.isDigit() == true }
    val onlineNotificationRepository = remember(settings) {
        OnlineHomeNotificationRepository(settings)
    }
    var onlineNotifications by homeState.onlineNotifications
    val isDebuggable = rememberHomeIsDebuggable()
    val viewModel: BaseFeedViewModel = when (currentRecommendationMode) {
        RecommendationMode.WEB -> viewModel { HomeFeedViewModel() }
        RecommendationMode.ANDROID -> viewModel { AndroidHomeFeedViewModel() }
        RecommendationMode.LOCAL -> viewModel { LocalHomeFeedViewModel() }
        RecommendationMode.MIXED -> viewModel { MixedHomeFeedViewModel() }
    }
    val localHomeViewModel = viewModel as? LocalHomeFeedViewModel
    val readingQueueSourceId = "home:${currentRecommendationMode.name}"
    RegisterReadingQueueSource(
        sourceId = readingQueueSourceId,
        items = viewModel.displayItems,
    )

    var dismissedUpdateVersion by homeState.dismissedUpdateVersion
    var authorPinAnnouncements by homeState.authorPinAnnouncements

    val listState = rememberLazyListState()
    var cachedScrollToTopTrigger by remember { mutableIntStateOf(scrollToTopTrigger) }
    LaunchedEffect(scrollToTopTrigger) {
        when (
            topLevelReselectAction(
                triggerDelta = scrollToTopTrigger - cachedScrollToTopTrigger,
                isAtTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0,
            )
        ) {
            TopLevelReselectAction.Refresh -> viewModel.refresh(paginationEnvironment)
            TopLevelReselectAction.ScrollToTop -> listState.animateScrollToItem(0)
            null -> {}
        }
        cachedScrollToTopTrigger = scrollToTopTrigger
    }

    var unreadCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        try {
            unreadCount = paginationEnvironment
                .get("$MOBILE_NOTIFICATION_MESSAGE_URL?limit=20", profile = ZhihuRequestProfile.Mobile)
                .json<MobileNotificationMessageOverview>()
                .totalUnreadCount
        } catch (_: Exception) {
            // 忽略错误
        }
    }

    val latestLoadedDisplayItems = viewModel.latestLoadedDisplayItems.value
    LaunchedEffect(latestLoadedDisplayItems) {
        if (latestLoadedDisplayItems.isNotEmpty()) {
            encodeHomeFeedStartupSnapshot(latestLoadedDisplayItems)?.let { serialized ->
                withContext(Dispatchers.Default) {
                    runCatching {
                        SystemFileSystem.sink(startupCacheFile).buffered().use { it.writeString(serialized) }
                    }
                }
            }
        }
    }

    val completedPageCount = viewModel.completedPageCount
    LaunchedEffect(completedPageCount) {
        if (completedPageCount > 0 &&
            currentRecommendationMode == RecommendationMode.WEB &&
            settings.getString(QUALITY_FILTER_MODE_PREFERENCE_KEY, QualityFilterMode.RULES.name) == QualityFilterMode.HIDE.name &&
            viewModel.displayItems.isEmpty() &&
            !viewModel.isEnd
        ) {
            viewModel.loadMore(paginationEnvironment)
        }
    }

    LaunchedEffect(lifecycleOwner, currentRecommendationMode, account.login, account.id, autoRefreshOnStartup, isActive) {
        if (!isActive) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (account.login &&
                account.hasRequiredCookie &&
                settings.getBoolean("enableContentFilter", true) &&
                !settings.getBoolean("reverseBlock", false)
            ) {
                remoteHistory.start(homeState.viewModelScope, baseEnvironment)
            }
            if (!account.login && settings.getBoolean("loginForRecommendation", true)) {
                requestLoginNavigation()
            } else if (viewModel.displayItems.isEmpty()) {
                val cachedItems = if (autoRefreshOnStartup) {
                    emptyList()
                } else {
                    withContext(Dispatchers.Default) {
                        runCatching {
                            if (SystemFileSystem.exists(startupCacheFile)) {
                                SystemFileSystem.source(startupCacheFile).buffered().use { source ->
                                    decodeHomeFeedStartupSnapshot(source.readString())
                                }
                            } else {
                                emptyList()
                            }
                        }.getOrDefault(emptyList())
                    }
                }
                if (cachedItems.isNotEmpty()) {
                    remoteHistory.awaitRecentPage()
                    val unreadCachedItems = remoteHistory.filterRemoteReads(cachedItems)
                    if (unreadCachedItems.isEmpty()) {
                        viewModel.refresh(paginationEnvironment)
                    } else {
                        viewModel.addDisplayItems(unreadCachedItems)
                    }
                } else {
                    viewModel.refresh(paginationEnvironment)
                }
            }
        }
    }

    val historyRevision by remoteHistory.importedRevision.collectAsState()
    LaunchedEffect(remoteHistory, viewModel, historyRevision, isActive) {
        if (!isActive) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it }
        snapshotFlow { viewModel.displayItems.toList() }.collectLatest { items ->
            // Keep cards already reached by the user stable; only prune the unseen tail in place.
            val visibleKeys = listState.layoutInfo.visibleItemsInfo
                .map { it.key }
                .toSet()
            val lastVisible = items.indexOfLast { it.stableKey in visibleKeys }
            val candidates = items.drop(lastVisible + 1)
            val keptKeys = remoteHistory.filterRemoteReads(candidates).map { it.stableKey }.toSet()
            val removedKeys = candidates.filterNot { it.stableKey in keptKeys }.map { it.stableKey }.toSet()
            // The user may have scrolled while the database query was suspended.
            val currentVisibleKeys = listState.layoutInfo.visibleItemsInfo
                .map { it.key }
                .toSet()
            val protectedEnd = viewModel.displayItems.indexOfLast { it.stableKey in currentVisibleKeys }
            for (index in viewModel.displayItems.lastIndex downTo protectedEnd + 1) {
                if (viewModel.displayItems[index].stableKey in removedKeys) viewModel.displayItems.removeAt(index)
            }
            viewModel.latestLoadedDisplayItems.value = remoteHistory.filterRemoteReads(viewModel.latestLoadedDisplayItems.value)
        }
    }

    LaunchedEffect(lifecycleOwner, scrollToTopTrigger) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val loadedAnnouncements = try {
                paginationEnvironment
                    .fetchJson(ZHIHU_PLUS_AUTHOR_PINS_URL, "")
                    ?.let(::decodeHomePinAnnouncements)
                    ?.filter {
                        it.kind == HomePinAnnouncementKind.Poll ||
                            it.createdAtEpochSeconds >= Clock.System.now().epochSeconds - 5 * 24 * 60 * 60
                    }?.filterNot { settings.getBoolean(homePinAnnouncementReadKey(it.pinId), false) }
                    ?.take(MAX_HOME_PIN_ANNOUNCEMENTS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("HomeScreen", "Failed to load home pin announcements", e)
                null
            }
            if (loadedAnnouncements != null) {
                authorPinAnnouncements = loadedAnnouncements
            }
        }
    }

    LaunchedEffect(lifecycleOwner, paginationEnvironment, versionName) {
        if (versionName != null) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    try {
                        onlineNotifications = onlineNotificationRepository.load(
                            versionName = versionName,
                            httpClient = paginationEnvironment.httpClient(),
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("HomeScreen", "Failed to load online notifications", e)
                    }
                    delay(HOME_NOTIFICATION_REFRESH_INTERVAL_MILLIS)
                }
            }
        }
    }

    // 显示错误信息
    LaunchedEffect(viewModel.errorMessage) {
        viewModel.errorMessage?.let {
            userMessages.showMessage(it, UserMessageDuration.Long)
        }
    }

    var feedAuthorBlockRequest by remember { mutableStateOf<FeedAuthorBlockRequest?>(null) }

    // 按关键词屏蔽对话框
    var showBlockByKeywordsDialog by remember { mutableStateOf(false) }
    var feedToBlockByKeywords by remember { mutableStateOf<Pair<String, String?>?>(null) } // 二元组内容为标题和摘要。
    val pageTurnTarget = rememberPageTurnTarget(
        listState = listState,
        enabled = isActive &&
            !showAccountBottomSheet &&
            !showCreateMenu &&
            feedAuthorBlockRequest == null &&
            !showBlockByKeywordsDialog &&
            (!account.login || account.hasRequiredCookie),
    )

    Box(modifier = Modifier.fillMaxSize()) {
        AppScaffold(
            modifier = Modifier
                .fillMaxSize()
                .blur(createMenuBlurRadius),
            topBar = {
                if (!showTopActions) {
                    return@AppScaffold
                }
                val uiStyle = LocalUiStyle.current
                val backdrop = LocalUiBackdrop.current
                val glassTokens = liquidGlassSemanticTokens()
                val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                if (duo3HomeAccount) {
                    Box {
                        if (uiStyle != UiStyle.LiquidGlass) {
                            val backingModifier = if (uiStyle == UiStyle.Miuix) {
                                backdrop.chromeSurface(floating = false)
                            } else {
                                Modifier
                            }
                            Surface(
                                modifier = Modifier
                                    .height(statusBarTop + 8.dp + 32.dp)
                                    .fillMaxWidth()
                                    .then(backingModifier),
                                color = if (uiStyle == UiStyle.Miuix && backdrop.isActive) {
                                    androidx.compose.ui.graphics.Color.Transparent
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                            ) { }
                        }
                        Row(
                            modifier = Modifier
                                .testTag(HOME_TOP_ACTIONS_TAG)
                                .fillMaxWidth()
                                .padding(top = statusBarTop)
                                .padding(16.dp, 8.dp, 16.dp, 0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val pillShape = RoundedCornerShape(if (uiStyle == UiStyle.Miuix) 20.dp else 32.dp)
                            val pillGlassMod = if (uiStyle == UiStyle.LiquidGlass && backdrop.isActive) {
                                backdrop.chromeSurface(
                                    shape = pillShape,
                                    tint = glassTokens.chromeTint,
                                    floating = true,
                                )
                            } else {
                                Modifier
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(64.dp)
                                    .then(pillGlassMod)
                                    .testTag(HOME_SEARCH_BUTTON_TAG),
                                shape = pillShape,
                                color = when {
                                    uiStyle == UiStyle.LiquidGlass && backdrop.isActive -> androidx.compose.ui.graphics.Color.Transparent
                                    uiStyle == UiStyle.LiquidGlass -> glassTokens.contentSurface
                                    uiStyle == UiStyle.Miuix -> MaterialTheme.colorScheme.surfaceContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                onClick = {
                                    navigator.onNavigate(
                                        Search(query = ""),
                                    )
                                },
                            ) {
                                CompositionLocalProvider(LocalUiBackdrop provides NoOpUiBackdrop) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(start = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Default.Search,
                                            contentDescription = "搜索",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "搜索",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.weight(1f),
                                        )

                                        AppIconButton(
                                            onClick = { showAccountBottomSheet = true },
                                            modifier = Modifier
                                                .size(64.dp)
                                                .testTag(HOME_ACCOUNT_BUTTON_TAG),
                                        ) {
                                            Box(Modifier.padding(12.dp)) {
                                                BadgedBox(
                                                    badge = {
                                                        if (showUnreadBadge && unreadCount > 0) {
                                                            Badge { }
                                                        }
                                                    },
                                                ) {
                                                    val avatarUrl = account.avatarUrl
                                                    if (avatarUrl != null) {
                                                        AsyncImage(
                                                            model = avatarUrl,
                                                            contentDescription = "账号",
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier
                                                                .size(40.dp)
                                                                .border(
                                                                    0.5.dp,
                                                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                                                                    CircleShape,
                                                                ).clip(CircleShape),
                                                        )
                                                    } else {
                                                        Icon(
                                                            Icons.Default.AccountCircle,
                                                            contentDescription = "账号",
                                                            tint = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.size(40.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val homeScrolledFraction by remember {
                        derivedStateOf {
                            if (listState.firstVisibleItemIndex > 0) {
                                1f
                            } else {
                                (listState.firstVisibleItemScrollOffset / 120f).coerceIn(0f, 1f)
                            }
                        }
                    }
                    val topBarSurfaceModifier = when (uiStyle) {
                        UiStyle.Miuix -> backdrop.chromeSurface(floating = false)
                        UiStyle.LiquidGlass -> liquidTopBarScrollScrim(
                            overlappedFraction = homeScrolledFraction,
                            canvasColor = glassTokens.canvas,
                        )
                        else -> Modifier
                    }
                    Surface(
                        modifier = topBarSurfaceModifier,
                        color = when {
                            uiStyle == UiStyle.Miuix && backdrop.isActive -> androidx.compose.ui.graphics.Color.Transparent
                            uiStyle == UiStyle.LiquidGlass -> androidx.compose.ui.graphics.Color.Transparent
                            else -> MaterialTheme.colorScheme.surface
                        },
                        shadowElevation = if (uiStyle == UiStyle.Material3) 4.dp else 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .testTag(HOME_TOP_ACTIONS_TAG)
                                .fillMaxWidth()
                                .padding(top = statusBarTop)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val searchBarShape = when (uiStyle) {
                                UiStyle.Miuix -> RoundedCornerShape(16.dp)
                                UiStyle.LiquidGlass -> RoundedCornerShape(glassTokens.floatingCornerRadius)
                                UiStyle.Material3 -> RoundedCornerShape(24.dp)
                            }
                            val searchGlassMod = if (uiStyle == UiStyle.LiquidGlass && backdrop.isActive) {
                                backdrop.chromeSurface(
                                    shape = searchBarShape,
                                    tint = glassTokens.chromeTint,
                                    floating = true,
                                )
                            } else {
                                Modifier
                            }
                            if (uiStyle == UiStyle.LiquidGlass && isLiquidGlassSupported) {
                                LiquidButton(
                                    onClick = { navigator.onNavigate(Search(query = "")) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(glassTokens.floatingControlMinHeight)
                                        .testTag(HOME_SEARCH_BUTTON_TAG),
                                    containerColor = androidx.compose.ui.graphics.Color.Unspecified,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    floating = true,
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Default.Search,
                                            contentDescription = "搜索",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "搜索内容",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(if (uiStyle == UiStyle.LiquidGlass) glassTokens.floatingControlMinHeight else 38.dp)
                                        .then(searchGlassMod)
                                        .testTag(HOME_SEARCH_BUTTON_TAG),
                                    shape = searchBarShape,
                                    color = when {
                                        uiStyle == UiStyle.LiquidGlass && backdrop.isActive -> androidx.compose.ui.graphics.Color.Transparent
                                        uiStyle == UiStyle.LiquidGlass -> glassTokens.contentSurface
                                        uiStyle == UiStyle.Miuix -> MaterialTheme.colorScheme.surfaceContainer
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    onClick = {
                                        navigator.onNavigate(
                                            Search(query = ""),
                                        )
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Default.Search,
                                            contentDescription = "搜索",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "搜索内容",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            val notifGlassMod = if (uiStyle == UiStyle.LiquidGlass && backdrop.isActive) {
                                backdrop.chromeSurface(
                                    shape = CircleShape,
                                    tint = glassTokens.chromeTint,
                                    floating = true,
                                )
                            } else {
                                Modifier
                            }
                            if (uiStyle == UiStyle.LiquidGlass && isLiquidGlassSupported) {
                                LiquidButton(
                                    onClick = { navigator.onNavigate(Notification) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag(HOME_NOTIFICATION_BUTTON_TAG),
                                    containerColor = androidx.compose.ui.graphics.Color.Unspecified,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    contentPadding = PaddingValues(0.dp),
                                    floating = true,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .testTag(HOME_NOTIFICATION_BUTTON_CONTENT_TAG),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (showUnreadBadge && unreadCount > 0) {
                                                    Badge(modifier = Modifier.testTag(HOME_NOTIFICATION_BADGE_TAG)) {
                                                        Text("$unreadCount")
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(
                                                Icons.Default.Notifications,
                                                contentDescription = "通知",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .then(notifGlassMod)
                                        .testTag(HOME_NOTIFICATION_BUTTON_TAG)
                                        .clickable(role = Role.Button) {
                                            navigator.onNavigate(Notification)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    // 点击盒与内容盒分离，避免 IconButton 的裁剪边界截掉 BadgedBox 的 badge。
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .testTag(HOME_NOTIFICATION_BUTTON_CONTENT_TAG),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (showUnreadBadge && unreadCount > 0) {
                                                    Badge(modifier = Modifier.testTag(HOME_NOTIFICATION_BADGE_TAG)) {
                                                        Text("$unreadCount")
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(
                                                Icons.Default.Notifications,
                                                contentDescription = "通知",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
        ) { scaffoldPadding ->
            if (duo3HomeAccount && showAccountBottomSheet) {
                MyModalBottomSheet(
                    onDismissRequest = { showAccountBottomSheet = false },
                    containerColor = if (LocalUiStyle.current == UiStyle.Material3) {
                        MaterialTheme.colorScheme.surfaceContainer
                    } else {
                        androidx.compose.material3.BottomSheetDefaults.ContainerColor
                    },
                ) {
                    AccountSettingScreen(
                        innerPadding = PaddingValues(0.dp),
                        unreadCount = unreadCount,
                        showUnreadBadge = showUnreadBadge,
                        onDismissRequest = { showAccountBottomSheet = false },
                    )
                }
            }

            FeedPullToRefresh(viewModel, PaddingValues(top = scaffoldPadding.calculateTopPadding())) {
                val obscuredPadding = PaddingValues(
                    top = scaffoldPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding() + readingPlayerOverlayPadding,
                )
                PaginatedList(
                    items = viewModel.displayItems,
                    listState = listState,
                    modifier = Modifier
                        .pageTurnViewportWithGuide(pageTurnTarget, obscuredPadding)
                        .testTag(HOME_FEED_LIST_TAG),
                    contentPadding = PaddingValues(
                        top = obscuredPadding.calculateTopPadding() + 8.dp,
                        bottom = obscuredPadding.calculateBottomPadding(),
                    ),
                    onLoadMore = { viewModel.loadMore(paginationEnvironment) },
                    footer = ProgressIndicatorFooter,
                    key = { item -> item.stableKey },
                    topContent = {
                        item {
                            val availableUpdate = updateAnnouncement

                            AnnouncementCard(
                                visible = availableUpdate != null && dismissedUpdateVersion != availableUpdate.version,
                                title = "发现新版本：${availableUpdate?.version}${if (availableUpdate?.isNightly == true) " (Nightly)" else ""}",
                                leadingIcon = { Icon(Icons.Default.ArrowCircleUp, contentDescription = null) },
                                accept = { Text("查看更新") },
                                onAccept = {
                                    navigator.onNavigate(Account.SystemAndUpdateSettings())
                                },
                                dismiss = { Text("以后") },
                                onDismiss = {
                                    availableUpdate?.version?.let { versionStr ->
                                        dismissedUpdateVersion = versionStr
                                    }
                                },
                                colors = AnnouncementCardDefaults.colorsImportant(),
                            )
                        }
                        onlineNotifications.forEach { notification ->
                            val markRead = {
                                onlineNotificationRepository.markRead(notification)
                                onlineNotifications = onlineNotifications.filterNot { it.uuid == notification.uuid }
                            }
                            item(notification.uuid) {
                                Box(modifier = Modifier.animateItem()) {
                                    AnnouncementCard(
                                        modifier = Modifier.testTag(homeOnlineNotificationTag(notification.uuid)),
                                        visible = true,
                                        title = notification.title,
                                        leadingIcon = { Icon(Icons.Default.Notifications, contentDescription = null) },
                                        content = notification.content,
                                        accept = notification.accept?.let { accept ->
                                            { Text(accept.text) }
                                        },
                                        onAccept = {
                                            when (val action = notification.accept?.action) {
                                                is HomeNotificationAction.OpenUrl ->
                                                    if (action.inWebView) openWebViewUrl(action.url) else openExternalUrl(action.url)
                                                is HomeNotificationAction.Navigate -> navigator.onNavigate(action.destination)
                                                is HomeNotificationAction.SetBoolean -> settings.putBoolean(action.name, action.value)
                                                is HomeNotificationAction.SetString -> settings.putString(action.name, action.value)
                                                is HomeNotificationAction.SetInt -> settings.putInt(action.name, action.value)
                                                null -> return@AnnouncementCard
                                            }
                                            markRead()
                                        },
                                        dismiss = { Text(notification.dismiss) },
                                        onDismiss = markRead,
                                    )
                                }
                            }
                        }
                        authorPinAnnouncements.forEach { announcement ->
                            item(announcement.pinId) {
                                AnnouncementCard(
                                    modifier = Modifier.testTag(homeAuthorPollAnnouncementTag(announcement.pinId)),
                                    visible = true,
                                    title = if (announcement.kind == HomePinAnnouncementKind.Poll) {
                                        "请给未来的知乎++提出建议"
                                    } else {
                                        "知乎++新动态"
                                    },
                                    leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null) },
                                    content = buildString {
                                        append(announcement.title)
                                        val details = buildList {
                                            if (announcement.optionCount > 0) {
                                                add("${announcement.optionCount} 个选项")
                                            }
                                            if (announcement.memberCount > 0) {
                                                add("${announcement.memberCount} 人已参与")
                                            }
                                        }
                                        if (details.isNotEmpty()) {
                                            append("\n")
                                            append(details.joinToString(" · "))
                                        }
                                    },
                                    accept = {
                                        Text(if (announcement.kind == HomePinAnnouncementKind.Poll) "去投票" else "查看")
                                    },
                                    onAccept = {
                                        settings.putBoolean(homePinAnnouncementReadKey(announcement.pinId), true)
                                        authorPinAnnouncements = authorPinAnnouncements.filterNot {
                                            it.pinId == announcement.pinId
                                        }
                                        navigator.onNavigate(Pin(announcement.pinId))
                                    },
                                    dismiss = { Text("关闭") },
                                    onDismiss = {
                                        settings.putBoolean(homePinAnnouncementReadKey(announcement.pinId), true)
                                        authorPinAnnouncements = authorPinAnnouncements.filterNot {
                                            it.pinId == announcement.pinId
                                        }
                                    },
                                )
                            }
                        }
                    },
                ) { item ->
                    FeedCard(
                        item,
                        readingQueueSourceId = readingQueueSourceId,
                        thumbnailUrl = when (val target = item.feed?.target) {
                            is Feed.AnswerTarget -> target.thumbnail
                            else -> null
                        },
                        menuItems = { dismissMenu ->
                            if (feedKeywordExtractionAvailable) {
                                AppDropdownMenuItem(
                                    text = { Text("按关键词屏蔽") },
                                    onClick = {
                                        dismissMenu()
                                        viewModel.handleBlockByKeywords(paginationEnvironment, userMessages, item) { (_, contentInfo) ->
                                            feedToBlockByKeywords = contentInfo.first to contentInfo.second
                                            showBlockByKeywordsDialog = true
                                        }
                                    },
                                )
                            }
                            AppDropdownMenuItem(
                                text = { Text("屏蔽用户") },
                                onClick = {
                                    dismissMenu()
                                    viewModel.handleBlockUser(paginationEnvironment, userMessages, item) { authorInfo ->
                                        feedAuthorBlockRequest = FeedAuthorBlockRequest(
                                            type = FeedAuthorBlockType.CONTENT_AUTHOR,
                                            userId = authorInfo.first,
                                            userName = authorInfo.second,
                                        )
                                    }
                                },
                            )
                            val canBlockQuestionAuthor = when (item.feed?.target) {
                                is Feed.AnswerTarget, is Feed.QuestionTarget -> true
                                else -> item.raw is DataHolder.Answer || item.raw is DataHolder.Question
                            }
                            if (canBlockQuestionAuthor) {
                                AppDropdownMenuItem(
                                    text = { Text("屏蔽提问者") },
                                    onClick = {
                                        dismissMenu()
                                        viewModel.handleBlockQuestionAuthor(paginationEnvironment, userMessages, item) { authorInfo ->
                                            feedAuthorBlockRequest = FeedAuthorBlockRequest(
                                                type = FeedAuthorBlockType.QUESTION_AUTHOR,
                                                userId = authorInfo.first,
                                                userName = authorInfo.second,
                                            )
                                        }
                                    },
                                )
                            }
                            val topics = when (val raw = item.raw) {
                                is DataHolder.Answer -> raw.question.topics
                                is DataHolder.Question -> raw.topics
                                is DataHolder.Article -> raw.topics ?: emptyList()
                                is DataHolder.Pin -> raw.topics ?: emptyList()
                                else -> emptyList()
                            }
                            topics.forEach { topic ->
                                AppDropdownMenuItem(
                                    text = { Text("屏蔽「${topic.name}」") },
                                    onClick = {
                                        dismissMenu()
                                        viewModel.handleBlockTopic(userMessages, topic.id, topic.name)
                                    },
                                )
                            }
                        },
                    ) { clickedItem, destination ->
                        val feed = clickedItem.feed
                        if (feed != null) {
//                            DataHolder.putFeed(feed)
                            (viewModel as? HomeFeedInteractionViewModel)
                                ?.onUiContentClick(paginationEnvironment, feed, clickedItem)
                        } else {
                            localHomeViewModel?.onLocalItemOpened(clickedItem)
                        }
                        if (destination != null) {
                            navigator.onNavigate(destination)
                        }
                    }
                }

                if (showRefreshFab) {
                    if (isDebuggable) {
                        DraggableRefreshButton(
                            onClick = {
                                val data = Json.encodeToString(viewModel.debugData)
                                paginationEnvironment.setPlainTextClipboard("data", data)
                                userMessages.showShortMessage("已复制调试数据")
                            },
                            preferenceName = "copyAll",
                            bottomAvoidance = readingPlayerOverlayPadding + 156.dp,
                        ) {
                            Icon(Icons.Default.CopyAll, contentDescription = "复制")
                        }
                    }
                    DraggableRefreshButton(
                        modifier = Modifier.testTag(HOME_REFRESH_BUTTON_TAG),
                        bottomAvoidance = readingPlayerOverlayPadding + 88.dp,
                        onClick = { viewModel.refresh(paginationEnvironment) },
                    ) {
                        if (viewModel.isLoading) {
                            AppCircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                color = LocalContentColor.current,
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新")
                        }
                    }
                }
            }
        }

        if (showCreateMenu) SuppressModalOverlayEffect()
        AnimatedVisibility(
            visible = showCreateMenu,
            enter = fadeIn(animationSpec = tween(durationMillis = 120)),
            exit = fadeOut(animationSpec = tween(durationMillis = 120)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.16f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        showCreateMenu = false
                    },
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 16.dp,
                    bottom = innerPadding.calculateBottomPadding() + readingPlayerOverlayPadding + 16.dp,
                ),
            horizontalAlignment = Alignment.End,
        ) {
            AnimatedVisibility(
                visible = showCreateMenu,
                enter = fadeIn(animationSpec = tween(durationMillis = 120)) +
                    scaleIn(
                        initialScale = 0.92f,
                        transformOrigin = TransformOrigin(1f, 1f),
                        animationSpec = tween(durationMillis = 180),
                    ) +
                    slideInVertically(animationSpec = tween(durationMillis = 180)) { it / 8 },
                exit = fadeOut(animationSpec = tween(durationMillis = 90)) +
                    scaleOut(
                        targetScale = 0.96f,
                        transformOrigin = TransformOrigin(1f, 1f),
                        animationSpec = tween(durationMillis = 120),
                    ) +
                    slideOutVertically(animationSpec = tween(durationMillis = 120)) { it / 8 },
            ) {
                val createMenuStyle = LocalUiStyle.current
                val createMenuTokens = liquidGlassSemanticTokens()
                Column(horizontalAlignment = Alignment.End) {
                    Surface(
                        modifier = Modifier
                            .width(196.dp)
                            .testTag(HOME_CREATE_MENU_TAG),
                        shape = when (createMenuStyle) {
                            UiStyle.LiquidGlass -> RoundedCornerShape(24.dp)
                            UiStyle.Miuix -> RoundedCornerShape(16.dp)
                            UiStyle.Material3 -> RoundedCornerShape(16.dp)
                        },
                        color = when (createMenuStyle) {
                            UiStyle.LiquidGlass -> MaterialTheme.colorScheme.surfaceBright
                            UiStyle.Miuix -> top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surfaceContainer
                            UiStyle.Material3 -> MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = if (createMenuStyle == UiStyle.LiquidGlass) {
                            androidx.compose.foundation.BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                        } else {
                            null
                        },
                        tonalElevation = if (createMenuStyle == UiStyle.Material3) 6.dp else 0.dp,
                        shadowElevation = if (createMenuStyle == UiStyle.LiquidGlass) 12.dp else 6.dp,
                    ) {
                        Column(
                            modifier = if (createMenuStyle == UiStyle.LiquidGlass) {
                                Modifier.padding(vertical = 4.dp)
                            } else {
                                Modifier
                            },
                        ) {
                            AppDropdownMenuItem(
                                modifier = Modifier.testTag(HOME_WRITE_QUESTION_BUTTON_TAG),
                                text = { Text("提问题") },
                                leadingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Default.HelpOutline,
                                        contentDescription = null,
                                        tint = if (createMenuStyle == UiStyle.LiquidGlass) {
                                            createMenuTokens.settingIconOrange
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                },
                                onClick = {
                                    showCreateMenu = false
                                    userMessages.showShortMessage("正在施工")
                                },
                            )
                            if (createMenuStyle == UiStyle.LiquidGlass) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                            AppDropdownMenuItem(
                                modifier = Modifier.testTag(HOME_WRITE_ANSWER_BUTTON_TAG),
                                text = { Text("写回答") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = null,
                                        tint = if (createMenuStyle == UiStyle.LiquidGlass) {
                                            createMenuTokens.settingIconBlue
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                },
                                onClick = {
                                    showCreateMenu = false
                                    userMessages.showShortMessage("正在施工")
                                },
                            )
                            if (createMenuStyle == UiStyle.LiquidGlass) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                            AppDropdownMenuItem(
                                modifier = Modifier.testTag(HOME_WRITE_PIN_BUTTON_TAG),
                                text = { Text("发想法") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.MarkUnreadChatAlt,
                                        contentDescription = null,
                                        tint = if (createMenuStyle == UiStyle.LiquidGlass) {
                                            createMenuTokens.settingIconTeal
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                },
                                onClick = {
                                    showCreateMenu = false
                                    navigator.onNavigate(WritePin())
                                },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
            val createFabOpacity = remember(settings) {
                settings.getInt(PREF_FAB_OPACITY, DEFAULT_FAB_OPACITY).coerceIn(10, 100) / 100f
            }
            AppFloatingActionButton(
                modifier = Modifier.testTag(HOME_CREATE_FAB_TAG),
                onClick = { showCreateMenu = !showCreateMenu },
                shape = CircleShape,
                containerColor = FloatingActionButtonDefaults.containerColor.copy(alpha = createFabOpacity),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = createFabOpacity),
                elevation = if (createFabOpacity < 1f) {
                    FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
                } else {
                    FloatingActionButtonDefaults.elevation()
                },
            ) {
                Icon(Icons.Default.Add, contentDescription = "创作")
            }
        }
    }

    FeedAuthorBlockConfirmDialog(
        request = feedAuthorBlockRequest,
        displayItems = viewModel.displayItems,
        onDismiss = { feedAuthorBlockRequest = null },
        onConfirm = {
            viewModel.refresh(paginationEnvironment)
            feedAuthorBlockRequest = null
        },
    )

    // 按关键词屏蔽对话框
    feedToBlockByKeywords?.let { (title, excerpt) ->
        BlockByKeywordsDialog(
            showDialog = showBlockByKeywordsDialog,
            feedTitle = title,
            feedExcerpt = excerpt,
            onDismiss = {
                showBlockByKeywordsDialog = false
                feedToBlockByKeywords = null
            },
            onConfirm = {
                viewModel.refresh(paginationEnvironment)
                showBlockByKeywordsDialog = false
                feedToBlockByKeywords = null
            },
        )
    }
}
