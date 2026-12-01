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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.officialBadge
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.Search
import com.github.zly2006.zhihu.navigation.Topic
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.UserMessageDuration
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.reading.RegisterReadingQueueSource
import com.github.zly2006.zhihu.theme.LocalUiBackdrop
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.NoOpUiBackdrop
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens
import com.github.zly2006.zhihu.ui.components.AppCircularProgressIndicator
import com.github.zly2006.zhihu.ui.components.AppDropdownMenu
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppPrimaryTabRow
import com.github.zly2006.zhihu.ui.components.AppRadioButton
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTab
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.AppTopAppBar
import com.github.zly2006.zhihu.ui.components.AuthorBadge
import com.github.zly2006.zhihu.ui.components.DraggableRefreshButton
import com.github.zly2006.zhihu.ui.components.FeedAuthorBlockConfirmDialog
import com.github.zly2006.zhihu.ui.components.FeedAuthorBlockRequest
import com.github.zly2006.zhihu.ui.components.FeedAuthorBlockType
import com.github.zly2006.zhihu.ui.components.FeedCard
import com.github.zly2006.zhihu.ui.components.FeedPullToRefresh
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.ProgressIndicatorFooter
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.util.parseEmphasizedHtmlTextWithTheme
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.feed.SearchContentType
import com.github.zly2006.zhihu.viewmodel.feed.SearchEntity
import com.github.zly2006.zhihu.viewmodel.feed.SearchSortOption
import com.github.zly2006.zhihu.viewmodel.feed.SearchSuggestItem
import com.github.zly2006.zhihu.viewmodel.feed.SearchTab
import com.github.zly2006.zhihu.viewmodel.feed.SearchTimeRange
import com.github.zly2006.zhihu.viewmodel.feed.SearchViewModel
import com.github.zly2006.zhihu.viewmodel.feed.ZHIHU_HOT_SEARCH_URL
import com.github.zly2006.zhihu.viewmodel.feed.fetchSearchSuggest
import com.github.zly2006.zhihu.viewmodel.rememberPaginationEnvironment
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray

@Serializable
private data class HotSearchItem(
    val query: String,
    val hotShow: String = "",
    val label: String = "",
)

private const val SEARCH_HISTORY_KEY = "searchHistoryQueries"
private const val SEARCH_HISTORY_MAX_SIZE = 20

private fun loadSearchHistory(settings: SettingsStore): List<String> =
    settings
        .getStringOrNull(SEARCH_HISTORY_KEY)
        ?.let { json ->
            runCatching { ZhihuJson.json.decodeFromString<List<String>>(json) }.getOrNull()
        }.orEmpty()

private fun saveSearchHistory(
    settings: SettingsStore,
    history: List<String>,
) {
    settings.putString(SEARCH_HISTORY_KEY, ZhihuJson.json.encodeToString(history))
}

/**
 * 搜索页。
 *
 * 页面由搜索输入框、热搜/历史建议和结果列表组成。空查询时是否显示热搜、是否记录并展示搜索历史分别由
 * `showSearchHotSearch` 和 `showSearchHistory` 控制；执行搜索后会进入分页结果模式，并通过 [LocalNavigator] 打开条目详情。
 */
