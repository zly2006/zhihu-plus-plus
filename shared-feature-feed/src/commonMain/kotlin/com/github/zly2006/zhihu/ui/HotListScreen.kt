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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.data.HotListFeed
import com.github.zly2006.zhihu.i18n.FeedStrings
import com.github.zly2006.zhihu.platform.UserMessageDuration
import com.github.zly2006.zhihu.reading.RegisterReadingQueueSource
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppPageHeader
import com.github.zly2006.zhihu.ui.components.ContentSkeleton
import com.github.zly2006.zhihu.ui.components.FeedCard
import com.github.zly2006.zhihu.ui.components.FeedPullToRefresh
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.SkeletonLayout
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.viewmodel.feed.HotListViewModel

const val HOT_LIST_LIST_TAG = "hot_list_list"
const val HOT_LIST_REFRESH_BUTTON_TAG = "hot_list_refresh_button"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HotListScreen(
    innerPadding: PaddingValues = PaddingValues(0.dp),
    scrollToTopTrigger: Int = 0,
    isActive: Boolean = true,
) {
    val viewModel: HotListViewModel = viewModel { HotListViewModel() }
    val readingQueueSourceId = "hot-list:total"
    if (isActive) {
        RegisterReadingQueueSource(
            sourceId = readingQueueSourceId,
            items = viewModel.displayItems,
        )
    }
    val environment = rememberPageEnvironment(viewModel.allowGuestAccess)
    val userMessages = rememberUserMessageSink()
    val listState = rememberLazyListState()
    val pageTurnTarget = rememberPageTurnTarget(listState = listState, enabled = isActive)
    var cachedScrollToTopTrigger by remember { mutableIntStateOf(scrollToTopTrigger) }

    LaunchedEffect(viewModel) {
        if (viewModel.displayItems.isEmpty()) {
            viewModel.refresh(environment)
        }
    }

    LaunchedEffect(scrollToTopTrigger, isActive) {
        val action = topLevelReselectAction(
            triggerDelta = scrollToTopTrigger - cachedScrollToTopTrigger,
            isAtTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0,
        )
        if (isActive) {
            when (action) {
                TopLevelReselectAction.Refresh -> viewModel.refresh(environment)
                TopLevelReselectAction.ScrollToTop -> listState.animateScrollToItem(0)
                null -> {}
            }
        }
        cachedScrollToTopTrigger = scrollToTopTrigger
    }

    LaunchedEffect(viewModel.errorText) {
        viewModel.errorMessage?.let {
            userMessages.showMessage(it, UserMessageDuration.Long)
        }
    }

    val overlayPadding = LocalReadingPlayerOverlayPadding.current
    val skin = LocalAppSkinTokens.current
    val background = if (settingSkinIsMiuix()) skin.surface else MaterialTheme.colorScheme.background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background),
        contentAlignment = Alignment.TopCenter,
    ) {
        FeedPullToRefresh(
            viewModel,
            environment,
            refreshButtonTag = HOT_LIST_REFRESH_BUTTON_TAG,
            scrollState = listState,
            padding = PaddingValues(
                top = innerPadding.calculateTopPadding(),
                bottom = innerPadding.calculateBottomPadding() + overlayPadding,
            ),
        ) { contentPadding ->
            val ranks = viewModel.ranks
            PaginatedList(
                items = viewModel.displayItems,
                listState = listState,
                onLoadMore = { viewModel.loadMore(environment) },
                modifier = Modifier
                    .fillMaxSize()
                    .pageTurnViewportWithGuide(pageTurnTarget)
                    .testTag(HOT_LIST_LIST_TAG),
                contentPadding = PaddingValues(
                    top = contentPadding.calculateTopPadding(),
                    bottom = contentPadding.calculateBottomPadding() + AppDimens.Space8,
                ),
                isEnd = { viewModel.isEnd },
                isLoading = { viewModel.isLoading },
                initialLoadingContent = { ContentSkeleton(SkeletonLayout.Feed) },
                loadError = { viewModel.errorMessage },
                onRetry = { viewModel.retry(environment) },
                key = { it.stableKey },
                topContent = {
                    item("hot_list_header") {
                        AppPageHeader(
                            title = FeedStrings.trendingList,
                            subtitle = FeedStrings.trendingDescription,
                        )
                    }
                },
            ) { item ->
                val entry = item.feed as? HotListFeed
                val metadata: (@Composable () -> Unit)? = if (entry == null) {
                    null
                } else {
                    { HotListPosition(ranks[entry.id], entry.detailText) }
                }
                FeedCard(
                    item,
                    readingQueueSourceId = readingQueueSourceId.takeIf { isActive },
                    thumbnailUrl = entry?.children?.firstOrNull()?.thumbnail,
                    prominentMetadata = metadata,
                    showMoreMenu = false,
                )
            }
        }
    }
}

@Composable
private fun HotListPosition(rank: Int?, heat: String) {
    val skin = LocalAppSkinTokens.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rank != null) {
            val description = FeedStrings.trendingRank(rank)
            Text(
                text = "#$rank",
                style = skin.title3.copy(fontWeight = FontWeight.Bold),
                color = skin.onSurface,
                modifier = Modifier.testTag("hot_list_rank").clearAndSetSemantics { contentDescription = description },
            )
        }
        if (heat.isNotBlank()) {
            Text(
                text = heat,
                style = skin.footnote1,
                color = skin.onSurfaceVariantActions,
                modifier = Modifier.weight(1f, fill = false).testTag("hot_list_heat"),
            )
        }
    }
}
