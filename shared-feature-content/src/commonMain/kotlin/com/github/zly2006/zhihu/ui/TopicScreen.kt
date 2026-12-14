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

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Topic
import com.github.zly2006.zhihu.navigation.WritePin
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppMetadataLoadState
import com.github.zly2006.zhihu.ui.components.AppOutlinedButton
import com.github.zly2006.zhihu.ui.components.AppPullToRefreshBox
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppSegmentedControl
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.AppTabRow
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.AppTopBar
import com.github.zly2006.zhihu.ui.components.AppVerticalChevron
import com.github.zly2006.zhihu.ui.components.ContentSkeleton
import com.github.zly2006.zhihu.ui.components.FeedCard
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.ShareDialog
import com.github.zly2006.zhihu.ui.components.SkeletonLayout
import com.github.zly2006.zhihu.ui.components.getShareText
import com.github.zly2006.zhihu.ui.components.handleShareAction
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.components.rememberShareActionExecutor
import com.github.zly2006.zhihu.ui.state.AccountLaunchedEffect
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.ui.state.rememberVisitViewModelStoreOwner
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

const val TOPIC_SCREEN_BACK_BUTTON_TAG = "topic_screen_back_button"

const val TOPIC_SCREEN_TAG = "topic_screen"
const val TOPIC_SHARE_BUTTON_TAG = "topic_share_button"
const val TOPIC_FOLLOW_BUTTON_TAG = "topic_follow_button"
const val TOPIC_WRITE_PIN_BUTTON_TAG = "topic_write_pin_button"
const val TOPIC_INTRODUCTION_TOGGLE_TAG = "topic_introduction_toggle"
const val TOPIC_RETRY_BUTTON_TAG = "topic_retry_button"
const val TOPIC_DETAIL_LOADING_TAG = "topic_detail_loading"
const val TOPIC_DETAIL_ERROR_TAG = "topic_detail_error"
const val TOPIC_DETAIL_RETRY_TAG = "topic_detail_retry"

