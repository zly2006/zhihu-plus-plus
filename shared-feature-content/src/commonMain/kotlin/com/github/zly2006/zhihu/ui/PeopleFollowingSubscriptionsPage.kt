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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppPullToRefreshBox
import com.github.zly2006.zhihu.ui.components.AppTabRow
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment

private val PEOPLE_SCREEN_SUBSCRIPTION_TITLES: List<String>
    get() = listOf(
        ContentStrings.subscribedColumns,
        ContentStrings.followedTopics,
        ContentStrings.followedQuestions,
        ContentStrings.followedCollections,
    )

@Composable
internal fun FollowingSubscriptionsPage(
    viewModel: PersonViewModel,
    paginationEnvironment: PaginationEnvironment,
    listState: LazyListState,
    active: Boolean,
    viewportModifier: Modifier,
    modifier: Modifier = Modifier,
) {
    var selectedPage by rememberSaveable { mutableIntStateOf(0) }

    val model = when (selectedPage) {
        0 -> viewModel.followingColumnsFeedModel
        1 -> viewModel.followingTopicsFeedModel
        2 -> viewModel.followingQuestionsFeedModel
        else -> viewModel.followingCollectionsFeedModel
    }
    LaunchedEffect(selectedPage) {
        if (model.allData.isEmpty() && !model.isEnd && model.errorMessage == null) {
            model.loadMore(paginationEnvironment)
        }
    }

    val titles = PEOPLE_SCREEN_SUBSCRIPTION_TITLES
    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        AppTabRow(
            titles = titles,
            selectedIndex = selectedPage,
            onSelect = { selectedPage = it },
            modifier = Modifier
                .testTag(PEOPLE_SCREEN_SUBSCRIPTION_TABS_TAG)
                .padding(top = AppDimens.Space4),
            scrollable = true,
            secondary = true,
            testTags = titles.indices.map { "people_screen_subscription_tab_$it" },
        )

        AppPullToRefreshBox(
            isRefreshing = model.isRefreshingPage,
            refreshEnabled = active && !model.isLoading,
            onRefresh = { model.refresh(paginationEnvironment) },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = LocalReadingPlayerOverlayPadding.current),
            scrollState = listState,
        ) { listPadding ->
            when (selectedPage) {
                0 -> {
                    PaginatedList(
                        items = viewModel.followingColumnsFeedModel.allData,
                        listState = listState,
                        contentPadding = listPadding,
                        onLoadMore = { viewModel.followingColumnsFeedModel.loadMore(paginationEnvironment) },
                        isEnd = { viewModel.followingColumnsFeedModel.isEnd },
                        isLoading = { viewModel.followingColumnsFeedModel.isLoading },
                        loadError = { viewModel.followingColumnsFeedModel.errorMessage },
                        onRetry = { viewModel.followingColumnsFeedModel.retry(paginationEnvironment) },
                        modifier = viewportModifier.testTag(PEOPLE_SCREEN_SUBSCRIPTIONS_LIST_TAG),
                        key = { it.id },
                    ) { column ->
                        ColumnListItem(
                            column = column,
                            itemTag = "people_screen_column_item_${column.id}",
                        )
                    }
                }

                1 -> {
                    PaginatedList(
                        items = viewModel.followingTopicsFeedModel.allData,
                        listState = listState,
                        contentPadding = listPadding,
                        onLoadMore = { viewModel.followingTopicsFeedModel.loadMore(paginationEnvironment) },
                        isEnd = { viewModel.followingTopicsFeedModel.isEnd },
                        isLoading = { viewModel.followingTopicsFeedModel.isLoading },
                        loadError = { viewModel.followingTopicsFeedModel.errorMessage },
                        onRetry = { viewModel.followingTopicsFeedModel.retry(paginationEnvironment) },
                        modifier = viewportModifier.testTag(PEOPLE_SCREEN_SUBSCRIPTIONS_LIST_TAG),
                        key = { it.displayId },
                    ) { topic ->
                        FollowedTopicListItem(topic)
                    }
                }

                2 -> {
                    PaginatedList(
                        items = viewModel.followingQuestionsFeedModel.allData,
                        listState = listState,
                        contentPadding = listPadding,
                        onLoadMore = { viewModel.followingQuestionsFeedModel.loadMore(paginationEnvironment) },
                        isEnd = { viewModel.followingQuestionsFeedModel.isEnd },
                        isLoading = { viewModel.followingQuestionsFeedModel.isLoading },
                        loadError = { viewModel.followingQuestionsFeedModel.errorMessage },
                        onRetry = { viewModel.followingQuestionsFeedModel.retry(paginationEnvironment) },
                        modifier = viewportModifier.testTag(PEOPLE_SCREEN_SUBSCRIPTIONS_LIST_TAG),
                        key = { it.id },
                    ) { question ->
                        FollowedQuestionListItem(question)
                    }
                }

                3 -> {
                    PaginatedList(
                        items = viewModel.followingCollectionsFeedModel.allData,
                        listState = listState,
                        contentPadding = listPadding,
                        onLoadMore = { viewModel.followingCollectionsFeedModel.loadMore(paginationEnvironment) },
                        isEnd = { viewModel.followingCollectionsFeedModel.isEnd },
                        isLoading = { viewModel.followingCollectionsFeedModel.isLoading },
                        loadError = { viewModel.followingCollectionsFeedModel.errorMessage },
                        onRetry = { viewModel.followingCollectionsFeedModel.retry(paginationEnvironment) },
                        modifier = viewportModifier.testTag(PEOPLE_SCREEN_SUBSCRIPTIONS_LIST_TAG),
                        key = { it.id },
                    ) { collection ->
                        CollectionListItem(
                            collection = collection,
                            itemTag = "people_screen_collection_item_${collection.id}",
                        )
                    }
                }
            }
        }
    }
}
