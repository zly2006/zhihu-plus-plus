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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.github.zly2006.zhihu.i18n.FeedStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppDropdownMenu
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.viewmodel.feed.SearchSuggestItem
import kotlinx.serialization.Serializable

@Serializable
internal data class HotSearchItem(
    val query: String,
    val hotShow: String = "",
    val label: String = "",
)

@Composable
internal fun SearchScreenLandingContent(
    suggestItems: List<SearchSuggestItem>,
    showSearchHistory: Boolean,
    searchHistoryItems: List<String>,
    showHotSearch: Boolean,
    hotSearchItems: List<HotSearchItem>,
    suggestionScrollState: ScrollState,
    historyMoreMenuExpanded: Boolean,
    hotSearchMoreMenuExpanded: Boolean,
    historyHeader: @Composable (Boolean) -> Unit,
    isMemberSearch: Boolean,
    memberSearchName: String,
    onHotSearchMoreMenuExpandedChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onRefreshHotSearch: () -> Unit,
    onDisableHotSearch: () -> Unit,
) {
    if (suggestItems.isNotEmpty()) {
        SearchScreenSuggestions(
            suggestItems = suggestItems,
            onSelect = onSelect,
        )
    } else if (
        (showSearchHistory && searchHistoryItems.isNotEmpty()) || (showHotSearch && hotSearchItems.isNotEmpty())
    ) {
        SearchScreenHistoryAndHotSearch(
            showSearchHistory = showSearchHistory,
            searchHistoryItems = searchHistoryItems,
            showHotSearch = showHotSearch,
            hotSearchItems = hotSearchItems,
            suggestionScrollState = suggestionScrollState,
            historyMoreMenuExpanded = historyMoreMenuExpanded,
            hotSearchMoreMenuExpanded = hotSearchMoreMenuExpanded,
            historyHeader = historyHeader,
            onHotSearchMoreMenuExpandedChange = onHotSearchMoreMenuExpandedChange,
            onSelect = onSelect,
            onRefreshHotSearch = onRefreshHotSearch,
            onDisableHotSearch = onDisableHotSearch,
        )
    } else {
        val skin = LocalAppSkinTokens.current
        Column(Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageHorizontalPadding)) {
            if (showSearchHistory) historyHeader(false)
            Text(
                text = when {
                    isMemberSearch -> FeedStrings.enterMemberQuery(memberSearchName)
                    showSearchHistory -> FeedStrings.noSearchHistory
                    else -> FeedStrings.enterQuery
                },
                modifier = Modifier.padding(horizontal = AppDimens.Space4, vertical = AppDimens.Space12),
                color = skin.onSurfaceVariantSummary,
                style = skin.body2,
            )
        }
    }
}

@Composable
internal fun SearchScreenHistoryHeader(
    showClearAction: Boolean,
    historyMoreMenuExpanded: Boolean,
    onHistoryMoreMenuExpandedChange: (Boolean) -> Unit,
    showClearHistoryConfirm: Boolean,
    onShowClearHistoryConfirmChange: (Boolean) -> Unit,
    historyCount: Int,
    onConfirmClearHistory: () -> Unit,
    onDisableHistory: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SearchSectionTitle(
            text = FeedStrings.searchHistory,
            modifier = Modifier.weight(1f),
        )
        SearchMoreMenu(
            expanded = historyMoreMenuExpanded,
            onExpand = { onHistoryMoreMenuExpandedChange(true) },
            onDismissRequest = { onHistoryMoreMenuExpandedChange(false) },
            modifier = Modifier.testTag("search_history_more_button"),
            menuModifier = Modifier.testTag("search_history_more_menu"),
        ) {
            if (showClearAction) {
                AppDropdownMenuItem(
                    text = { Text(FeedStrings.clearSearchHistory) },
                    onClick = {
                        onHistoryMoreMenuExpandedChange(false)
                        onShowClearHistoryConfirmChange(true)
                    },
                )
            }
            AppDropdownMenuItem(
                text = { Text(FeedStrings.disableSearchHistory) },
                onClick = {
                    onHistoryMoreMenuExpandedChange(false)
                    onDisableHistory()
                },
            )
        }
    }
    if (showClearHistoryConfirm) {
        AppDialog(
            title = FeedStrings.clearHistoryCount(historyCount),
            summary = FeedStrings.historyCannotRestore,
            confirmText = FeedStrings.clearHistory,
            onConfirm = {
                onShowClearHistoryConfirmChange(false)
                onConfirmClearHistory()
            },
            dismissText = FeedStrings.cancel,
            onDismissRequest = { onShowClearHistoryConfirmChange(false) },
            destructive = true,
        )
    }
}

