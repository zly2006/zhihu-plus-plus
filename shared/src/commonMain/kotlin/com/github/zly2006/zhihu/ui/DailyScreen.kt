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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.DailySection
import com.github.zly2006.zhihu.data.DailyStory
import com.github.zly2006.zhihu.data.fetchDailyStoryDestination
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.platform.isLiteVariant
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppCircularProgressIndicator
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.AppTopAppBar
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.subscreens.PREF_FONT_SIZE
import com.github.zly2006.zhihu.util.formatDailyDate
import com.github.zly2006.zhihu.util.twoDigitString
import com.github.zly2006.zhihu.viewmodel.DailyViewModel
import com.github.zly2006.zhihu.viewmodel.rememberPaginationEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * 知乎日报页面。
 *
 * 顶部提供日期切换和刷新，主体展示指定日期的日报内容并支持继续加载历史日期。日报条目可能跳转到站内内容或外部链接，
 * 因此页面同时依赖 [LocalNavigator] 和系统 URI 打开能力。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class)
@Composable
fun DailyScreen(
    scrollToTopTrigger: Int = 0,
    isActive: Boolean = true,
    navigationPadding: PaddingValues = PaddingValues(0.dp),
) {
    val navigator = LocalNavigator.current
    val httpClient = rememberPaginationEnvironment(allowGuestAccess = false).httpClient()
    val uriHandler = LocalUriHandler.current
    val viewModel = viewModel { DailyViewModel() }
    var isRefreshing by remember { mutableStateOf(false) }
    var currentViewingDate by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var missingOriginStoryUrl by remember { mutableStateOf<String?>(null) }
    var pendingDateSelection by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val pageTurnTarget = rememberPageTurnTarget(
        listState = listState,
        enabled = isActive && (isLiteVariant || !showDatePicker) && missingOriginStoryUrl == null,
    )
    var cachedScrollToTopTrigger by remember { mutableIntStateOf(scrollToTopTrigger) }
    LaunchedEffect(listState, viewModel.sections) {
        currentViewingDate = resolveViewingDate(
            firstVisibleItemIndex = listState.firstVisibleItemIndex,
            sections = viewModel.sections,
        )
        snapshotFlow { listState.firstVisibleItemIndex }
            .collect { index ->
                currentViewingDate = resolveViewingDate(
                    firstVisibleItemIndex = index,
                    sections = viewModel.sections,
                )
            }
    }

    LaunchedEffect(listState) {
        // 滚动到底部时加载更多
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }.collect { (last, total) ->
            if (total > 0 && last >= total - 3) {
                viewModel.loadMore(httpClient)
            }
        }
    }

    LaunchedEffect(Unit) {
        if (viewModel.sections.isEmpty()) {
            viewModel.loadLatest(httpClient)
        }
    }

    if (!isLiteVariant) {
        LaunchedEffect(showDatePicker, pendingDateSelection) {
            if (showDatePicker) return@LaunchedEffect
            val selectedDate = pendingDateSelection ?: return@LaunchedEffect
            // DatePickerDialog is hosted in a platform window. Delay page replacement until the closing
            // dialog has yielded its focus and measure work back to the main content window.
            withFrameNanos { }
            viewModel.loadDate(httpClient, selectedDate)
            listState.scrollToItem(0)
            if (pendingDateSelection == selectedDate) {
                pendingDateSelection = null
            }
        }
    }

    val doRefresh: () -> Unit = {
        scope.launch {
            isRefreshing = true
            viewModel.loadLatest(httpClient)
            listState.scrollToItem(0)
            isRefreshing = false
        }
    }

    LaunchedEffect(scrollToTopTrigger, isActive) {
        val action = topLevelReselectAction(
            triggerDelta = scrollToTopTrigger - cachedScrollToTopTrigger,
            isAtTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0,
        )
        if (isActive) {
            when (action) {
                TopLevelReselectAction.Refresh -> doRefresh()
                TopLevelReselectAction.ScrollToTop -> listState.animateScrollToItem(0)
                null -> {}
            }
        }
        cachedScrollToTopTrigger = scrollToTopTrigger
    }

    if (!isLiteVariant && showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = Clock.System.now().toEpochMilliseconds(),
        )
        val uiStyle = com.github.zly2006.zhihu.theme.LocalUiStyle.current
        val datePickerColors = DatePickerDefaults.colors(
            containerColor = when (uiStyle) {
                com.github.zly2006.zhihu.theme.UiStyle.LiquidGlass -> MaterialTheme.colorScheme.surfaceBright
                com.github.zly2006.zhihu.theme.UiStyle.Miuix -> top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surfaceContainer
                com.github.zly2006.zhihu.theme.UiStyle.Material3 -> DatePickerDefaults.colors().containerColor
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            shape = when (uiStyle) {
                com.github.zly2006.zhihu.theme.UiStyle.LiquidGlass -> RoundedCornerShape(28.dp)
                com.github.zly2006.zhihu.theme.UiStyle.Miuix -> RoundedCornerShape(24.dp)
                com.github.zly2006.zhihu.theme.UiStyle.Material3 -> DatePickerDefaults.shape
            },
            colors = datePickerColors,
            confirmButton = {
                AppTextButton(onClick = {
                    showDatePicker = false
                    datePickerState.selectedDateMillis?.let { millis ->
                        pendingDateSelection = formatDailyDatePickerSelection(millis)
                    }
                }) { Text("确认") }
            },
            dismissButton = {
                AppTextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = datePickerState, colors = datePickerColors)
        }
    }

    missingOriginStoryUrl?.let { storyUrl ->
        AppAlertDialog(
            onDismissRequest = { missingOriginStoryUrl = null },
            text = { Text("由于知乎的 Bug，无法找到原文") },
            confirmButton = {
                AppTextButton(onClick = {
                    missingOriginStoryUrl = null
                    uriHandler.openUri(storyUrl)
                }) {
                    Text("在浏览器中打开")
                }
            },
            dismissButton = {
                AppTextButton(onClick = { missingOriginStoryUrl = null }) {
                    Text("知道了")
                }
            },
        )
    }

    AppScaffold(
        topBar = {
            AppTopAppBar(
                title = {
                    Column {
                        Text(
                            "知乎日报",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = Modifier.testTag(DAILY_SCREEN_TITLE_TAG),
                        )
                        if (currentViewingDate.isNotEmpty()) {
                            Text(
                                currentViewingDate,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                ),
                                modifier = Modifier.testTag(DAILY_SCREEN_CURRENT_DATE_TAG),
                            )
                        }
                    }
                },
                actions = {
                    if (!isLiteVariant) {
                        AppIconButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.testTag(DAILY_SCREEN_DATE_PICKER_BUTTON_TAG),
                        ) {
                            Icon(Icons.Filled.DateRange, contentDescription = "选择日期")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { scaffoldPadding ->
        val pullToRefreshState = androidx.compose.material3.pulltorefresh
            .rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = doRefresh,
            state = pullToRefreshState,
            indicator = {
                androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = isRefreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = scaffoldPadding.calculateTopPadding()),
                )
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                viewModel.isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(scaffoldPadding)
                            .testTag(DAILY_SCREEN_LOADING_TAG),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            AppCircularProgressIndicator()
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                "正在加载...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            )
                        }
                    }
                }

                viewModel.error != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(scaffoldPadding)
                            .testTag(DAILY_SCREEN_ERROR_TAG),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            viewModel.error.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                viewModel.sections.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(scaffoldPadding)
                            .testTag(DAILY_SCREEN_EMPTY_TAG),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "暂无内容",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                }

                else -> {
                    val obscuredPadding = PaddingValues(
                        top = scaffoldPadding.calculateTopPadding(),
                        bottom = maxOf(
                            scaffoldPadding.calculateBottomPadding(),
                            navigationPadding.calculateBottomPadding(),
                        ),
                    )
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .pageTurnViewportWithGuide(pageTurnTarget, obscuredPadding)
                            .testTag(DAILY_SCREEN_LIST_TAG),
                        contentPadding = PaddingValues(
                            top = obscuredPadding.calculateTopPadding() + 8.dp,
                            bottom = obscuredPadding.calculateBottomPadding() + 8.dp,
                        ),
                    ) {
                        viewModel.sections.forEach { section ->
                            // 日期分组标题。
                            item(key = "header_${section.date}") {
                                DateHeader(
                                    date = formatDailyDate(section.date),
                                    modifier = Modifier.testTag("daily_screen_section_${section.date}"),
                                )
                            }
                            // 当前日期的日报条目。
                            items(section.stories, key = { "story_${it.id}" }) { story ->
                                DailyStoryCard(
                                    story = story,
                                    modifier = Modifier.testTag("daily_screen_story_${story.id}"),
                                    onClick = {
                                        scope.launch {
                                            val destination = withContext(Dispatchers.Default) {
                                                httpClient.fetchDailyStoryDestination(story)
                                            }
                                            if (destination != null) {
                                                navigator.onNavigate(destination)
                                            } else {
                                                missingOriginStoryUrl = story.url
                                            }
                                        }
                                    },
                                )
                            }
                        }

                        // 底部加载指示器。
                        if (viewModel.isLoadingMore) {
                            item(key = "loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AppCircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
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

@Composable
fun DateHeader(
    date: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)),
            )
            Text(
                text = date,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)),
            )
        }
    }
}

