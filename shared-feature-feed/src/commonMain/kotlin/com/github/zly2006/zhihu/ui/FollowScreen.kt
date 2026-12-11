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

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.target
import com.github.zly2006.zhihu.i18n.FeedStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.platform.UserMessageDuration
import com.github.zly2006.zhihu.reading.RegisterReadingQueueSource
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.ActivityStatsRow
import com.github.zly2006.zhihu.ui.components.AppBackButton
import com.github.zly2006.zhihu.ui.components.AppBadge
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.AppTabRow
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.FeedAuthorBlockConfirmDialog
import com.github.zly2006.zhihu.ui.components.FeedAuthorBlockRequest
import com.github.zly2006.zhihu.ui.components.FeedAuthorBlockType
import com.github.zly2006.zhihu.ui.components.FeedCard
import com.github.zly2006.zhihu.ui.components.FeedItemSurface
import com.github.zly2006.zhihu.ui.components.FeedPullToRefresh
import com.github.zly2006.zhihu.ui.components.NoOpPagerNestedScrollConnection
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.RefreshShortcutScope
import com.github.zly2006.zhihu.ui.components.contentClickable
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberNavEntryOnTop
import com.github.zly2006.zhihu.ui.components.rememberNestedHorizontalPagerConnection
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.ui.platform.PlatformBackHandler
import com.github.zly2006.zhihu.ui.state.rememberVisitViewModelStoreOwner
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.feed.BaseFeedViewModel
import com.github.zly2006.zhihu.viewmodel.feed.FollowPinViewModel
import com.github.zly2006.zhihu.viewmodel.feed.FollowRecommendViewModel
import com.github.zly2006.zhihu.viewmodel.feed.FollowViewModel
import com.github.zly2006.zhihu.viewmodel.feed.PeopleActivitiesViewModel
import com.github.zly2006.zhihu.viewmodel.feed.RecentMomentsViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

private class FollowScreenData : ViewModel() {
    var selectedTabIndex by mutableIntStateOf(0)
    val listStates = List(3) { LazyListState() }
    val followingUsersListState = LazyListState()
}

/** 关注页保留总览和横向滚动位置，只持有当前选中的单人动态。 */
internal class FollowAccountState :
    ViewModel(),
    ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
    private val models = ViewModelProvider.create(
        this,
        viewModelFactory {
            initializer { FollowRecommendViewModel() }
            initializer { FollowViewModel() }
            initializer { FollowPinViewModel() }
        },
    )

    fun feedModel(page: Int): BaseFeedViewModel = when (page) {
        0 -> models[FollowRecommendViewModel::class]
        1 -> models[FollowViewModel::class]
        2 -> models[FollowPinViewModel::class]
        else -> error("未知关注分页")
    }

    var activity by mutableStateOf<FollowingUserActivity?>(null)
        private set

    fun selectActor(actor: RecentMomentsViewModel.Actor?) {
        if (actor?.id == activity?.model?.person?.id) return
        activity?.close()
        activity = actor?.let(::FollowingUserActivity)
    }

    override fun onCleared() {
        selectActor(null)
        viewModelStore.clear()
    }
}

internal class FollowingUserActivity(
    actor: RecentMomentsViewModel.Actor,
) : AutoCloseable {
    private val owner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }
    val model = ViewModelProvider.create(
        owner,
        viewModelFactory {
            initializer { PeopleActivitiesViewModel(Person(actor.id, actor.urlToken, actor.name)) }
        },
    )[PeopleActivitiesViewModel::class]
    val listState = LazyListState()
    var pausedRequest by mutableStateOf<Job?>(null)
        private set

    override fun close() {
        owner.viewModelStore.clear()
        pausedRequest = null
    }

    /** 离屏时中止当前分页，不丢弃已加载内容和游标。 */
    fun pauseLoading() {
        val request = model.viewModelScope.coroutineContext.job.children
            .firstOrNull { it.isActive } ?: return
        pausedRequest = request
        request.cancel()
    }

    suspend fun resumeLoading(environment: PaginationEnvironment) {
        val request = pausedRequest ?: return
        request.join()
        if (model.errorMessage == null) model.loadMore(environment)
        pausedRequest = null
    }
}

