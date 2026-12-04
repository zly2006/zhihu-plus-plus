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
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.data.HISTORY_RECORDING_ENABLED_KEY
import com.github.zly2006.zhihu.data.HistoryType
import com.github.zly2006.zhihu.i18n.AccountStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.reading.RegisterReadingQueueSource
import com.github.zly2006.zhihu.runtime.data.localHistoryStorage
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppEmptyState
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.FeedCard
import com.github.zly2006.zhihu.ui.components.FeedPullToRefresh
import com.github.zly2006.zhihu.ui.components.HistoryScaffold
import com.github.zly2006.zhihu.ui.components.HistorySelectAction
import com.github.zly2006.zhihu.ui.components.HistorySelectableRow
import com.github.zly2006.zhihu.ui.components.HistorySelectionBar
import com.github.zly2006.zhihu.ui.components.HistoryTypeBadge
import com.github.zly2006.zhihu.ui.components.HistoryTypeFilterRow
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.emptyRefreshViewport
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.platform.PlatformBackHandler
import com.github.zly2006.zhihu.viewmodel.feed.HistoryViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

const val LEGACY_LOCAL_HISTORY_BACK_BUTTON_TAG = "legacy_local_history_back_button"
const val LEGACY_LOCAL_HISTORY_SCREEN_TAG = "legacy_local_history_screen"
const val LEGACY_LOCAL_HISTORY_LIST_TAG = "legacy_local_history_list"