@Composable
fun DailyStoryCard(
    story: DailyStory,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val settings = rememberSettingsStore()
    val fontSizePercent = remember(settings) { settings.getInt(PREF_FONT_SIZE, 100) }
    val baseTitleStyle = MaterialTheme.typography.titleMedium.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
    )
    val scaledLineHeight = if (baseTitleStyle.lineHeight == TextUnit.Unspecified) {
        TextUnit.Unspecified
    } else {
        baseTitleStyle.lineHeight * fontSizePercent / 100
    }
    com.github.zly2006.zhihu.ui.components.AppCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 左侧图片区域
            if (story.images.isNotEmpty()) {
                AsyncImage(
                    model = story.images.first(),
                    contentDescription = story.title,
                    modifier = Modifier
                        .weight(0.3f, fill = true)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop,
                )
            }

            // 右侧内容区域
            Column(
                modifier = Modifier.weight(0.7f),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // 标题
                Text(
                    text = story.title,
                    style = baseTitleStyle.copy(
                        fontSize = baseTitleStyle.fontSize * fontSizePercent / 100,
                        lineHeight = scaledLineHeight,
                    ),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                // 底部信息
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccessTime,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = story.hint,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                }
            }
        }
    }
}

private fun resolveViewingDate(
    firstVisibleItemIndex: Int,
    sections: List<DailySection>,
): String {
    var count = 0
    for (section in sections) {
        if (firstVisibleItemIndex < count + 1 + section.stories.size) {
            return formatDailyDate(section.date)
        }
        count += 1 + section.stories.size
    }
    return ""
}

private fun formatDailyDatePickerSelection(millis: Long): String {
    val date = Instant
        .fromEpochMilliseconds(millis)
        .toLocalDateTime(TimeZone.currentSystemDefault())
        .date
    return date.year.toString().padStart(4, '0') +
        (date.month.ordinal + 1).twoDigitString() +
        date.day.twoDigitString()
}

private const val DAILY_SCREEN_TITLE_TAG = "daily_screen_title"
private const val DAILY_SCREEN_CURRENT_DATE_TAG = "daily_screen_current_date"
private const val DAILY_SCREEN_DATE_PICKER_BUTTON_TAG = "daily_screen_date_picker_button"
private const val DAILY_SCREEN_LOADING_TAG = "daily_screen_loading"
private const val DAILY_SCREEN_ERROR_TAG = "daily_screen_error"
private const val DAILY_SCREEN_EMPTY_TAG = "daily_screen_empty"
private const val DAILY_SCREEN_LIST_TAG = "daily_screen_list"