const val FOLLOW_SCREEN_TAB_ROW_TAG = "follow_screen_tab_row"
const val FOLLOW_SCREEN_PAGER_TAG = "follow_screen_pager"
const val FOLLOWING_USERS_ROW_TAG = "following_users_row"
const val FOLLOW_RECOMMEND_LIST_TAG = "follow_recommend_list"
const val FOLLOW_RECOMMEND_REFRESH_BUTTON_TAG = "follow_recommend_refresh_button"
const val FOLLOW_DYNAMIC_LIST_TAG = "follow_dynamic_list"
const val FOLLOW_DYNAMIC_REFRESH_BUTTON_TAG = "follow_dynamic_refresh_button"
const val FOLLOW_PINS_LIST_TAG = "follow_pins_list"

/** 预加载的内层页面仅在外层关注页可见时接收翻页输入。 */
internal fun isFollowPageTurnTargetActive(
    followScreenActive: Boolean,
    selectedPage: Int,
    page: Int,
): Boolean = followScreenActive && selectedPage == page

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FollowScreen(
    scrollToTopTrigger: Int = 0,
    innerPadding: PaddingValues,
    parentPagerState: PagerState,
    isActive: Boolean = true,
) {
    val viewModel = viewModel(viewModelStoreOwner = rememberVisitViewModelStoreOwner()) { FollowScreenData() }
    val accountState = viewModel { FollowAccountState() }
    val titles = listOf(FeedStrings.followRecommended, FeedStrings.followActivity, FeedStrings.followPins)
    val pagerState = rememberPagerState(
        initialPage = viewModel.selectedTabIndex,
        pageCount = { titles.size },
    )
    val coroutineScope = rememberCoroutineScope()
    val skin = LocalAppSkinTokens.current
    val background = if (settingSkinIsMiuix()) skin.surface else MaterialTheme.colorScheme.background
    val overlayPadding = LocalReadingPlayerOverlayPadding.current

    LaunchedEffect(pagerState.currentPage) {
        viewModel.selectedTabIndex = pagerState.currentPage
    }

    AppScaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = background,
        topBar = {
            FollowTabRow(
                pagerState = pagerState,
                selectedTabIndex = pagerState.currentPage,
                onTabSelected = { index ->
                    viewModel.selectedTabIndex = index
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(index)
                    }
                },
                modifier = Modifier.fillMaxWidth().background(background).statusBarsPadding(),
            )
        },
    ) { scaffoldPadding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .padding(top = scaffoldPadding.calculateTopPadding())
                .fillMaxSize()
                .nestedScroll(
                    rememberNestedHorizontalPagerConnection(
                        parentState = parentPagerState,
                        childState = pagerState,
                    ),
                ).testTag(FOLLOW_SCREEN_PAGER_TAG),
            pageNestedScrollConnection = NoOpPagerNestedScrollConnection,
            overscrollEffect = null,
        ) { page ->
            val contentPadding = PaddingValues(
                top = AppDimens.Space8,
                bottom = maxOf(
                    innerPadding.calculateBottomPadding(),
                    scaffoldPadding.calculateBottomPadding(),
                ) + overlayPadding + AppDimens.Space8,
            )
            RefreshShortcutScope(active = { isActive && !pagerState.isScrollInProgress && pagerState.currentPage == page }) {
                FollowFeedScreen(
                    page = page,
                    accountState = accountState,
                    listState = viewModel.listStates[page],
                    followingUsersListState = viewModel.followingUsersListState,
                    scrollToTopTrigger = scrollToTopTrigger,
                    isActive = isFollowPageTurnTargetActive(isActive, pagerState.currentPage, page),
                    contentPadding = contentPadding,
                )
            }
        }
    }
}