@Composable
internal fun LocalHistoryContent() {
    val navigator = LocalNavigator.current
    val model: HistoryViewModel = viewModel { HistoryViewModel { localHistoryStorage } }
    val environment = rememberPageEnvironment(allowGuestAccess = true)
    val messages = rememberUserMessageSink()
    val scope = rememberCoroutineScope()
    val layoutDirection = LocalLayoutDirection.current
    val settings = rememberSettingsStore()
    val storage = localHistoryStorage
    var recordingEnabled by rememberObservedSetting(settings, HISTORY_RECORDING_ENABLED_KEY) { getBoolean(HISTORY_RECORDING_ENABLED_KEY, true) }
    val listState = rememberLazyListState()
    var selectedType by rememberSaveable { mutableStateOf<String?>(null) }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedKeys by rememberSaveable(
        stateSaver = Saver<Set<String>, Array<String>>(
            save = { it.toTypedArray() },
            restore = { it.toSet() },
        ),
    ) { mutableStateOf(emptySet()) }
    var showDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val items = if (selectedType == null) model.displayItems else model.displayItems.filter { it.historyType == selectedType }
    val visibleKeys = items.mapTo(linkedSetOf()) { it.stableKey }
    val allSelected = visibleKeys.isNotEmpty() && visibleKeys.all { it in selectedKeys }
    val pageTurnTarget = rememberPageTurnTarget(listState, enabled = !selectionMode && recordingEnabled && !showDelete && !deleting)

    if (recordingEnabled) RegisterReadingQueueSource(sourceId = "history:local", items = model.displayItems)
    LaunchedEffect(model, recordingEnabled) { model.refresh(environment) }
    val loadedKeys = model.displayItems.mapTo(hashSetOf()) { it.stableKey }
    LaunchedEffect(loadedKeys, model.isLoading, deleting) {
        if (!model.isLoading && !deleting) selectedKeys = selectedKeys.intersect(loadedKeys)
    }
    val exitSelection = {
        if (!deleting) {
            selectionMode = false
            selectedKeys = emptySet()
        }
    }
    PlatformBackHandler(enabled = deleting || (selectionMode && !showDelete), onBack = exitSelection)

    HistoryScaffold(
        title = AccountStrings.historyLocalTitle,
        selectedCount = selectedKeys.size.takeIf { selectionMode },
        onBack = if (selectionMode || deleting) exitSelection else navigator.onNavigateBack,
        backTag = LEGACY_LOCAL_HISTORY_BACK_BUTTON_TAG,
        modifier = Modifier.testTag(LEGACY_LOCAL_HISTORY_SCREEN_TAG),
        actions = {
            AppTextButton(text = if (recordingEnabled) AccountStrings.historyStopRecording else AccountStrings.historyStartRecording, onClick = {
                if (!deleting) {
                    val enabled = !recordingEnabled
                    storage.setRecordingEnabled(enabled)
                    recordingEnabled = enabled
                }
            }, enabled = !deleting, modifier = Modifier.testTag("local_history_recording_toggle"))
            HistorySelectAction(selectionMode, {
                if (!deleting) {
                    selectionMode = !selectionMode
                    selectedKeys = emptySet()
                }
            }, enabled = !deleting)
        },
        bottomBar = {
            if (selectionMode) {
                HistorySelectionBar(
                    selectedKeys.size,
                    visibleKeys.size,
                    allSelected,
                    onSelectAll = { if (!deleting) selectedKeys = if (allSelected) selectedKeys - visibleKeys else selectedKeys + visibleKeys },
                    onDelete = { if (!deleting) showDelete = true },
                    enabled = !deleting,
                )
            }
        },
    ) { padding ->
        val showEmptyState = items.isEmpty() && !model.isLoading && model.errorMessage == null
        FeedPullToRefresh(model, environment, padding = padding, scrollState = listState.takeUnless { showEmptyState }) { contentPadding ->
            Column(
                Modifier.fillMaxSize().padding(
                    start = contentPadding.calculateStartPadding(layoutDirection),
                    top = contentPadding.calculateTopPadding(),
                    end = contentPadding.calculateEndPadding(layoutDirection),
                ),
            ) {
                if (!recordingEnabled) Text(AccountStrings.historyLocalStopped, modifier = Modifier.padding(AppDimens.PageHorizontalPadding))
                HistoryTypeFilterRow(selectedType, model.displayItems.mapNotNullTo(linkedSetOf()) { it.historyType }, {
                    if (!deleting) {
                        selectedType = it
                        listState.requestScrollToItem(0)
                    }
                }, enabled = !deleting)
                if (showEmptyState) {
                    AppEmptyState(
                        AccountStrings.historyLocalEmpty,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(bottom = contentPadding.calculateBottomPadding())
                            .emptyRefreshViewport(),
                        icon = Icons.Default.History,
                    )
                } else {
                    PaginatedList(
                        items = items,
                        listState = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .pageTurnViewportWithGuide(pageTurnTarget, PaddingValues(bottom = padding.calculateBottomPadding()))
                            .testTag(LEGACY_LOCAL_HISTORY_LIST_TAG),
                        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                        onLoadMore = {},
                        isEnd = { true },
                        isLoading = { model.isLoading },
                        loadError = { model.errorMessage },
                        onRetry = { if (!deleting) model.refresh(environment) },
                        key = { it.stableKey },
                    ) { item ->
                        val selected = item.stableKey in selectedKeys
                        val toggle = {
                            if (!deleting) selectedKeys = if (item.stableKey in selectedKeys) selectedKeys - item.stableKey else selectedKeys + item.stableKey
                        }
                        val card: @Composable () -> Unit = {
                            FeedCard(
                                item,
                                readingQueueSourceId = "history:local".takeUnless { selectionMode },
                                titleTrailingContent = { HistoryTypeBadge(item.historyType, item.titleBadges) },
                                previewActionLabel = (if (selected) AccountStrings.historyDeselectItem else AccountStrings.historySelectItem).takeIf { selectionMode },
                                previewActionEnabled = !deleting,
                                onClick = if (selectionMode) {
                                    ({ _, _ -> toggle() })
                                } else if (deleting) {
                                    ({ _, _ -> })
                                } else {
                                    null
                                },
                                menuItems = { dismiss ->
                                    AppDropdownMenuItem(text = { Text(AccountStrings.historyDeleteItem) }, enabled = !deleting, onClick = {
                                        if (!deleting) {
                                            deleting = true
                                            dismiss()
                                            scope.launch {
                                                try {
                                                    model.removeItems(setOf(item.stableKey))
                                                    selectedKeys = selectedKeys - item.stableKey
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    messages.showShortMessage(AccountStrings.deleteFailedDetail(e.message))
                                                } finally {
                                                    deleting = false
                                                }
                                            }
                                        }
                                    })
                                },
                            )
                        }
                        if (selectionMode) {
                            HistorySelectableRow(
                                selected,
                                toggle,
                                card,
                                itemTitle = item.title,
                                itemSummary = item.summary.takeIf { item.historyType == HistoryType.PIN },
                                enabled = !deleting,
                            )
                        } else {
                            card()
                        }
                    }
                }
            }
        }
    }
    if (showDelete) {
        AppDialog(
            title = AccountStrings.historyDeleteLocalTitle(selectedKeys.size),
            summary = AccountStrings.historyDeleteLocalSummary,
            confirmText = AccountStrings.delete,
            dismissText = AccountStrings.cancel,
            destructive = true,
            confirmEnabled = !deleting && selectedKeys.isNotEmpty(),
            onDismissRequest = { showDelete = false },
            onDismiss = { showDelete = false },
            onConfirm = {
                if (!deleting && selectedKeys.isNotEmpty()) {
                    val keys = selectedKeys
                    deleting = true
                    showDelete = false
                    scope.launch {
                        try {
                            model.removeItems(keys)
                            selectionMode = false
                            selectedKeys = emptySet()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            messages.showShortMessage(AccountStrings.deleteFailedDetail(e.message))
                        } finally {
                            deleting = false
                        }
                    }
                }
            },
        )
    }
}
