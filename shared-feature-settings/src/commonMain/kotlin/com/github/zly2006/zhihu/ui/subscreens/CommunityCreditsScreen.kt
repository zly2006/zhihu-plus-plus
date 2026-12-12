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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.WebPage
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppEmptyState
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppLoadStateContent
import com.github.zly2006.zhihu.ui.components.AppPageTitleBar
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTabRow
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

private fun intensityLevel(count: Int): Int = when {
    count >= 20 -> 4
    count >= 8 -> 3
    count >= 3 -> 2
    count >= 2 -> 1
    else -> 0
}

@Composable
private fun heatCellColor(level: Int): Color {
    val primary = MaterialTheme.colorScheme.primary
    return when (level) {
        4 -> primary
        3 -> primary.copy(alpha = 0.72f)
        2 -> primary.copy(alpha = 0.46f)
        1 -> primary.copy(alpha = 0.26f)
        else -> primary.copy(alpha = 0.13f)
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
    var selectedLogin by rememberSaveable { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val snapshot by produceState<LoadState<CommunityCreditsSnapshot>>(LoadState.Loading, attempt) {
        value = LoadState.Loading
        val bytes = try {
            Res.readBytes("files/community-credits.json")
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            value = LoadState.Failed { ReaderStrings.communityCreditsDataUnavailable }
            return@produceState
        }
        value = try {
            withContext(Dispatchers.Default) {
                val data = Json.decodeFromString<CommunityCreditsSnapshot>(bytes.decodeToString(throwOnInvalidSequence = true))
                LoadState.Ready(data.copy(pullRequests = data.pullRequests.ranked(), issues = data.issues.ranked()))
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // 同一份内置数据无法通过重复解码修复；只有读取失败时才提供重试。
            LoadState.Failed(retryable = false) { ReaderStrings.communityCreditsDataUnavailable }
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
                        onSelect = {
                            selectedTab = it
                            selectedLogin = null
                        },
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
            val otherMap = remember(data, isPullRequests) {
                val other = if (isPullRequests) data.issues else data.pullRequests
                other.associate { it.login.lowercase() to it.count }
            }
            val selectedEntry = remember(entries, selectedLogin) {
                val key = selectedLogin?.lowercase()
                entries.firstOrNull { it.login.lowercase() == key } ?: entries.firstOrNull()
            }
            val groups = remember(entries) {
                listOf(
                    "10+" to entries.filter { it.count >= 10 },
                    "2–9" to entries.filter { it.count in 2..9 },
                    "1" to entries.filter { it.count == 1 },
                ).filter { it.second.isNotEmpty() }
            }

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
                            modifier = Modifier.padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space12),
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
                } else {
                    item(key = "heatmap") {
                        ContributionHeatMatrixCard(
                            entries = entries,
                            selectedEntry = selectedEntry,
                            isPullRequests = isPullRequests,
                            otherCount = selectedEntry?.let { otherMap[it.login.lowercase()] },
                            onSelect = { selectedLogin = it.login },
                            onOpenProfile = { entry -> navigator.onNavigate(WebPage("https://github.com/${entry.login}")) },
                        )
                    }
                    groups.forEach { (label, groupEntries) ->
                        item(key = "group:$label") {
                            CreditsPillGroup(
                                label = label,
                                entries = groupEntries,
                                selectedLogin = selectedEntry?.login,
                                isPullRequests = isPullRequests,
                                onSelect = { clicked ->
                                    if (selectedEntry?.login.equals(clicked.login, ignoreCase = true)) {
                                        navigator.onNavigate(WebPage("https://github.com/${clicked.login}"))
                                    } else {
                                        selectedLogin = clicked.login
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContributionHeatMatrixCard(
    entries: List<CommunityCredit>,
    selectedEntry: CommunityCredit?,
    isPullRequests: Boolean,
    otherCount: Int?,
    onSelect: (CommunityCredit) -> Unit,
    onOpenProfile: (CommunityCredit) -> Unit,
) {
    val tokens = LocalAppSkinTokens.current
    val totalCount = remember(entries) { entries.sumOf { it.count } }
    val unit = if (isPullRequests) "PR" else "Issue"
    SettingsContent {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space6),
            shape = RoundedCornerShape(AppDimens.CardCornerRadius),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppDimens.Space16),
                verticalArrangement = Arrangement.spacedBy(AppDimens.Space12),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${entries.size} · $totalCount $unit",
                        style = tokens.footnote1,
                        fontWeight = FontWeight.Medium,
                        color = tokens.onSurfaceVariantSummary,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (level in 0..4) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(heatCellColor(level)),
                            )
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    entries.forEach { entry ->
                        val isSelected = selectedEntry?.login.equals(entry.login, ignoreCase = true)
                        val cellColor = heatCellColor(intensityLevel(entry.count))
                        Surface(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onSelect(entry) },
                            shape = RoundedCornerShape(4.dp),
                            color = cellColor,
                            border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.onSurface) else null,
                        ) {}
                    }
                }
                if (selectedEntry != null) {
                    val primaryStat = "${selectedEntry.count} $unit"
                    val secondaryStat = otherCount?.let { if (isPullRequests) " · $it Issue" else " · $it PR" }.orEmpty()
                    Surface(
                        onClick = { onOpenProfile(selectedEntry) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppDimens.Space12, vertical = AppDimens.Space10),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "@${selectedEntry.login}",
                                    style = tokens.body2,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${ReaderStrings.communityCreditsRank(selectedEntry.rank)} · $primaryStat$secondaryStat",
                                    style = tokens.footnote1,
                                    color = tokens.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            AppIcon(
                                Icons.Default.ArrowOutward,
                                ReaderStrings.communityCreditsOpenProfile,
                                modifier = Modifier.size(AppDimens.SettingChevronSize),
                                tint = tokens.onSurfaceVariantActions,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreditsPillGroup(
    label: String,
    entries: List<CommunityCredit>,
    selectedLogin: String?,
    isPullRequests: Boolean,
    onSelect: (CommunityCredit) -> Unit,
) {
    val tokens = LocalAppSkinTokens.current
    val unit = if (isPullRequests) "PR" else "Issue"
    SettingsContent {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space8),
            verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        ) {
            Text(
                text = "$label $unit",
                style = tokens.footnote1,
                fontWeight = FontWeight.Medium,
                color = tokens.onSurfaceVariantSummary,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
            ) {
                entries.forEach { entry ->
                    val isSelected = selectedLogin.equals(entry.login, ignoreCase = true)
                    val level = intensityLevel(entry.count)
                    val containerColor = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    val textColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                    val countColor = if (isSelected) {
                        textColor.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        onClick = { onSelect(entry) },
                        shape = CircleShape,
                        color = containerColor,
                        border = if (!isSelected && level >= 3) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        } else {
                            null
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = AppDimens.Space12, vertical = AppDimens.Space8),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) textColor else heatCellColor(level)),
                            )
                            Text(
                                text = entry.login,
                                style = tokens.footnote1,
                                fontWeight = if (level >= 3 || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (entry.count > 1) {
                                Text(
                                    text = "${entry.count}",
                                    style = tokens.footnote1,
                                    fontWeight = FontWeight.Medium,
                                    color = countColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
