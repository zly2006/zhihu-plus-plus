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

package com.github.zly2006.zhihu.ui.subscreens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.WebPage
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppBadge
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppEmptyState
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppLoadStateContent
import com.github.zly2006.zhihu.ui.components.AppPageTitleBar
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTabRow
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.components.SettingsContent
import com.github.zly2006.zhihu.ui.components.appGroupedPageBackground
import com.github.zly2006.zhihu.ui.components.appPageTitleBarScroll
import com.github.zly2006.zhihu.ui.components.rememberAppPageTitleBarScrollState
import com.github.zly2006.zhihu.viewmodel.LoadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import zhihu.shared_feature_settings.generated.resources.Res

@Serializable
private data class CommunityCreditsSnapshot(
    val generatedAt: LocalDate,
    val pullRequests: List<CommunityCredit>,
    val issues: List<CommunityCredit>,
)

@Serializable
private data class CommunityCredit(
    val login: String,
    val count: Int,
    @Transient val rank: Int = 0,
)

private val githubLogin = Regex("[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*")

/** 同件数共享名次，下一个名次按实际位置计。 */
private fun List<CommunityCredit>.ranked(): List<CommunityCredit> {
    val seenLogins = mutableSetOf<String>()
    var rank = 0
    var previousCount = 0
    return sortedWith(compareByDescending<CommunityCredit> { it.count }.thenBy { it.login.lowercase() })
        .mapIndexed { index, entry ->
            require(entry.count > 0 && entry.login.length <= 39 && githubLogin.matches(entry.login))
            require(seenLogins.add(entry.login.lowercase()))
            if (entry.count != previousCount) {
                rank = index + 1
                previousCount = entry.count
            }
            entry.copy(rank = rank)
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommunityCreditsScreen() {
    val navigator = LocalNavigator.current
    val titleBarState = rememberAppPageTitleBarScrollState()
    val background = appGroupedPageBackground()
    val pullRequestsListState = rememberLazyListState()
    val issuesListState = rememberLazyListState()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var attempt by remember { mutableIntStateOf(0) }
    val snapshot by produceState<LoadState<CommunityCreditsSnapshot>>(LoadState.Loading, attempt) {
        value = LoadState.Loading
        value = try {
            val bytes = Res.readBytes("files/community-credits.json")
            withContext(Dispatchers.Default) {
                val data = Json.decodeFromString<CommunityCreditsSnapshot>(bytes.decodeToString(throwOnInvalidSequence = true))
                LoadState.Ready(data.copy(pullRequests = data.pullRequests.ranked(), issues = data.issues.ranked()))
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            LoadState.Failed(ReaderStrings.communityCreditsDataUnavailable)
        }
    }

    AppScaffold(
        modifier = Modifier.fillMaxSize().appPageTitleBarScroll(titleBarState),
        containerColor = background,
        topBar = {
            Column {
                AppPageTitleBar(
                    title = ReaderStrings.communityCredits,
                    onBack = navigator.onNavigateBack,
                    backTag = "community_credits_back_button",
                    scrollState = titleBarState,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                )
                SettingsContent(Modifier.background(background)) {
                    AppTabRow(
                        titles = listOf(ReaderStrings.communityCreditsPr, ReaderStrings.communityCreditsIssues),
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it },
                        modifier = Modifier.testTag("community_credits_tabs"),
                        scrollable = true,
                    )
                }
            }
        },
    ) { innerPadding ->
        AppLoadStateContent(
            state = snapshot,
            onRetry = { attempt++ },
            modifier = Modifier.padding(innerPadding),
            failedTitle = ReaderStrings.communityCreditsLoadFailed,
        ) { data ->
            val isPullRequests = selectedTab == 0
            val entries = if (isPullRequests) data.pullRequests else data.issues
            LazyColumn(
                state = if (isPullRequests) pullRequestsListState else issuesListState,
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(innerPadding)
                    .testTag("community_credits_list"),
                contentPadding = innerPadding,
            ) {
                item(key = "summary") {
                    SettingsContent {
                        val tokens = LocalAppSkinTokens.current
                        Column(
                            modifier = Modifier.padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space16),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                        ) {
                            Text(
                                text = ReaderStrings.communityCreditsDate(data.generatedAt.toString()),
                                style = tokens.footnote1,
                                color = tokens.onSurfaceVariantSummary,
                            )
                            Text(
                                text = ReaderStrings.communityCreditsScope,
                                style = tokens.body2,
                                color = tokens.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
                if (entries.isEmpty()) {
                    item(key = "empty") {
                        AppEmptyState(
                            title = ReaderStrings.communityCreditsEmpty,
                            description = ReaderStrings.communityCreditsEmptyDescription,
                        )
                    }
                }
                items(entries, key = { "user:${it.login.lowercase()}" }) { entry ->
                    CommunityCreditRow(entry) {
                        navigator.onNavigate(WebPage("https://github.com/${entry.login}"))
                    }
                }
            }
        }
    }
}

@Composable
private fun CommunityCreditRow(entry: CommunityCredit, onOpenProfile: () -> Unit) {
    val tokens = LocalAppSkinTokens.current
    val rankLabel = ReaderStrings.communityCreditsRank(entry.rank)
    SettingsContent {
        SettingItemGroup {
            SettingItem(
                title = { Text("@${entry.login}") },
                description = { Text(ReaderStrings.communityCreditsCount(entry.count)) },
                onClick = onOpenProfile,
                endAction = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (entry.rank <= 3) {
                            AppBadge(label = rankLabel)
                        } else {
                            Text(rankLabel, style = tokens.footnote1, color = tokens.onSurfaceVariantSummary)
                        }
                        AppIcon(
                            Icons.Default.ArrowOutward,
                            ReaderStrings.communityCreditsOpenProfile,
                            modifier = Modifier.size(AppDimens.SettingChevronSize),
                            tint = tokens.onSurfaceVariantActions,
                        )
                    }
                },
            )
        }
    }
}