@Composable
private fun SearchScreenHistoryAndHotSearch(
    showSearchHistory: Boolean,
    searchHistoryItems: List<String>,
    showHotSearch: Boolean,
    hotSearchItems: List<HotSearchItem>,
    suggestionScrollState: ScrollState,
    historyMoreMenuExpanded: Boolean,
    hotSearchMoreMenuExpanded: Boolean,
    historyHeader: @Composable (Boolean) -> Unit,
    onHotSearchMoreMenuExpandedChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onRefreshHotSearch: () -> Unit,
    onDisableHotSearch: () -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    val shouldShowHistory = showSearchHistory && searchHistoryItems.isNotEmpty()
    val shouldShowHotSearch = showHotSearch && hotSearchItems.isNotEmpty()
    val pageTurnTarget = rememberPageTurnTarget(
        scrollState = suggestionScrollState,
        enabled = !historyMoreMenuExpanded && !hotSearchMoreMenuExpanded,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pageTurnViewportWithGuide(pageTurnTarget)
            .verticalScroll(suggestionScrollState)
            .padding(horizontal = AppDimens.PageHorizontalPadding)
            .padding(bottom = AppDimens.Space8)
            .testTag("search_hot_list"),
    ) {
        if (shouldShowHistory) {
            historyHeader(true)
            searchHistoryItems.forEach { query ->
                SearchQueryRow(
                    query = query,
                    onClick = { onSelect(query) },
                    leading = {
                        AppIcon(
                            Icons.Default.History,
                            contentDescription = null,
                            tint = skin.onSurfaceVariantActions,
                            modifier = Modifier.size(AppDimens.IconSizeCompact),
                        )
                    },
                )
            }
            if (shouldShowHotSearch) {
                Spacer(Modifier.height(AppDimens.Space8))
            }
        }

        if (shouldShowHotSearch) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SearchSectionTitle(
                    text = FeedStrings.trendingSearches,
                    modifier = Modifier.weight(1f),
                )
                AppIconButton(
                    onClick = onRefreshHotSearch,
                    modifier = Modifier
                        .size(AppDimens.TouchTarget)
                        .testTag("search_hot_refresh_button"),
                    colors = IconButtonDefaults.iconButtonColors(contentColor = skin.onSurfaceVariantSummary),
                ) {
                    AppIcon(Icons.Default.Refresh, contentDescription = FeedStrings.refreshTrending, modifier = Modifier.size(AppDimens.IconSizeCompact))
                }
                SearchMoreMenu(
                    expanded = hotSearchMoreMenuExpanded,
                    onExpand = { onHotSearchMoreMenuExpandedChange(true) },
                    onDismissRequest = { onHotSearchMoreMenuExpandedChange(false) },
                    modifier = Modifier.testTag("search_hot_more_button"),
                    menuModifier = Modifier.testTag("search_hot_more_menu"),
                ) {
                    AppDropdownMenuItem(
                        text = { Text(FeedStrings.hideTrending) },
                        onClick = {
                            onHotSearchMoreMenuExpandedChange(false)
                            onDisableHotSearch()
                        },
                    )
                }
            }
            hotSearchItems.forEachIndexed { index, item ->
                SearchQueryRow(
                    query = item.query,
                    onClick = { onSelect(item.query) },
                    leading = {
                        Text(
                            "${index + 1}",
                            style = skin.footnote1,
                            color = if (index < 3) skin.primary else skin.onSurfaceVariantSummary,
                            maxLines = 1,
                        )
                    },
                ) {
                    if (item.hotShow.isNotEmpty()) {
                        Text(item.hotShow, style = skin.footnote2, color = skin.onSurfaceVariantSummary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSectionTitle(text: String, modifier: Modifier) {
    val skin = LocalAppSkinTokens.current
    Text(
        text = text,
        modifier = modifier.padding(start = AppDimens.Space4).semantics { heading() },
        style = skin.title4,
        color = skin.onSurface,
    )
}

@Composable
private fun SearchMoreMenu(
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier,
    menuModifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box {
        AppIconButton(
            onClick = onExpand,
            modifier = modifier.size(AppDimens.TouchTarget),
            colors = IconButtonDefaults.iconButtonColors(contentColor = LocalAppSkinTokens.current.onSurfaceVariantSummary),
        ) {
            AppIcon(Icons.Default.MoreVert, FeedStrings.moreActions, Modifier.size(AppDimens.IconSizeCompact))
        }
        AppDropdownMenu(expanded, onDismissRequest, menuModifier, content = content)
    }
}