@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class, ExperimentalCoroutinesApi::class)
@Composable
fun SearchScreen(
    search: Search,
) {
    val navigator = LocalNavigator.current
    val userMessages = rememberUserMessageSink()
    val settings = rememberSettingsStore()
    val viewModel = viewModel { SearchViewModel(search.query, search.restrictedMemberHashId) }
    val readingQueueSourceId = buildString {
        append("search:")
        append(search.restrictedMemberHashId)
        append(':')
        append(viewModel.filters.sort.name)
        append(':')
        append(viewModel.filters.contentType.name)
        append(':')
        append(viewModel.searchTab.name)
        append(':')
        append(viewModel.filters.timeRange.name)
        append(':')
        append(search.query)
    }
    RegisterReadingQueueSource(
        sourceId = readingQueueSourceId,
        items = viewModel.displayItems,
    )
    val paginationEnvironment = rememberPaginationEnvironment(allowGuestAccess = false)
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchInputFocusRequester = remember { FocusRequester() }
    var searchText by remember { mutableStateOf(search.query) }
    val coroutineScope = rememberCoroutineScope()
    val peopleListState = rememberLazyListState()
    val topicListState = rememberLazyListState()
    val generalListState = rememberLazyListState()
    val suggestionScrollState = rememberScrollState()
    val isMemberSearch = search.isRestrictedToMember
    val memberSearchName = search.restrictedMemberName.ifBlank { "TA" }
    val searchPlaceholder = if (isMemberSearch) "搜索 $memberSearchName 的创作" else "搜索内容"
    val shouldAutoFocusSearchInput = search.query.isBlank()

    val showHotSearch = remember { mutableStateOf(!isMemberSearch && settings.getBoolean("showSearchHotSearch", true)) }
    val hotSearchItems = remember { mutableStateListOf<HotSearchItem>() }
    var hotSearchMoreMenuExpanded by remember { mutableStateOf(false) }
    var historyMoreMenuExpanded by remember { mutableStateOf(false) }
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var feedAuthorBlockRequest by remember { mutableStateOf<FeedAuthorBlockRequest?>(null) }
    val showSearchHistory = remember { mutableStateOf(!isMemberSearch && settings.getBoolean("showSearchHistory", true)) }
    val searchHistoryItems = remember {
        mutableStateListOf<String>().apply {
            if (!isMemberSearch) {
                addAll(loadSearchHistory(settings))
            }
        }
    }

    fun submitSearch(query: String) {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) return
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        if (showSearchHistory.value) {
            searchHistoryItems.remove(trimmedQuery)
            searchHistoryItems.add(0, trimmedQuery)
            while (searchHistoryItems.size > SEARCH_HISTORY_MAX_SIZE) {
                searchHistoryItems.removeAt(searchHistoryItems.lastIndex)
            }
            saveSearchHistory(settings, searchHistoryItems)
        }
        navigator.onNavigate(search.copy(query = trimmedQuery))
    }

    suspend fun fetchHotSearch() {
        val json = paginationEnvironment.fetchJson(ZHIHU_HOT_SEARCH_URL, "") ?: return
        val queries = json["hot_search_queries"] as? JsonArray ?: return
        hotSearchItems.clear()
        queries.take(15).forEach { item ->
            hotSearchItems.add(ZhihuJson.decodeJson(item))
        }
    }

    val suggestItems = remember { mutableStateListOf<SearchSuggestItem>() }

    // 仅在初始搜索页拉取建议词；结果页和用户创作搜索不展示建议，也不发送请求。
    LaunchedEffect(viewModel.searchQuery, isMemberSearch) {
        if (viewModel.searchQuery.isNotEmpty() || isMemberSearch) return@LaunchedEffect
        snapshotFlow { searchText }
            .debounce(300)
            .mapLatest { text ->
                if (text.isBlank()) emptyList() else fetchSearchSuggest(paginationEnvironment, text.trim())
            }.collectLatest { items ->
                suggestItems.clear()
                suggestItems.addAll(items)
            }
    }

    @Composable
    fun SearchHistoryHeader(showClearAction: Boolean) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "搜索历史",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppIconButton(
                onClick = { historyMoreMenuExpanded = true },
                modifier = Modifier
                    .size(40.dp)
                    .testTag("search_history_more_button"),
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = "更多", modifier = Modifier.size(18.dp))
                AppDropdownMenu(
                    expanded = historyMoreMenuExpanded,
                    onDismissRequest = { historyMoreMenuExpanded = false },
                ) {
                    if (showClearAction) {
                        AppDropdownMenuItem(
                            text = { Text("清空搜索历史") },
                            onClick = {
                                historyMoreMenuExpanded = false
                                searchHistoryItems.clear()
                                saveSearchHistory(settings, searchHistoryItems)
                            },
                        )
                    }
                    AppDropdownMenuItem(
                        text = { Text("前往设置关闭搜索历史") },
                        onClick = {
                            historyMoreMenuExpanded = false
                            navigator.onNavigate(Account.AppearanceSettings("showSearchHistory"))
                        },
                    )
                }
            }
        }
    }

    LaunchedEffect(showHotSearch.value, isMemberSearch) {
        if (!isMemberSearch && showHotSearch.value) {
            runCatching { fetchHotSearch() }
        }
    }

    // 查询非空时加载搜索结果。
    LaunchedEffect(search.query) {
        if (search.query.isNotEmpty() && viewModel.displayItems.isEmpty()) {
            viewModel.refresh(paginationEnvironment)
        }
    }

    LaunchedEffect(shouldAutoFocusSearchInput) {
        if (shouldAutoFocusSearchInput) {
            // 等待导航切换后的第一帧，让搜索框以“进入即输入”的状态出现，而不是先切页再补抢焦点。
            yield()
            searchInputFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(viewModel.errorMessage) {
        viewModel.errorMessage?.let {
            userMessages.showMessage(it, UserMessageDuration.Long)
        }
    }

    AppScaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            Column {
                AppTopAppBar(
                    title = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val uiStyle = LocalUiStyle.current
                            val backdrop = LocalUiBackdrop.current
                            val glassTokens = liquidGlassSemanticTokens()
                            val searchShape = when (uiStyle) {
                                UiStyle.Miuix -> RoundedCornerShape(16.dp)
                                UiStyle.LiquidGlass -> RoundedCornerShape(glassTokens.floatingCornerRadius)
                                UiStyle.Material3 -> RoundedCornerShape(24.dp)
                            }
                            val searchSurfaceModifier = if (uiStyle == UiStyle.LiquidGlass && backdrop.isActive) {
                                backdrop.chromeSurface(
                                    shape = searchShape,
                                    tint = glassTokens.chromeTint,
                                    floating = true,
                                )
                            } else {
                                Modifier
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(if (uiStyle == UiStyle.LiquidGlass) glassTokens.floatingControlMinHeight else 40.dp)
                                    .then(searchSurfaceModifier),
                                shape = searchShape,
                                color = when {
                                    uiStyle == UiStyle.LiquidGlass && backdrop.isActive -> Color.Transparent
                                    uiStyle == UiStyle.LiquidGlass -> glassTokens.contentSurface
                                    uiStyle == UiStyle.Miuix -> MaterialTheme.colorScheme.surfaceContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                            ) {
                                androidx.compose.runtime.CompositionLocalProvider(LocalUiBackdrop provides NoOpUiBackdrop) {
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
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        BasicTextField(
                                            value = searchText,
                                            onValueChange = { searchText = it },
                                            modifier = Modifier
                                                .weight(1f)
                                                .focusRequester(searchInputFocusRequester)
                                                .testTag("search_input"),
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                            ),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(
                                                onSearch = {
                                                    keyboardController?.hide()
                                                    submitSearch(searchText)
                                                },
                                            ),
                                            decorationBox = { innerTextField ->
                                                if (searchText.isEmpty()) {
                                                    Text(
                                                        text = searchPlaceholder,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                    )
                                                }
                                                innerTextField()
                                            },
                                        )
                                        if (searchText.isNotEmpty()) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            AppIconButton(
                                                onClick = { searchText = "" },
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .testTag("search_clear_button"),
                                            ) {
                                                Icon(
                                                    Icons.Default.Clear,
                                                    contentDescription = "清除",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        AppIconButton(
                            onClick = navigator.onNavigateBack,
                            modifier = Modifier.testTag("search_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        if (viewModel.searchTab == SearchTab.General) {
                            AppIconButton(
                                onClick = { filterMenuExpanded = true },
                                enabled = search.query.isNotEmpty(),
                                modifier = Modifier.testTag("search_filter_button"),
                            ) {
                                Icon(Icons.Default.FilterList, contentDescription = "筛选搜索结果")
                            }
                            SearchFilterMenu(
                                expanded = filterMenuExpanded,
                                onDismissRequest = { filterMenuExpanded = false },
                                viewModel = viewModel,
                                paginationEnvironment = paginationEnvironment,
                            )
                        }
                    },
                )
                if (search.query.isNotEmpty() && !isMemberSearch) {
                    val tabStyle = LocalUiStyle.current
                    val tabBackdrop = LocalUiBackdrop.current
                    val tabBackdropModifier = if (tabStyle == UiStyle.Miuix) {
                        if (tabBackdrop.isActive) {
                            tabBackdrop.chromeSurface(floating = false)
                        } else {
                            Modifier.background(top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surface)
                        }
                    } else {
                        Modifier
                    }
                    Box(modifier = Modifier.fillMaxWidth().then(tabBackdropModifier)) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalUiBackdrop provides NoOpUiBackdrop) {
                            AppPrimaryTabRow(selectedTabIndex = viewModel.searchTab.ordinal) {
                                SearchTab.entries.forEach { tab ->
                                    AppTab(
                                        selected = viewModel.searchTab == tab,
                                        onClick = { viewModel.selectTab(paginationEnvironment, tab) },
                                        text = { Text(tab.label) },
                                        modifier = Modifier.testTag("search_tab_${tab.name}"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            if (viewModel.displayItems.isEmpty() && !viewModel.isLoading && viewModel.searchQuery.isEmpty()) {
                if (suggestItems.isNotEmpty()) {
                    // 输入中的搜索建议词，点击直接提交搜索；优先于热搜/历史展示。
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("search_suggest_list"),
                        contentPadding = innerPadding,
                    ) {
                        // 同一建议词可能在响应中重复出现，key 必须包含索引避免冲突。
                        itemsIndexed(suggestItems, key = { index, item -> "$index:${item.query}" }) { _, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        keyboardController?.hide()
                                        submitSearch(item.query)
                                    }.padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("search_suggest_${item.query}"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .width(28.dp)
                                        .size(18.dp),
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = item.query,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    if (item.iconUrl.isNotEmpty()) {
                                        // 服务端徽标图（如 "hot" 热搜火焰、盐选 "小说" 标签），紧贴文字右侧，固定高度等比展示。
                                        Spacer(modifier = Modifier.width(4.dp))
                                        AsyncImage(
                                            model = item.iconUrl,
                                            contentDescription = item.label,
                                            modifier = Modifier.height(14.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else if (
                    showSearchHistory.value && searchHistoryItems.isNotEmpty() || showHotSearch.value && hotSearchItems.isNotEmpty()
                ) {
                    val shouldShowHistory = showSearchHistory.value && searchHistoryItems.isNotEmpty()
                    val shouldShowHotSearch = showHotSearch.value && hotSearchItems.isNotEmpty()
                    val pageTurnTarget = rememberPageTurnTarget(
                        scrollState = suggestionScrollState,
                        enabled = !historyMoreMenuExpanded && !hotSearchMoreMenuExpanded,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .pageTurnViewportWithGuide(pageTurnTarget, innerPadding)
                            .verticalScroll(suggestionScrollState)
                            .padding(innerPadding)
                            .padding(16.dp)
                            .testTag("search_hot_list"),
                    ) {
                        if (shouldShowHistory) {
                            SearchHistoryHeader(showClearAction = true)
                            Spacer(modifier = Modifier.height(8.dp))
                            searchHistoryItems.forEach { query ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            keyboardController?.hide()
                                            submitSearch(query)
                                        }.padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .width(28.dp)
                                            .size(18.dp),
                                    )
                                    Text(
                                        text = query,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp),
                                    )
                                }
                            }
                            if (shouldShowHotSearch) {
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }

                        if (shouldShowHotSearch) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "热搜",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AppIconButton(
                                        onClick = {
                                            coroutineScope.launch { runCatching { fetchHotSearch() } }
                                        },
                                        modifier = Modifier
                                            .size(40.dp)
                                            .testTag("search_hot_refresh_button"),
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = "刷新热搜", modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    AppIconButton(
                                        onClick = { hotSearchMoreMenuExpanded = true },
                                        modifier = Modifier
                                            .size(40.dp)
                                            .testTag("search_hot_more_button"),
                                    ) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "更多", modifier = Modifier.size(18.dp))
                                        AppDropdownMenu(
                                            expanded = hotSearchMoreMenuExpanded,
                                            onDismissRequest = { hotSearchMoreMenuExpanded = false },
                                        ) {
                                            AppDropdownMenuItem(
                                                text = { Text("关闭热搜显示") },
                                                onClick = {
                                                    hotSearchMoreMenuExpanded = false
                                                    navigator.onNavigate(Account.AppearanceSettings("showSearchHotSearch"))
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Column {
                                hotSearchItems.forEachIndexed { index, item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                keyboardController?.hide()
                                                submitSearch(item.query)
                                            }.padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (index < 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.width(28.dp),
                                        )
                                        Text(
                                            text = item.query,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp),
                                        )
                                        if (item.hotShow.isNotEmpty()) {
                                            Text(
                                                text = item.hotShow,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (showSearchHistory.value || isMemberSearch) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(innerPadding)
                                .padding(16.dp),
                        ) {
                            if (showSearchHistory.value) {
                                SearchHistoryHeader(showClearAction = false)
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                            Text(
                                text = if (isMemberSearch) {
                                    "输入关键词搜索 $memberSearchName 的创作"
                                } else {
                                    "暂无搜索历史，输入关键词搜索后会保存在这里"
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    } else {
                        Text(
                            text = "请输入搜索内容",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(innerPadding)
                                .padding(16.dp),
                        )
                    }
                }
            } else if (viewModel.searchTab != SearchTab.General) {
                val resultListState = if (viewModel.searchTab == SearchTab.Topic) topicListState else peopleListState
                val pageTurnTarget = rememberPageTurnTarget(resultListState, enabled = true)
                val shouldLoadMoreResults by remember(resultListState) {
                    derivedStateOf {
                        val lastVisibleIndex = resultListState.layoutInfo.visibleItemsInfo
                            .lastOrNull()
                            ?.index ?: -1
                        lastVisibleIndex >= resultListState.layoutInfo.totalItemsCount - 3
                    }
                }
                LaunchedEffect(shouldLoadMoreResults, viewModel.isLoading, viewModel.isEnd) {
                    if (shouldLoadMoreResults && !viewModel.isLoading && !viewModel.isEnd && viewModel.errorMessage == null) {
                        viewModel.loadMore(paginationEnvironment)
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .pageTurnViewportWithGuide(pageTurnTarget, innerPadding),
                    contentPadding = innerPadding,
                    state = resultListState,
                ) {
                    items(viewModel.entities, key = SearchEntity::id) { result ->
                        when (result) {
                            is SearchEntity.Topic -> {
                                val topic = result.topic
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { navigator.onNavigate(Topic(topic.id, topic.name)) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .testTag("search_topic_result_${topic.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AsyncImage(
                                        model = topic.avatarUrl,
                                        contentDescription = "${topic.name}的话题头像",
                                        modifier = Modifier.size(48.dp).clip(CircleShape),
                                    )
                                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                        Text(topic.name, style = MaterialTheme.typography.titleMedium)
                                        result.excerpt.takeIf(String::isNotBlank)?.let {
                                            Text(
                                                it,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            "${formatTopicCount(result.visitCount.toString())} 浏览 · ${formatTopicCount(result.discussCount.toString())} 讨论",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    AppTextButton(
                                        modifier = Modifier.testTag("search_topic_follow_${topic.id}"),
                                        enabled = topic.id !in viewModel.changingTopicIds,
                                        onClick = {
                                            coroutineScope.launch {
                                                viewModel
                                                    .setTopicFollowing(paginationEnvironment, topic.id, !result.isFollowing)
                                                    .onFailure { userMessages.showShortMessage("关注操作失败：${it.message}") }
                                            }
                                        },
                                    ) { Text(if (result.isFollowing) "已关注" else "关注") }
                                }
                            }
                            is SearchEntity.Person -> {
                                val person = result.person
                                val plainName = person.name.replace("<em>", "").replace("</em>", "")
                                PersonSearchResultRow(person) {
                                    navigator.onNavigate(Person(person.id, person.urlToken.orEmpty(), plainName))
                                }
                            }
                            is SearchEntity.Content -> Unit
                        }
                    }
                    item {
                        when {
                            viewModel.errorMessage != null -> {
                                AppTextButton(
                                    modifier = Modifier.fillMaxWidth().testTag("search_retry_button"),
                                    onClick = { viewModel.retry(paginationEnvironment) },
                                ) {
                                    Text("加载失败：${viewModel.errorMessage}，点击重试")
                                }
                            }
                            !viewModel.isEnd -> ProgressIndicatorFooter(resultListState)
                        }
                    }
                }
            } else {
                val pageTurnTarget = rememberPageTurnTarget(
                    listState = generalListState,
                    enabled = filterMenuExpanded.not() && feedAuthorBlockRequest == null,
                )
                FeedPullToRefresh(viewModel, paginationEnvironment, padding = innerPadding) {
                    PaginatedList(
                        items = viewModel.entities,
                        listState = generalListState,
                        onLoadMore = { viewModel.loadMore(paginationEnvironment) },
                        modifier = Modifier
                            .pageTurnViewportWithGuide(pageTurnTarget, innerPadding)
                            .testTag("search_general_results"),
                        contentPadding = innerPadding,
                        topContent = {
                            item {
                                if (isMemberSearch) {
                                    Text(
                                        text = "以下结果来自 $memberSearchName 的创作",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        },
                        footer = ProgressIndicatorFooter,
                        key = SearchEntity::id,
                    ) { result ->
                        when (result) {
                            is SearchEntity.Content -> FeedCard(
                                item = result.item,
                                modifier = Modifier.testTag("search_general_content_${result.id}"),
                                readingQueueSourceId = readingQueueSourceId,
                                menuItems = { dismissMenu ->
                                    AppDropdownMenuItem(
                                        text = { Text("屏蔽用户") },
                                        onClick = {
                                            dismissMenu()
                                            viewModel.handleBlockUser(
                                                paginationEnvironment,
                                                userMessages,
                                                result.item,
                                            ) { authorInfo ->
                                                feedAuthorBlockRequest = FeedAuthorBlockRequest(
                                                    FeedAuthorBlockType.CONTENT_AUTHOR,
                                                    authorInfo.first,
                                                    authorInfo.second,
                                                )
                                            }
                                        },
                                    )
                                },
                            )
                            is SearchEntity.Person -> PersonSearchResultRow(result.person) {
                                val person = result.person
                                navigator.onNavigate(
                                    Person(
                                        person.id,
                                        person.urlToken.orEmpty(),
                                        person.name.replace("<em>", "").replace("</em>", ""),
                                    ),
                                )
                            }
                            is SearchEntity.Topic -> Unit
                        }
                    }

                    val showRefreshFab = remember { settings.getBoolean("showRefreshFab", true) }
                    if (showRefreshFab) {
                        DraggableRefreshButton(
                            onClick = {
                                viewModel.refresh(paginationEnvironment)
                            },
                        ) {
                            if (viewModel.isLoading) {
                                AppCircularProgressIndicator(modifier = Modifier.size(36.dp))
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "刷新")
                            }
                        }
                    }
                }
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
}

@Composable
private fun PersonSearchResultRow(
    person: DataHolder.People,
    onClick: () -> Unit,
) {
    val plainName = person.name.replace("<em>", "").replace("</em>", "")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("search_people_result_${person.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = person.avatarUrl,
            contentDescription = "${plainName}的头像",
            modifier = Modifier.size(48.dp).clip(CircleShape),
        )
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = parseEmphasizedHtmlTextWithTheme(person.name),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val badge = person.badgeV2.officialBadge()
                if (badge?.isUsefulInList == true) {
                    Spacer(Modifier.width(4.dp))
                    AuthorBadge(badge, compact = true)
                }
            }
            person.headline.takeIf(String::isNotEmpty)?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "${person.followerCount} 粉丝 · ${person.answerCount} 回答",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SearchFilterMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    viewModel: SearchViewModel,
    paginationEnvironment: PaginationEnvironment,
) {
    AppDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
    ) {
        SearchFilterHeader("排序")
        SearchSortOption.entries.forEach { option ->
            SearchFilterMenuItem(
                text = option.label,
                selected = viewModel.filters.sort == option,
                testTag = "search_filter_sort_${option.name}",
                onClick = {
                    onDismissRequest()
                    viewModel.updateFilters(
                        paginationEnvironment,
                        viewModel.filters.copy(sort = option),
                    )
                },
            )
        }
        HorizontalDivider()
        SearchFilterHeader("内容类型")
        SearchContentType.entries.forEach { type ->
            SearchFilterMenuItem(
                text = type.label,
                selected = viewModel.filters.contentType == type,
                testTag = "search_filter_type_${type.name}",
                onClick = {
                    onDismissRequest()
                    viewModel.updateFilters(
                        paginationEnvironment,
                        viewModel.filters.copy(contentType = type),
                    )
                },
            )
        }
        HorizontalDivider()
        SearchFilterHeader("时间范围")
        SearchTimeRange.entries.forEach { range ->
            SearchFilterMenuItem(
                text = range.label,
                selected = viewModel.filters.timeRange == range,
                testTag = "search_filter_time_${range.name}",
                onClick = {
                    onDismissRequest()
                    viewModel.updateFilters(
                        paginationEnvironment,
                        viewModel.filters.copy(timeRange = range),
                    )
                },
            )
        }
    }
}

@Composable
private fun SearchFilterHeader(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SearchFilterMenuItem(
    text: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    AppDropdownMenuItem(
        text = { Text(text) },
        leadingIcon = {
            AppRadioButton(
                selected = selected,
                onClick = onClick,
            )
        },
        onClick = onClick,
        modifier = Modifier.testTag(testTag),
    )
}