private class TopicVisitState(
    section: String,
) : ViewModel() {
    var tab = if (section == "unanswered") TopicFeedTab.Unanswered else TopicFeedTab.Discussion
    var discussionSort = when (section) {
        "top-answers" -> TopicDiscussionSort.Essence
        "newest" -> TopicDiscussionSort.Timeline
        else -> TopicDiscussionSort.Hot
    }
    var ideasSort = TopicIdeasSort.Hot
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicScreen(topic: Topic) {
    val navigator = LocalNavigator.current
    val environment = rememberPageEnvironment(allowGuestAccess = false)
    val messages = rememberUserMessageSink()
    val settings = rememberSettingsStore()
    val executeShareAction = rememberShareActionExecutor()
    val scope = rememberAccountCoroutineScope()
    var showShareDialog by androidx.compose.runtime.remember { mutableStateOf(false) }
    var isIntroductionExpanded by rememberSaveable(topic.id) { mutableStateOf(false) }
    val visit = viewModel(viewModelStoreOwner = rememberVisitViewModelStoreOwner(), key = "topic_visit_${topic.id}_${topic.section}") {
        TopicVisitState(topic.section)
    }
    val viewModel: TopicViewModel = viewModel(key = "topic_${topic.id}_${topic.section}") {
        TopicViewModel(topic.id).apply { initializeSection(topic.section, visit.tab, visit.discussionSort, visit.ideasSort) }
    }
    val listState = rememberLazyListState()
    val headerScrollState = rememberScrollState()
    val headerState = rememberTopAppBarState(initialHeightOffsetLimit = 0f)
    val headerScroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(state = headerState)
    val pageTurnTarget = rememberPageTurnTarget(listState = listState, enabled = !showShareDialog)

    AccountLaunchedEffect(viewModel) {
        if (viewModel.detail == null || viewModel.detailErrorMessage != null) {
            launch { viewModel.loadDetail(environment) }
        }
        if (viewModel.items.isEmpty() && !viewModel.isEnd && viewModel.errorMessage == null) {
            viewModel.loadMore(environment)
        }
    }

    LaunchedEffect(viewModel, viewModel.completedPageCount, viewModel.isLoading) {
        if (viewModel.selectedTab == TopicFeedTab.Discussion &&
            viewModel.completedPageCount > 0 &&
            viewModel.items.isEmpty() &&
            !viewModel.isEnd &&
            !viewModel.isLoading &&
            viewModel.errorMessage == null
        ) {
            viewModel.loadMore(environment)
        }
    }

    AppScaffold(
        modifier = Modifier.testTag(TOPIC_SCREEN_TAG),
        topBar = {
            val collapsed = headerState.heightOffset < headerState.heightOffsetLimit / 2f
            val bottomInset = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                contentAlignment = Alignment.TopCenter,
            ) {
                val availableHeight = (maxHeight - bottomInset).coerceAtLeast(0.dp)
                val listSpace = minOf(AppDimens.Space160, availableHeight / 4)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = availableHeight - listSpace),
                ) {
                    AppTopBar(
                        title = {
                            Text(
                                text = if (collapsed) {
                                    viewModel.detail?.name?.ifBlank { topic.name } ?: topic.name.ifBlank { ContentStrings.topic }
                                } else {
                                    ContentStrings.topic
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        onBack = navigator.onNavigateBack,
                        backTag = TOPIC_SCREEN_BACK_BUTTON_TAG,
                        onTitleDoubleClick = {
                            headerState.heightOffset = 0f
                            scope.launch {
                                headerScrollState.scrollTo(0)
                                listState.animateScrollToItem(0)
                            }
                        },
                        actions = {
                            AppIconButton(
                                onClick = { headerState.heightOffset = if (collapsed) 0f else headerState.heightOffsetLimit },
                            ) {
                                AppVerticalChevron(
                                    up = !collapsed,
                                    contentDescription = if (collapsed) ContentStrings.expandDetails else ContentStrings.collapseDetails,
                                )
                            }
                            AppIconButton(
                                modifier = Modifier.testTag(TOPIC_SHARE_BUTTON_TAG),
                                onClick = {
                                    val loadedTopic = topic.copy(name = viewModel.detail?.name ?: topic.name)
                                    handleShareAction(loadedTopic, settings, executeShareAction) { showShareDialog = true }
                                },
                            ) { AppIcon(Icons.Default.Share, contentDescription = ContentStrings.share) }
                        },
                        windowInsets = WindowInsets(0, 0, 0, 0),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val header = measurable.measure(constraints)
                                val offset = headerState.heightOffset.roundToInt().coerceIn(-header.height, 0)
                                val visibleHeight = header.height + offset
                                layout(header.width, visibleHeight) {
                                    if (visibleHeight > 0) header.placeRelative(0, offset)
                                }
                            }.onSizeChanged { size ->
                                val limit = -size.height.toFloat()
                                if (limit != headerState.heightOffsetLimit) {
                                    val fraction = headerState.collapsedFraction
                                    headerState.heightOffsetLimit = limit
                                    headerState.heightOffset = fraction * limit
                                }
                            }.verticalScroll(headerScrollState),
                    ) {
                        TopicHeader(
                            detail = viewModel.detail,
                            detailErrorMessage = viewModel.detailErrorMessage,
                            isDetailLoading = viewModel.isDetailLoading,
                            destination = topic,
                            isIntroductionExpanded = isIntroductionExpanded,
                            onIntroductionExpandedChange = { isIntroductionExpanded = it },
                            isFollowingChanging = viewModel.isFollowingChanging,
                            onRetryDetail = { scope.launch { viewModel.loadDetail(environment) } },
                            onFollowingChange = { following ->
                                scope.launch {
                                    viewModel.setFollowing(environment, following).onFailure {
                                        messages.showShortMessage(if (following) ContentStrings.followFailed(it.message) else ContentStrings.unfollowFailed(it.message))
                                    }
                                }
                            },
                            onWritePin = {
                                navigator.onNavigate(
                                    WritePin(
                                        topicName = viewModel.detail?.name?.ifBlank { topic.name } ?: topic.name,
                                        publishTopicId = viewModel.detail
                                            ?.topicId
                                            ?.toString()
                                            .orEmpty(),
                                    ),
                                )
                            },
                        )
                    }
                    AppTabRow(
                        titles = TopicFeedTab.entries.map { it.title },
                        selectedIndex = viewModel.selectedTab.ordinal,
                        onSelect = { index ->
                            visit.tab = TopicFeedTab.entries[index]
                            viewModel.selectTab(environment, visit.tab)
                        },
                        testTags = TopicFeedTab.entries.map { "topic_tab_${it.name.lowercase()}" },
                    )
                }
            }
        },
    ) { padding ->
        AppPullToRefreshBox(
            isRefreshing = viewModel.isRefreshing || (viewModel.detail != null && viewModel.isDetailLoading),
            refreshEnabled = !viewModel.isLoading && !viewModel.isDetailLoading && !viewModel.isFollowingChanging,
            onRefresh = {
                viewModel.refresh(environment)
                scope.launch(start = CoroutineStart.UNDISPATCHED) { viewModel.loadDetail(environment) }
            },
            modifier = Modifier.fillMaxSize().padding(padding).nestedScroll(headerScroll.nestedScrollConnection),
            contentPadding = PaddingValues(bottom = AppDimens.Space24 + LocalReadingPlayerOverlayPadding.current),
            scrollState = listState,
        ) { listPadding ->
            PaginatedList(
                items = viewModel.items,
                onLoadMore = { viewModel.loadMore(environment) },
                isEnd = { viewModel.isEnd },
                isLoading = { viewModel.isLoading },
                initialLoadingContent = { ContentSkeleton(SkeletonLayout.Feed) },
                loadError = { viewModel.errorMessage },
                onRetry = { viewModel.retry(environment) },
                key = FeedDisplayItem::stableKey,
                listState = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .pageTurnViewportWithGuide(pageTurnTarget),
                contentPadding = listPadding,
                topContent = {
                    item {
                        if (viewModel.selectedTab == TopicFeedTab.Discussion) {
                            AppSegmentedControl(
                                options = TopicDiscussionSort.entries.map { it.title },
                                selectedIndex = viewModel.discussionSort.ordinal,
                                onSelect = { index ->
                                    visit.discussionSort = TopicDiscussionSort.entries[index]
                                    viewModel.selectDiscussionSort(environment, visit.discussionSort)
                                },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                testTags = TopicDiscussionSort.entries.map {
                                    "topic_discussion_sort_${it.name.lowercase()}"
                                },
                            )
                        }
                        if (viewModel.selectedTab == TopicFeedTab.Ideas) {
                            AppSegmentedControl(
                                options = TopicIdeasSort.entries.map { it.title },
                                selectedIndex = viewModel.ideasSort.ordinal,
                                onSelect = { index ->
                                    visit.ideasSort = TopicIdeasSort.entries[index]
                                    viewModel.selectIdeasSort(environment, visit.ideasSort)
                                },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                testTags = TopicIdeasSort.entries.map {
                                    "topic_ideas_sort_${it.name.lowercase()}"
                                },
                            )
                        }
                    }
                },
            ) { item ->
                FeedCard(item = viewModel.localizedItem(item), modifier = Modifier.testTag("topic_feed_${item.stableKey}"))
            }
        }
    }
    val loadedTopic = topic.copy(name = viewModel.detail?.name ?: topic.name)
    getShareText(loadedTopic)?.let { shareText ->
        ShareDialog(
            content = loadedTopic,
            shareText = shareText,
            showDialog = showShareDialog,
            onDismissRequest = { showShareDialog = false },
        )
    }
}