@Composable
private fun FollowTabRow(
    pagerState: PagerState,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val titles = listOf(FeedStrings.followRecommended, FeedStrings.followActivity, FeedStrings.followPins)
    val tabs: @Composable () -> Unit = {
        titles.forEachIndexed { index, title ->
            Tab(
                modifier = Modifier.testTag("follow_screen_tab_$index"),
                selected = selectedTabIndex == index,
                onClick = { onTabSelected(index) },
                text = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                },
            )
        }
    }

    if (!settingSkinIsMiuix()) {
        BoxWithConstraints(modifier) {
            val tabWidth = maxWidth / titles.size
            PrimaryTabRow(
                selectedTabIndex = selectedTabIndex,
                modifier = Modifier.testTag(FOLLOW_SCREEN_TAB_ROW_TAG),
                indicator = {
                    val page = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                        .coerceIn(0f, (titles.size - 1).toFloat())
                    TabRowDefaults.PrimaryIndicator(
                        modifier = Modifier
                            .offset(x = tabWidth * page)
                            .width(tabWidth),
                    )
                },
            ) {
                tabs()
            }
        }
        return
    }

    AppTabRow(
        titles = titles,
        selectedIndex = selectedTabIndex,
        onSelect = onTabSelected,
        modifier = modifier.testTag(FOLLOW_SCREEN_TAB_ROW_TAG),
        testTags = titles.indices.map { "follow_screen_tab_$it" },
    )
}

/** 头像列表先滚动；只有它剩余的横向位移不交给上层分页。 */
private object FollowingUsersHorizontalBoundary : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = Offset(available.x, 0f)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = Velocity(available.x, 0f)
}

