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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastJoinToString
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.export.rememberCollectionExportEnvironment
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.CollectionAnswerNavigator
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.platform.isArticleHtmlExportSupported
import com.github.zly2006.zhihu.reading.RegisterReadingQueueSource
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppCard
import com.github.zly2006.zhihu.ui.components.AppCheckbox
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppLinearProgress
import com.github.zly2006.zhihu.ui.components.AppLinearProgressIndeterminate
import com.github.zly2006.zhihu.ui.components.AppMoreMenu
import com.github.zly2006.zhihu.ui.components.AppPageTitleBar
import com.github.zly2006.zhihu.ui.components.AppPullToRefreshBox
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.FeedCard
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.ProgressIndicatorFooter
import com.github.zly2006.zhihu.ui.components.appPageTitleBarScroll
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberAppPageTitleBarScrollState
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.platform.PlatformBackHandler
import com.github.zly2006.zhihu.util.formatFullDateTime
import com.github.zly2006.zhihu.viewmodel.CollectionContentViewModel
import com.github.zly2006.zhihu.viewmodel.CollectionHtmlExportDialogState
import com.github.zly2006.zhihu.viewmodel.CollectionItem
import com.github.zly2006.zhihu.viewmodel.PageEnvironment

const val COLLECTION_CONTENT_TITLE_TAG = "collection_content_title"
const val COLLECTION_CONTENT_BACK_BUTTON_TAG = "collection_content_back_button"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionContentScreen(
    collectionId: String,
) {
    val navigator = LocalNavigator.current
    val screenViewModel = viewModel { CollectionContentViewModel(collectionId, retainPagingOnRefreshFailure = true) }
    val collectionEnvironment = rememberPageEnvironment(allowGuestAccess = false)
    val exportEnvironment = rememberCollectionExportEnvironment()
    val listState = rememberLazyListState()
    val titleBarScrollState = rememberAppPageTitleBarScrollState()
    var showActionsMenu by remember { mutableStateOf(false) }
    var showExportOptionsDialog by remember { mutableStateOf(false) }
    val pageTurnTarget = rememberPageTurnTarget(
        listState = listState,
        enabled = !showActionsMenu &&
            !showExportOptionsDialog &&
            screenViewModel.exportDialogState == null,
    )

    LaunchedEffect(screenViewModel) {
        if (screenViewModel.allData.isEmpty()) {
            screenViewModel.refresh(collectionEnvironment)
        }
    }

    PlatformBackHandler(enabled = showActionsMenu) {
        showActionsMenu = false
    }

    PlatformBackHandler(enabled = showExportOptionsDialog) {
        showExportOptionsDialog = false
    }

    AppScaffold(
        modifier = Modifier.fillMaxSize().appPageTitleBarScroll(titleBarScrollState),
        topBar = {
            AppPageTitleBar(
                title = screenViewModel.title,
                titleTag = COLLECTION_CONTENT_TITLE_TAG,
                onBack = navigator.onNavigateBack,
                backTag = COLLECTION_CONTENT_BACK_BUTTON_TAG,
                scrollState = titleBarScrollState,
                actions = {
                    if (isArticleHtmlExportSupported) {
                        AppMoreMenu(
                            expanded = showActionsMenu,
                            onExpand = { showActionsMenu = true },
                            onDismissRequest = { showActionsMenu = false },
                            contentDescription = ContentStrings.more,
                            enabled = screenViewModel.exportDialogState?.isCompleted != false,
                            modifier = Modifier.testTag("collection_content_more_button"),
                            menuModifier = Modifier.testTag("collection_content_more_menu"),
                        ) {
                            AppDropdownMenuItem(
                                modifier = Modifier.testTag("collection_content_export_action"),
                                text = ContentStrings.exportAllHtml,
                                enabled = screenViewModel.exportDialogState?.isCompleted != false,
                                onClick = {
                                    showActionsMenu = false
                                    showExportOptionsDialog = true
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (showExportOptionsDialog) {
            CollectionHtmlExportOptionsDialog(
                onDismiss = { showExportOptionsDialog = false },
                onConfirm = { includeImages ->
                    showExportOptionsDialog = false
                    screenViewModel.exportAllToHtmlZip(
                        environment = collectionEnvironment,
                        exportEnvironment = exportEnvironment,
                        includeImages = includeImages,
                    )
                },
            )
        }
        screenViewModel.exportDialogState?.let { state ->
            CollectionHtmlExportDialog(
                state = state,
                onDismiss = screenViewModel::dismissExportDialog,
            )
        }
        AppPullToRefreshBox(
            isRefreshing = screenViewModel.isRefreshingPage && screenViewModel.collection != null,
            refreshEnabled = !screenViewModel.isLoading && screenViewModel.exportDialogState?.isCompleted != false,
            onRefresh = { screenViewModel.refresh(collectionEnvironment) },
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(bottom = LocalReadingPlayerOverlayPadding.current),
            scrollState = listState,
        ) { listPadding ->
            CollectionContentBody(
                viewModel = screenViewModel,
                environment = collectionEnvironment,
                collectionId = collectionId,
                modifier = Modifier.fillMaxSize().pageTurnViewportWithGuide(pageTurnTarget, PaddingValues()),
                listState = listState,
                contentPadding = listPadding,
                tagPrefix = "collection_content",
            )
        }
    }
}

/** 收藏分页同时提交原始项和卡片。随机浏览会重排卡片，重复项沿用首个匹配。 */
internal fun collectionItemsInDisplayOrder(
    display: List<FeedDisplayItem>,
    source: List<FeedDisplayItem>,
    items: List<CollectionItem>,
): List<CollectionItem> {
    val byItem = HashMap<FeedDisplayItem, CollectionItem>(source.size)
    for (index in source.indices.reversed()) byItem[source[index]] = items[index]
    return display.mapNotNull(byItem::get)
}

@Composable
internal fun CollectionContentBody(
    viewModel: CollectionContentViewModel,
    environment: PageEnvironment,
    collectionId: String,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    tagPrefix: String,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    displayItems: List<FeedDisplayItem> = viewModel.displayItems,
    header: @Composable () -> Unit = {},
) {
    val navigator = LocalNavigator.current
    val sharedData = environment.answerSwitchState
    val readingQueueSourceId = "collection:$collectionId:contents"
    RegisterReadingQueueSource(
        sourceId = readingQueueSourceId,
        items = displayItems,
    )

    val sourceItems = viewModel.displayItems
    val collectionItems = viewModel.allData

    PaginatedList(
        items = displayItems,
        onLoadMore = { viewModel.loadMore(environment) },
        isEnd = { viewModel.isEnd },
        isLoading = { viewModel.isLoading },
        loadError = { viewModel.errorMessage },
        onRetry = { viewModel.retry(environment) },
        listState = listState,
        modifier = modifier.testTag("${tagPrefix}_list"),
        contentPadding = contentPadding,
        footer = ProgressIndicatorFooter,
        topContent = {
            item(0) {
                header()
                val summary = listOfNotNull(
                    viewModel.collection?.itemCount?.let { ContentStrings.savedItemCount(it) },
                    viewModel.collection?.likeCount?.let { ContentStrings.upvoteCount(it) },
                    viewModel.collection?.commentCount?.let { ContentStrings.commentCount(it) },
                    viewModel.collection?.updatedTime?.let { ContentStrings.updatedAt(formatFullDateTime(it)) },
                ).fastJoinToString(" · ")
                if (summary.isNotBlank()) {
                    AppCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = AppDimens.Space16,
                                vertical = AppDimens.Space8,
                            ).testTag("${tagPrefix}_stats"),
                    ) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                horizontal = AppDimens.Space14,
                                vertical = AppDimens.Space10,
                            ),
                        )
                    }
                }
            }
        },
    ) { item ->
        FeedCard(
            item = item,
            readingQueueSourceId = readingQueueSourceId,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${tagPrefix}_item_${item.stableKey}"),
        ) { _, destination ->
            if (destination is Article && destination.type == ArticleType.Answer) {
                val index = displayItems.indexOf(item)
                val visibleCollectionItems = collectionItemsInDisplayOrder(displayItems, sourceItems, collectionItems)
                val nextItems = if (index >= 0) visibleCollectionItems.drop(index + 1) else emptyList()
                val previousItems = if (index > 0) visibleCollectionItems.take(index).reversed() else emptyList()
                sharedData.pendingNavigator = CollectionAnswerNavigator(
                    collectionId = collectionId,
                    collectionTitle = viewModel.title,
                    initialNextItems = nextItems,
                    initialPreviousItems = previousItems,
                    initialNextUrl = viewModel.nextPageUrl,
                    environment = environment,
                )
            }
            destination?.let(navigator.onNavigate)
        }
    }
}

@Composable
private fun CollectionHtmlExportOptionsDialog(
    onDismiss: () -> Unit,
    onConfirm: (Boolean) -> Unit,
) {
    var includeImages by remember { mutableStateOf(true) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ContentStrings.exportCollectionHtml) },
        text = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("collection_content_export_include_images")
                    .toggleable(value = includeImages, role = Role.Checkbox, onValueChange = { includeImages = it }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppCheckbox(
                    checked = includeImages,
                    onCheckedChange = null,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(ContentStrings.exportImagesSlower)
                    Spacer(modifier = Modifier.height(AppDimens.SettingTitleDescriptionSpacing))
                    Text(
                        text = ContentStrings.exportImagesHelp,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            AppTextButton(
                text = ContentStrings.startExport,
                onClick = { onConfirm(includeImages) },
                modifier = Modifier.testTag("collection_content_export_confirm"),
            )
        },
        dismissButton = {
            AppTextButton(
                text = ContentStrings.cancel,
                onClick = onDismiss,
                modifier = Modifier.testTag("collection_content_export_cancel"),
            )
        },
    )
}

@Composable
private fun CollectionHtmlExportDialog(
    state: CollectionHtmlExportDialogState,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = {
            if (state.isCompleted) {
                onDismiss()
            }
        },
        title = {
            Text(if (state.isCompleted) state.phaseText else ContentStrings.exportingCollection)
        },
        text = {
            androidx.compose.foundation.layout.Column {
                Text(state.phaseText)
                if (state.currentTitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(AppDimens.Space8))
                    Text(ContentStrings.exportCurrentItem(state.currentTitle))
                }
                Spacer(modifier = Modifier.height(AppDimens.Space12))
                if (state.isIndeterminate) {
                    AppLinearProgressIndeterminate(modifier = Modifier.fillMaxWidth())
                } else {
                    AppLinearProgress(
                        progress = state.progress,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(modifier = Modifier.height(AppDimens.Space12))
                Text(ContentStrings.exportResults(state.successCount, state.skippedCount, state.failedCount))
                state.resultMessage?.takeIf { it.isNotBlank() }?.let { message ->
                    Spacer(modifier = Modifier.height(AppDimens.Space12))
                    Text(message)
                }
                state.zipFilePath?.takeIf { state.delivery == null && it.isNotBlank() }?.let { zipFilePath ->
                    Spacer(modifier = Modifier.height(AppDimens.Space8))
                    Text(zipFilePath)
                }
            }
        },
        confirmButton = {
            if (state.isCompleted) {
                AppTextButton(
                    text = ContentStrings.confirm,
                    onClick = onDismiss,
                )
            }
        },
    )
}
