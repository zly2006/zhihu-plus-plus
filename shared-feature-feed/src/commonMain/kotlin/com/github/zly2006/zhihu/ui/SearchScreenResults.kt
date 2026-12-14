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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.officialBadge
import com.github.zly2006.zhihu.i18n.FeedStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppEmptyState
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.AuthorBadge
import com.github.zly2006.zhihu.ui.components.ContentSkeleton
import com.github.zly2006.zhihu.ui.components.FeedAuthorBlockRequest
import com.github.zly2006.zhihu.ui.components.FeedCard
import com.github.zly2006.zhihu.ui.components.FeedItemSurface
import com.github.zly2006.zhihu.ui.components.FeedPullToRefresh
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.SkeletonLayout
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.parseEmphasizedHtmlText
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.feed.SearchEntity
import com.github.zly2006.zhihu.viewmodel.feed.SearchFilters
import com.github.zly2006.zhihu.viewmodel.feed.SearchTab
import com.github.zly2006.zhihu.viewmodel.feed.SearchViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun SearchScreenGeneralResults(
    viewModel: SearchViewModel,
    paginationEnvironment: PaginationEnvironment,
    generalListState: LazyListState,
    filterDraft: SearchFilters?,
    feedAuthorBlockRequest: FeedAuthorBlockRequest?,
    memberSearchName: String?,
    readingQueueSourceId: String,
    onFilterClick: () -> Unit,
    onBlockUser: (SearchEntity.Content, () -> Unit) -> Unit,
    onNavigatePerson: (DataHolder.People) -> Unit,
) {
    val pageTurnTarget = rememberPageTurnTarget(
        listState = generalListState,
        enabled = filterDraft == null && feedAuthorBlockRequest == null,
    )
    FeedPullToRefresh(
        viewModel,
        paginationEnvironment,
        padding = PaddingValues(bottom = LocalReadingPlayerOverlayPadding.current),
        scrollState = generalListState,
    ) { contentPadding ->
        PaginatedList(
            items = viewModel.entities,
            listState = generalListState,
            onLoadMore = { viewModel.loadMore(paginationEnvironment) },
            initialLoadingContent = { ContentSkeleton(SkeletonLayout.Feed) },
            modifier = Modifier
                .fillMaxSize()
                .pageTurnViewportWithGuide(pageTurnTarget)
                .testTag("search_general_results"),
            topContent = {
                item(key = "search_filters") {
                    SearchFilterEntry(viewModel.filters, onFilterClick)
                    if (memberSearchName != null) {
                        val skin = LocalAppSkinTokens.current
                        Text(
                            text = FeedStrings.resultsByMember(memberSearchName),
                            color = skin.onSurfaceVariantSummary,
                            style = skin.body2,
                            modifier = Modifier.padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space8),
                        )
                    }
                }
            },
            isEnd = { viewModel.isEnd },
            isLoading = { viewModel.isLoading },
            loadError = { viewModel.errorMessage },
            onRetry = { viewModel.retry(paginationEnvironment) },
            contentPadding = contentPadding,
            key = SearchEntity::id,
        ) { result ->
            when (result) {
                is SearchEntity.Content -> {
                    FeedCard(
                        item = result.item,
                        modifier = Modifier.testTag("search_general_content_${result.id}"),
                        readingQueueSourceId = readingQueueSourceId,
                        menuItems = { dismissMenu ->
                            AppDropdownMenuItem(
                                text = { Text(FeedStrings.blockUser) },
                                onClick = { onBlockUser(result, dismissMenu) },
                            )
                        },
                    )
                }

                is SearchEntity.Person -> {
                    PersonSearchResultRow(result.person) { onNavigatePerson(result.person) }
                }

                is SearchEntity.Topic -> {}
            }
        }
    }
}

