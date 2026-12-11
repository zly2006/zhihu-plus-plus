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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.RefreshShortcutScope
import com.github.zly2006.zhihu.ui.state.AccountLaunchedEffect
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.ui.state.rememberVisitViewModelStoreOwner
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel as composeViewModel
import com.github.zly2006.zhihu.navigation.Search as SearchDestination

internal const val PEOPLE_ACTIVITY_PAGE = 0
internal const val PEOPLE_ANSWERS_PAGE = 1
internal const val PEOPLE_ARTICLES_PAGE = 2

/** jumpTo 的旧中文值是持久化导航协议，不随界面语言变化。 */
private val PEOPLE_SCREEN_NAVIGATION_TOKENS = listOf(
    "动态",
    "回答",
    "文章",
    "收藏",
    "提问",
    "想法",
    "专栏",
    "粉丝",
    "关注",
    "关注订阅",
)

internal val PEOPLE_SCREEN_TITLES: List<String>
    get() = listOf(
        ContentStrings.activity,
        ContentStrings.answers,
        ContentStrings.articles,
        ContentStrings.savedContent,
        ContentStrings.questionsAsked,
        ContentStrings.posts,
        ContentStrings.columns,
        ContentStrings.followers,
        ContentStrings.followingPeople,
        ContentStrings.subscriptions,
    )

internal fun peopleScreenInitialPage(person: Person): Int =
    PEOPLE_SCREEN_NAVIGATION_TOKENS.indexOf(person.jumpTo).coerceAtLeast(0)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(
    person: Person,
) {
    val navigator = LocalNavigator.current
    val userMessages = rememberUserMessageSink()
    val paginationEnvironment = rememberPageEnvironment(allowGuestAccess = false)
    val visit = composeViewModel(viewModelStoreOwner = rememberVisitViewModelStoreOwner()) { PersonVisitState() }
    val viewModel = composeViewModel { PersonViewModel(person, visit) }
    val coroutineScope = rememberAccountCoroutineScope()

    val pagerState = rememberPagerState(
        initialPage = peopleScreenInitialPage(person),
        pageCount = { PEOPLE_SCREEN_TITLES.size },
    )
    val readingQueueSourceId = when (pagerState.currentPage) {
        PEOPLE_ANSWERS_PAGE -> "people:${person.userTokenOrId}:answers:${viewModel.answersFeedModel.sortBy}"
        PEOPLE_ARTICLES_PAGE -> "people:${person.userTokenOrId}:articles:${viewModel.articlesFeedModel.sortBy}"
        5 -> "people:${person.userTokenOrId}:pins"
        else -> null
    }
    PeopleScreenRegisterReadingQueueSource(
        page = pagerState.currentPage,
        readingQueueSourceId = readingQueueSourceId,
        viewModel = viewModel,
    )

    AccountLaunchedEffect(viewModel) {
        if (!viewModel.hasLoadedProfile) viewModel.load(paginationEnvironment)
    }
    LaunchedEffect(viewModel, pagerState.currentPage) {
        try {
            viewModel.subFeedModels.getOrNull(pagerState.currentPage)?.let { feedModel ->
                if (feedModel !== viewModel.activitiesFeedModel && feedModel.allData.isEmpty() && !feedModel.isEnd && feedModel.errorMessage == null) {
                    feedModel.loadMore(paginationEnvironment)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            userMessages.showShortMessage(ContentStrings.pageLoadError(e.message))
        }
    }

    val listStates = remember { mutableMapOf<Int, LazyListState>() }
    val profileScrollState = rememberScrollState()
    val headerState = rememberTopAppBarState(initialHeightOffsetLimit = 0f)
    val headerScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(state = headerState)
    var showActionsMenu by rememberSaveable(person.userTokenOrId) { mutableStateOf(false) }
    var showBlockConfirm by remember(viewModel) { mutableStateOf(false) }
    val onSearch: (() -> Unit)? = if (
        viewModel.memberHashId.isNotBlank() && viewModel.memberHashId != Person.EMPTY_ID
    ) {
        {
            navigator.onNavigate(
                SearchDestination(
                    restrictedMemberHashId = viewModel.memberHashId,
                    restrictedMemberName = viewModel.name.takeIf(String::isNotBlank) ?: person.name,
                ),
            )
        }
    } else {
        null
    }

    AppScaffold(
        modifier = Modifier
            .testTag(PEOPLE_SCREEN_ROOT_TAG)
            .fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            PeopleScreenTopBar(
                viewModel = viewModel,
                pagerState = pagerState,
                headerState = headerState,
                profileScrollState = profileScrollState,
                onTitleDoubleClick = {
                    coroutineScope.launch {
                        listStates[pagerState.currentPage]?.scrollToItem(0)
                        profileScrollState.scrollTo(0)
                        headerState.heightOffset = 0f
                        headerState.contentOffset = 0f
                    }
                },
                onSearch = onSearch,
                showActionsMenu = showActionsMenu,
                onShowActionsMenuChange = { showActionsMenu = it },
                onRequestBlockConfirm = { showBlockConfirm = true },
                navigator = navigator,
                profileEnvironment = paginationEnvironment,
                coroutineScope = coroutineScope,
                userMessages = userMessages,
            )
        },
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .testTag(PEOPLE_SCREEN_PAGER_TAG),
            overscrollEffect = null,
        ) { page ->
            val listState = rememberLazyListState()
            DisposableEffect(page, listState) {
                listStates[page] = listState
                onDispose { if (listStates[page] === listState) listStates.remove(page) }
            }
            RefreshShortcutScope(active = { !pagerState.isScrollInProgress && pagerState.currentPage == page }) {
                PeopleScreenPage(
                    page = page,
                    pagerState = pagerState,
                    listState = listState,
                    viewModel = viewModel,
                    paginationEnvironment = paginationEnvironment,
                    readingQueueSourceId = readingQueueSourceId,
                    headerState = headerState,
                    headerScrollConnection = headerScroll.nestedScrollConnection,
                    navigator = navigator,
                )
            }
        }
    }
    PeopleScreenBlockConfirmDialog(
        viewModel = viewModel,
        paginationEnvironment = paginationEnvironment,
        coroutineScope = coroutineScope,
        userMessages = userMessages,
        showBlockConfirm = showBlockConfirm,
        onShowBlockConfirmChange = { showBlockConfirm = it },
    )
}

@Composable
private fun PeopleScreenBlockConfirmDialog(
    viewModel: PersonViewModel,
    paginationEnvironment: PaginationEnvironment,
    coroutineScope: CoroutineScope,
    userMessages: UserMessageSink,
    showBlockConfirm: Boolean,
    onShowBlockConfirmChange: (Boolean) -> Unit,
) {
    if (showBlockConfirm) {
        AppDialog(
            title = ContentStrings.blockUserConfirm(viewModel.name),
            summary = ContentStrings.blockUserHelp,
            confirmText = ContentStrings.blockUser,
            onConfirm = {
                onShowBlockConfirmChange(false)
                coroutineScope.launch {
                    try {
                        viewModel.toggleBlock(paginationEnvironment)
                        userMessages.showShortMessage(ContentStrings.userBlocked)
                    } catch (error: Exception) {
                        userMessages.showShortMessage(ContentStrings.operationError(error.message))
                    }
                }
            },
            dismissText = ContentStrings.cancel,
            onDismissRequest = { onShowBlockConfirmChange(false) },
            destructive = true,
        )
    }
}