@Composable
private fun TopicHeader(
    detail: TopicDetail?,
    detailErrorMessage: String?,
    isDetailLoading: Boolean,
    destination: Topic,
    isIntroductionExpanded: Boolean,
    onIntroductionExpandedChange: (Boolean) -> Unit,
    isFollowingChanging: Boolean,
    onRetryDetail: () -> Unit,
    onFollowingChange: (Boolean) -> Unit,
    onWritePin: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space12),
        verticalArrangement = Arrangement.spacedBy(AppDimens.Space16),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = detail?.avatarUrl,
                contentDescription = ContentStrings.topicAvatar,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(AppDimens.MediaCornerRadius))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail?.name?.ifBlank { destination.name } ?: destination.name,
                    style = LocalAppSkinTokens.current.headline2,
                    color = LocalAppSkinTokens.current.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                when {
                    detail != null -> {
                        Text(
                            text = listOfNotNull(
                                detail.totalPv.takeIf(String::isNotBlank)?.let { ContentStrings.topicViews(formatTopicCount(it)) },
                                detail.discussCount.takeIf(String::isNotBlank)?.let { ContentStrings.topicDiscussions(formatTopicCount(it)) },
                            ).joinToString(" · ").ifBlank { ContentStrings.topic },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        AppMetadataLoadState(
            isLoading = isDetailLoading,
            errorMessage = detailErrorMessage,
            hasContent = detail != null,
            onRetry = onRetryDetail,
            loadingTag = TOPIC_DETAIL_LOADING_TAG,
            errorTag = TOPIC_DETAIL_ERROR_TAG,
            retryTag = TOPIC_DETAIL_RETRY_TAG,
        )
        if (detail != null) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.Space24),
                verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
            ) {
                TopicStat(
                    label = ContentStrings.followers,
                    value = formatTopicCount(detail.followersCount.toString()),
                )
                TopicStat(
                    label = ContentStrings.questionsAsked,
                    value = formatTopicCount(detail.questionsCount.toString()),
                )
                TopicStat(
                    label = ContentStrings.views,
                    value = detail.totalPv.takeIf(String::isNotBlank)?.let(::formatTopicCount) ?: "—",
                )
                TopicStat(
                    label = ContentStrings.discussion,
                    value = detail.discussCount.takeIf(String::isNotBlank)?.let(::formatTopicCount) ?: "—",
                )
            }
        }
        detail?.excerpt?.takeIf(String::isNotBlank)?.let { introduction ->
            TopicIntroduction(
                introduction = introduction,
                isExpanded = isIntroductionExpanded,
                onExpandedChange = onIntroductionExpandedChange,
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            val isFollowing = detail?.isFollowing == true
            AppButton(
                onClick = { detail?.let { onFollowingChange(!it.isFollowing) } },
                enabled = detail != null && !isFollowingChanging && !isDetailLoading,
                modifier =
                    Modifier
                        .width(IntrinsicSize.Max)
                        .testTag(TOPIC_FOLLOW_BUTTON_TAG)
                        .semantics { selected = isFollowing },
                containerColor = if (isFollowing) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.primary
                },
                contentColor = if (isFollowing) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onPrimary
                },
            ) {
                if (isFollowingChanging) {
                    AppSpinner()
                } else {
                    Text(if (isFollowing) ContentStrings.following else ContentStrings.followTopic)
                }
            }
            AppOutlinedButton(
                onClick = onWritePin,
                enabled = detail?.topicId != null,
                modifier = Modifier.width(IntrinsicSize.Max).testTag(TOPIC_WRITE_PIN_BUTTON_TAG),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Text(ContentStrings.writePin)
            }
        }
    }
}

@Composable
private fun TopicStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TopicIntroduction(
    introduction: String,
    isExpanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    var canCollapse by remember(introduction) { mutableStateOf(false) }
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clipToBounds()
                .animateContentSize(
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                ),
    ) {
        Text(
            text = introduction,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (isExpanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Clip,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (canCollapse) Modifier.padding(bottom = 56.dp) else Modifier),
            onTextLayout = { result ->
                canCollapse = result.lineCount > 3 || result.hasVisualOverflow
            },
        )
        if (canCollapse && !isExpanded) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(88.dp)
                        .blur(12.dp)
                        .background(
                            brush =
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        surfaceColor.copy(alpha = 0.7f),
                                        surfaceColor,
                                    ),
                                ),
                        ),
            )
        }
        if (canCollapse) {
            AppTextButton(
                onClick = { onExpandedChange(!isExpanded) },
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(y = 4.dp)
                        .padding(end = 4.dp)
                        .testTag(TOPIC_INTRODUCTION_TOGGLE_TAG),
            ) {
                AppIcon(
                    imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                )
                Spacer(Modifier.width(4.dp))
                Text(if (isExpanded) ContentStrings.collapseDescription else ContentStrings.expandDescription)
            }
        }
    }
}