@Composable
internal fun SearchScreenEntityResults(
    viewModel: SearchViewModel,
    paginationEnvironment: PaginationEnvironment,
    topicListState: LazyListState,
    peopleListState: LazyListState,
    coroutineScope: CoroutineScope,
    onNavigateTopic: (SearchEntity.Topic) -> Unit,
    onNavigatePerson: (DataHolder.People) -> Unit,
    onFollowFailure: (Throwable) -> Unit,
) {
    val resultListState = if (viewModel.searchTab == SearchTab.Topic) topicListState else peopleListState
    val pageTurnTarget = rememberPageTurnTarget(resultListState, enabled = true)
    FeedPullToRefresh(
        viewModel,
        paginationEnvironment,
        padding = PaddingValues(bottom = LocalReadingPlayerOverlayPadding.current),
        scrollState = resultListState,
    ) { contentPadding ->
        PaginatedList(
            items = viewModel.entities,
            listState = resultListState,
            key = SearchEntity::id,
            onLoadMore = { viewModel.loadMore(paginationEnvironment) },
            isEnd = { viewModel.isEnd },
            isLoading = { viewModel.isLoading },
            initialLoadingContent = { ContentSkeleton(SkeletonLayout.Feed) },
            loadError = { viewModel.errorMessage },
            onRetry = { viewModel.retry(paginationEnvironment) },
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize().pageTurnViewportWithGuide(pageTurnTarget),
        ) { result ->
            when (result) {
                is SearchEntity.Topic -> {
                    val topic = result.topic
                    FeedItemSurface(
                        onClick = { onNavigateTopic(result) },
                        modifier = Modifier.testTag("search_topic_result_${topic.id}"),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = topic.avatarUrl,
                                contentDescription = FeedStrings.topicAvatar(topic.name),
                                modifier = Modifier.size(AppDimens.TouchTarget).clip(CircleShape),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(topic.name, style = LocalAppSkinTokens.current.title4)
                                result.excerpt.takeIf(String::isNotBlank)?.let {
                                    Text(it, style = LocalAppSkinTokens.current.body2, color = LocalAppSkinTokens.current.onSurfaceVariantSummary)
                                }
                                Text(
                                    FeedStrings.topicStats(formatTopicCount(result.visitCount.toString()), formatTopicCount(result.discussCount.toString())),
                                    style = LocalAppSkinTokens.current.footnote2,
                                    color = LocalAppSkinTokens.current.onSurfaceVariantSummary,
                                )
                            }
                            AppTextButton(
                                text = if (result.isFollowing) FeedStrings.following else FeedStrings.follow,
                                onClick = {
                                    coroutineScope.launch {
                                        viewModel
                                            .setTopicFollowing(paginationEnvironment, topic.id, !result.isFollowing)
                                            .onFailure(onFollowFailure)
                                    }
                                },
                                modifier = Modifier.testTag("search_topic_follow_${topic.id}"),
                                enabled = topic.id !in viewModel.changingTopicIds,
                            )
                        }
                    }
                }

                is SearchEntity.Person -> {
                    PersonSearchResultRow(result.person) { onNavigatePerson(result.person) }
                }

                is SearchEntity.Content -> {}
            }
        }
    }
}

@Composable
internal fun SearchScreenEmptyResults(
    viewModel: SearchViewModel,
    paginationEnvironment: PaginationEnvironment,
    generalListState: LazyListState,
    onFilterClick: () -> Unit,
    onModifyKeyword: () -> Unit,
) {
    val searchTab = viewModel.searchTab
    val listState = if (searchTab == SearchTab.General) generalListState else rememberLazyListState()
    FeedPullToRefresh(
        viewModel,
        paginationEnvironment,
        padding = PaddingValues(bottom = LocalReadingPlayerOverlayPadding.current),
        scrollState = listState,
    ) { contentPadding ->
        // 空结果也保留滚动容器，短列表无需等到下一页才能触发原生下拉。
        LazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize().then(
                if (searchTab == SearchTab.General) Modifier.testTag("search_general_results") else Modifier,
            ),
        ) {
            if (searchTab == SearchTab.General) {
                item(key = "search_filters") {
                    SearchFilterEntry(viewModel.filters, onFilterClick)
                }
            }
            item(key = "search_empty") {
                AppEmptyState(
                    title = when (searchTab) {
                        SearchTab.General -> FeedStrings.noContentResults
                        SearchTab.People -> FeedStrings.noPeopleResults
                        SearchTab.Topic -> FeedStrings.noTopicResults
                    },
                    description = FeedStrings.searchAgainHint,
                    modifier = Modifier.fillParentMaxSize().testTag("search_results_empty"),
                    action = { AppTextButton(FeedStrings.editQuery, onModifyKeyword) },
                )
            }
        }
    }
}

@Composable
private fun PersonSearchResultRow(
    person: DataHolder.People,
    onClick: () -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    val name = parseEmphasizedHtmlText(person.name, MaterialTheme.colorScheme.primary)
    FeedItemSurface(
        onClick = onClick,
        modifier = Modifier.testTag("search_people_result_${person.id}"),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = person.avatarUrl,
                contentDescription = FeedStrings.authorAvatar(name.text),
                modifier = Modifier.size(AppDimens.TouchTarget).clip(CircleShape),
            )
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        style = skin.title4,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val badge = person.badgeV2.officialBadge()
                    if (badge?.isUsefulInList == true) {
                        Spacer(Modifier.width(AppDimens.Space4))
                        AuthorBadge(badge, compact = true)
                    }
                }
                person.headline.takeIf(String::isNotEmpty)?.let {
                    Text(it, style = skin.body2, color = skin.onSurfaceVariantSummary)
                }
                Text(
                    FeedStrings.personStats(person.followerCount.toString(), person.answerCount.toString()),
                    style = skin.footnote2,
                    color = skin.onSurfaceVariantSummary,
                )
            }
        }
    }
}