@Composable
private fun FollowingUsersRow(
    model: RecentMomentsViewModel,
    environment: PaginationEnvironment,
    listState: LazyListState,
    person: Person?,
    isActive: Boolean,
    onSelectionChange: (RecentMomentsViewModel.Actor?) -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    val navigator = LocalNavigator.current
    val userMessages = rememberUserMessageSink()
    val selectedUser = person?.let { current -> model.users.firstOrNull { it.actor.id == current.id } }
    FeedItemSurface {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("following_users_status"),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (person != null) {
                AppBackButton(
                    onClick = { onSelectionChange(null) },
                    modifier = Modifier.testTag("following_user_activity_back"),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppDimens.ContentMetadataSpacing)) {
                Text(
                    person?.name ?: FeedStrings.recentActivity,
                    style = skin.footnote1,
                    color = skin.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    when {
                        person != null -> FeedStrings.openProfileFromSelectedAvatar
                        model.users.isNotEmpty() -> FeedStrings.followedPeopleActivity(model.users.size)
                        model.isLoading -> FeedStrings.loadingActivity
                        model.errorMessage != null -> FeedStrings.activityUnavailable
                        else -> FeedStrings.noRecentActivity
                    },
                    style = skin.footnote2,
                    color = skin.onSurfaceVariantSummary,
                )
            }
            if (person != null) {
                if (selectedUser != null) {
                    val actorId = selectedUser.actor.id
                    AppTextButton(
                        text = if (selectedUser.isSpecialFollow) FeedStrings.cancelSpecialFollow else FeedStrings.specialFollow,
                        onClick = {
                            model.toggleSpecialFollow(environment, actorId) {
                                userMessages.showMessage(FeedStrings.specialFollowUpdateFailed, UserMessageDuration.Short)
                            }
                        },
                        enabled = isActive && !model.isUpdatingSpecialFollow(actorId),
                        modifier = Modifier.testTag("following_user_special_follow"),
                    )
                }
            } else if (model.isLoading) {
                AppSpinner(size = AppDimens.InlineSpinnerSize)
            } else {
                AppTextButton(
                    text = if (model.errorMessage != null) FeedStrings.retry else FeedStrings.refresh,
                    onClick = { model.load(environment) },
                    modifier = Modifier.testTag("following_users_retry"),
                )
            }
        }
        model.errorMessage?.let { error ->
            Row(
                modifier = Modifier.padding(vertical = AppDimens.Space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(error, style = skin.footnote2, color = skin.error, modifier = Modifier.weight(1f))
                if (person != null) {
                    AppTextButton(
                        text = FeedStrings.retry,
                        onClick = { model.load(environment) },
                        modifier = Modifier.testTag("following_users_retry"),
                    )
                }
            }
        }
        if (model.users.isNotEmpty()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val (specialUsers, regularUsers) = model.users.partition { it.isSpecialFollow }
                val itemWidth = (maxWidth / 4).coerceIn(AppDimens.Space80, AppDimens.Space120)
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(FOLLOWING_USERS_ROW_TAG)
                        .nestedScroll(FollowingUsersHorizontalBoundary),
                    state = listState,
                    contentPadding = PaddingValues(top = AppDimens.Space8),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12),
                ) {
                    listOf(specialUsers, regularUsers).forEachIndexed { index, group ->
                        if (index == 1 && specialUsers.isNotEmpty() && group.isNotEmpty()) {
                            item(key = "special_follow_divider") {
                                VerticalDivider(
                                    modifier = Modifier.padding(top = AppDimens.Space4).height(AppDimens.Space56).testTag("following_users_special_follow_divider"),
                                    thickness = AppDimens.DividerThickness,
                                    color = skin.outline,
                                )
                            }
                        }
                        items(group, key = { it.actor.id }) { user ->
                            val isSelected = user.actor.id == person?.id
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(itemWidth)
                                    .testTag("following_users_item_${user.actor.id}")
                                    .semantics {
                                        selected = isSelected
                                        val readStatus = if (user.unreadCount > 0) FeedStrings.unreadActivity(user.unreadCount) else FeedStrings.activityRead
                                        stateDescription = if (user.isSpecialFollow) FeedStrings.priorityActivityState(readStatus) else readStatus
                                    }.contentClickable(enabled = isActive, onClickLabel = FeedStrings.viewProfile.takeIf { isSelected }) {
                                        val actor = user.actor
                                        if (isSelected) {
                                            navigator.onNavigate(Person(actor.id, actor.urlToken, actor.name))
                                        } else {
                                            onSelectionChange(actor)
                                            model.markRead(environment, actor.id)
                                        }
                                    }.background(if (isSelected) skin.secondaryVariant else Color.Transparent)
                                    .padding(vertical = AppDimens.Space4),
                            ) {
                                BadgedBox(badge = { if (user.unreadCount > 0) AppBadge() }) {
                                    AsyncImage(
                                        model = user.actor.avatarUrl,
                                        contentDescription = null,
                                        modifier = Modifier.size(AppDimens.Space56).clip(CircleShape),
                                    )
                                }
                                Spacer(Modifier.height(AppDimens.Space8))
                                Text(
                                    text = user.actor.name,
                                    style = skin.footnote2,
                                    color = if (isSelected) skin.onSecondaryVariant else skin.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FollowFeedScreen(
    page: Int,
    accountState: FollowAccountState,
    listState: LazyListState,
    followingUsersListState: LazyListState,
    scrollToTopTrigger: Int,
    isActive: Boolean,
    contentPadding: PaddingValues,
) {
    val recommendation = page == 0
    val activity = if (recommendation) accountState.activity else null
    val viewModel = accountState.feedModel(page)
    val readingQueueSourceId = when (page) {
        0 -> "follow:recommend"
        1 -> "follow:dynamic"
        else -> "follow:pins"
    }
    val listTag = when (page) {
        0 -> FOLLOW_RECOMMEND_LIST_TAG
        1 -> FOLLOW_DYNAMIC_LIST_TAG
        else -> FOLLOW_PINS_LIST_TAG
    }
    val itemTagPrefix = when (page) {
        0 -> "follow_recommend_item_"
        1 -> "follow_dynamic_item_"
        else -> "follow_pins_item_"
    }
    if (isActive && activity == null) {
        RegisterReadingQueueSource(
            sourceId = readingQueueSourceId,
            items = viewModel.displayItems,
        )
    }
    val environment = rememberPageEnvironment(allowGuestAccess = viewModel.allowGuestAccess)
    val userMessages = rememberUserMessageSink()
    val visibleListState = activity?.listState ?: listState
    var cachedScrollToTopTrigger by remember { mutableIntStateOf(scrollToTopTrigger) }

    LaunchedEffect(scrollToTopTrigger, isActive, activity) {
        val action = topLevelReselectAction(
            triggerDelta = scrollToTopTrigger - cachedScrollToTopTrigger,
            isAtTop = visibleListState.firstVisibleItemIndex == 0 && visibleListState.firstVisibleItemScrollOffset == 0,
        )
        cachedScrollToTopTrigger = scrollToTopTrigger
        if (isActive) {
            when (action) {
                TopLevelReselectAction.Refresh -> (activity?.model ?: viewModel).refresh(environment)
                TopLevelReselectAction.ScrollToTop -> visibleListState.animateScrollToItem(0)
                null -> {}
            }
        }
    }

    LaunchedEffect(viewModel, isActive, activity == null) {
        if (isActive && activity == null && viewModel.completedPageCount == 0 && !viewModel.isLoading && viewModel.errorMessage == null) {
            viewModel.refresh(environment)
        }
    }

    LaunchedEffect(viewModel.errorText) {
        if (activity == null) {
            viewModel.errorMessage?.let {
                userMessages.showMessage(it, UserMessageDuration.Long)
            }
        }
    }

    var feedAuthorBlockRequest by remember(accountState) { mutableStateOf<FeedAuthorBlockRequest?>(null) }
    val pageTurnTarget = rememberPageTurnTarget(
        listState = visibleListState,
        enabled = isActive && (activity != null || feedAuthorBlockRequest == null),
    )
    val usersRow = if (recommendation) {
        val model = viewModel<RecentMomentsViewModel>(viewModelStoreOwner = accountState) { RecentMomentsViewModel() }
        val refreshing = viewModel.isLoading
        LaunchedEffect(model, isActive, refreshing) {
            if (isActive && model.errorMessage == null && (refreshing || model.users.isEmpty())) model.load(environment)
        }
        val content: @Composable () -> Unit = {
            FollowingUsersRow(
                model = model,
                environment = environment,
                listState = followingUsersListState,
                person = activity?.model?.person,
                isActive = isActive,
                onSelectionChange = accountState::selectActor,
            )
        }
        content
    } else {
        null
    }

    if (activity != null) {
        val entryOnTop = rememberNavEntryOnTop()
        PlatformBackHandler(enabled = isActive && entryOnTop) { accountState.selectActor(null) }
        if (isActive) {
            DisposableEffect(activity) { onDispose { activity.pauseLoading() } }
            LaunchedEffect(activity) { activity.resumeLoading(environment) }
        }
        Column(
            Modifier.fillMaxSize().padding(
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding(),
            ),
        ) {
            usersRow?.invoke()
            key(activity) {
                PeopleActivityList(
                    model = activity.model,
                    environment = environment,
                    listState = activity.listState,
                    active = isActive && activity.pausedRequest == null,
                    modifier = Modifier
                        .fillMaxSize()
                        .pageTurnViewportWithGuide(pageTurnTarget, obscuredPadding = PaddingValues())
                        .testTag("following_user_activities_${activity.model.person.id}"),
                )
            }
        }
        return
    }

    Column {
        FeedPullToRefresh(
            viewModel,
            environment,
            padding = contentPadding,
            scrollState = listState,
        ) { listPadding ->
            PaginatedList(
                items = viewModel.displayItems,
                listState = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .pageTurnViewportWithGuide(pageTurnTarget)
                    .testTag(listTag),
                contentPadding = listPadding,
                topContent = {
                    if (usersRow != null) item { usersRow() }
                },
                onLoadMore = { if (page != 2 || isActive) viewModel.loadMore(environment) },
                isEnd = { viewModel.isEnd },
                isLoading = { viewModel.isLoading || (page == 2 && !isActive) },
                loadError = { viewModel.errorMessage },
                onRetry = { viewModel.retry(environment) },
            ) { item ->
                val activityTarget = if (page == 1 && !item.isFiltered) {
                    when (val target = item.feed?.target) {
                        is Feed.AnswerTarget, is Feed.ArticleTarget, is Feed.PinTarget, is Feed.VideoTarget -> target
                        else -> null
                    }
                } else {
                    null
                }
                FeedCard(
                    item = item,
                    readingQueueSourceId = readingQueueSourceId.takeIf { isActive },
                    modifier = Modifier.testTag("$itemTagPrefix${item.stableKey}"),
                    showSourceLabel = !recommendation,
                    detailsContent = activityTarget?.let { target -> { FollowActivityDetails(target) } },
                    menuItems = { dismissMenu ->
                        AppDropdownMenuItem(
                            text = { Text(FeedStrings.blockUser) },
                            onClick = {
                                dismissMenu()
                                viewModel.handleBlockUser(environment, userMessages, item) { authorInfo ->
                                    feedAuthorBlockRequest = FeedAuthorBlockRequest(
                                        FeedAuthorBlockType.CONTENT_AUTHOR,
                                        authorInfo.first,
                                        authorInfo.second,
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
                                text = { Text(FeedStrings.blockQuestionAuthor) },
                                onClick = {
                                    dismissMenu()
                                    viewModel.handleBlockQuestionAuthor(environment, userMessages, item) { authorInfo ->
                                        feedAuthorBlockRequest = FeedAuthorBlockRequest(
                                            FeedAuthorBlockType.QUESTION_AUTHOR,
                                            authorInfo.first,
                                            authorInfo.second,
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
                                text = { Text(FeedStrings.blockTopic(topic.name)) },
                                onClick = {
                                    dismissMenu()
                                    viewModel.handleBlockTopic(environment, userMessages, topic.id, topic.name)
                                },
                            )
                        }
                    },
                )
            }
        }

        FeedAuthorBlockConfirmDialog(
            request = feedAuthorBlockRequest,
            viewModel = viewModel,
            onDismiss = { feedAuthorBlockRequest = null },
            onConfirm = {
                viewModel.refresh(environment)
                feedAuthorBlockRequest = null
            },
        )
    }
}

@Composable
private fun FollowActivityDetails(target: Feed.Target) {
    val skin = LocalAppSkinTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space4)) {
        Text(target.description(), style = skin.footnote2, color = skin.onSurfaceVariantSummary)
        // 强制默认为零的字段无法区分未下发；不把缺失值画成真实计数。
        when (target) {
            is Feed.AnswerTarget -> ActivityStatsRow(target.voteupCount.takeIf { it >= 0 }, target.favoriteCount.takeIf { it > 0 }, target.commentCount.takeIf { it >= 0 })
            is Feed.ArticleTarget -> ActivityStatsRow(target.voteupCount.takeIf { it > 0 }, target.favoriteCount.takeIf { it > 0 }, target.commentCount.takeIf { it > 0 })
            is Feed.PinTarget -> ActivityStatsRow(target.likeCount.takeIf { it > 0 }, target.favoriteCount.takeIf { it > 0 }, target.commentCount.takeIf { it > 0 })
            is Feed.VideoTarget -> ActivityStatsRow(target.voteCount.takeIf { it >= 0 }, null, target.commentCount.takeIf { it >= 0 })
            is Feed.QuestionTarget -> Unit
        }
    }
}
