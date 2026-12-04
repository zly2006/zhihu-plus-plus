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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.data.HistoryType
import com.github.zly2006.zhihu.i18n.AccountStrings
import com.github.zly2006.zhihu.navigation.HistoryRoute
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.requestLoginNavigation
import com.github.zly2006.zhihu.reading.RegisterReadingQueueSource
import com.github.zly2006.zhihu.runtime.data.localHistoryStorage
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppEmptyState
import com.github.zly2006.zhihu.ui.components.AppMoreMenu
import com.github.zly2006.zhihu.ui.components.AppOutlinedButton
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.FeedCard
import com.github.zly2006.zhihu.ui.components.FeedPullToRefresh
import com.github.zly2006.zhihu.ui.components.HistoryScaffold
import com.github.zly2006.zhihu.ui.components.HistorySelectAction
import com.github.zly2006.zhihu.ui.components.HistorySelectableRow
import com.github.zly2006.zhihu.ui.components.HistorySelectionBar
import com.github.zly2006.zhihu.ui.components.HistoryTypeBadge
import com.github.zly2006.zhihu.ui.components.HistoryTypeFilterRow
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.platform.PlatformBackHandler
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.ui.state.rememberAccountUiState
import com.github.zly2006.zhihu.viewmodel.feed.OnlineHistoryViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

const val ONLINE_HISTORY_OVERFLOW_TAG = "online_history_overflow"
const val ONLINE_HISTORY_BACK_TAG = "online_history_back"
const val ONLINE_HISTORY_GUEST_TAG = "online_history_guest"
const val ONLINE_HISTORY_CLEARING_TAG = "online_history_clearing"
const val HISTORY_RECORDING_TOGGLE_TAG = "history_recording_toggle"

/** 主分页与普通路由共用；作为主分页时 [innerPadding] 的底部留给主底栏。 */
@Composable
fun OnlineHistoryScreen(
    isActive: Boolean = true,
    onBack: (() -> Unit)? = null,
    scrollToTopTrigger: Int = 0,
    innerPadding: PaddingValues = PaddingValues(0.dp),
) {
    val navigator = LocalNavigator.current
    val openLocalHistory = { navigator.onNavigate(HistoryRoute(local = true)) }
    val model: OnlineHistoryViewModel = viewModel { OnlineHistoryViewModel { localHistoryStorage } }
    val account by rememberAccountUiState()
    val environment = rememberPageEnvironment(allowGuestAccess = false)
    val accountClient = environment.httpClient()
    val userMessages = rememberUserMessageSink()
    val listState = rememberLazyListState()
    var cachedScrollToTopTrigger by remember { mutableIntStateOf(scrollToTopTrigger) }
    var selectedType by rememberSaveable { mutableStateOf<String?>(null) }
    key(account.login, account.id, accountClient) {
        val scope = rememberAccountCoroutineScope()
        var selectionMode by rememberSaveable(account.login, account.id, accountClient) { mutableStateOf(false) }
        var selectedKeys by rememberSaveable(
            account.login,
            account.id,
            accountClient,
            stateSaver = Saver<Set<String>, Array<String>>(
                save = { it.toTypedArray() },
                restore = { it.toSet() },
            ),
        ) { mutableStateOf(emptySet()) }
        var showActions by remember(account.login, account.id, accountClient) { mutableStateOf(false) }
        var showClear by remember(account.login, account.id, accountClient) { mutableStateOf(false) }
        var showDelete by remember(account.login, account.id, accountClient) { mutableStateOf(false) }
        var showDisable by remember(account.login, account.id, accountClient) { mutableStateOf(false) }
        var deleting by remember(account.login, account.id, accountClient) { mutableStateOf(false) }
        var clearing by remember(account.login, account.id, accountClient) { mutableStateOf(false) }
        val busy = deleting || clearing || model.isChangingRecording
        val items = if (selectedType == null) model.displayItems else model.displayItems.filter { it.historyType == selectedType }
        val visibleKeys = items.mapTo(linkedSetOf()) { it.stableKey }
        val allSelected = visibleKeys.isNotEmpty() && visibleKeys.all { it in selectedKeys }
        val pageTurnTarget = rememberPageTurnTarget(
            listState,
            enabled = isActive &&
                account.login &&
                model.recordingEnabled &&
                !selectionMode &&
                !busy &&
                !showActions &&
                !showClear &&
                !showDelete &&
                !showDisable,
        )

        if (isActive && account.login && model.recordingEnabled) {
            RegisterReadingQueueSource(sourceId = "history:online", items = model.displayItems)
        }
        LaunchedEffect(account.login, account.id, accountClient) {
            showActions = false
            showClear = false
            showDelete = false
            showDisable = false
            if (account.login) {
                model.loadFor(environment, account.id)
                try {
                    model.loadRecordingSetting(environment, account.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    userMessages.showShortMessage(AccountStrings.historyRecordingLoadFailed(e.message))
                }
            } else {
                model.clearForGuest()
            }
        }
        val loadedKeys = model.displayItems.mapTo(hashSetOf()) { it.stableKey }
        LaunchedEffect(loadedKeys, model.isLoading) {
            if (!model.isLoading) selectedKeys = selectedKeys.intersect(loadedKeys)
        }
        val exitSelection = {
            selectionMode = false
            selectedKeys = emptySet()
        }
        PlatformBackHandler(enabled = isActive && selectionMode && !showActions && !showClear && !showDelete && !showDisable && !busy, onBack = exitSelection)
        LaunchedEffect(scrollToTopTrigger, isActive) {
            val action = topLevelReselectAction(
                triggerDelta = scrollToTopTrigger - cachedScrollToTopTrigger,
                isAtTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0,
            )
            if (isActive && account.login && model.recordingEnabled && !selectionMode && !busy) {
                when (action) {
                    TopLevelReselectAction.Refresh -> model.refresh(environment)
                    TopLevelReselectAction.ScrollToTop -> listState.animateScrollToItem(0)
                    null -> {}
                }
            }
            cachedScrollToTopTrigger = scrollToTopTrigger
        }
        val layoutDirection = LocalLayoutDirection.current

        HistoryScaffold(
            title = AccountStrings.historyOnlineTitle,
            selectedCount = selectedKeys.size.takeIf { selectionMode },
            onBack = if (selectionMode) exitSelection else onBack,
            backTag = ONLINE_HISTORY_BACK_TAG,
            actions = {
                if (account.login) {
                    HistorySelectAction(selectionMode, {
                        selectionMode = !selectionMode
                        selectedKeys = emptySet()
                    }, enabled = !busy && model.recordingEnabled)
                    AppMoreMenu(
                        expanded = isActive && showActions,
                        onExpand = { showActions = true },
                        onDismissRequest = { showActions = false },
                        contentDescription = AccountStrings.moreOptions,
                        modifier = Modifier.testTag(ONLINE_HISTORY_OVERFLOW_TAG),
                        menuModifier = Modifier.testTag("online_history_more_menu"),
                        enabled = !busy,
                    ) {
                        AppDropdownMenuItem(text = { Text(AccountStrings.historyViewLocalRecords) }, onClick = {
                            showActions = false
                            openLocalHistory()
                        })
                        AppDropdownMenuItem(text = { Text(AccountStrings.historyBulkDelete) }, enabled = !busy && model.recordingEnabled, onClick = {
                            showActions = false
                            selectedKeys = emptySet()
                            selectionMode = true
                        })
                        AppDropdownMenuItem(text = { Text(AccountStrings.historyClear) }, enabled = model.recordingEnabled, onClick = {
                            showActions = false
                            showClear = true
                        })
                        AppDropdownMenuItem(
                            modifier = Modifier.testTag(HISTORY_RECORDING_TOGGLE_TAG),
                            text = {
                                Text(
                                    if (model.recordingEnabled) {
                                        AccountStrings.historyDisable
                                    } else {
                                        AccountStrings.historyEnable
                                    },
                                )
                            },
                            onClick = {
                                showActions = false
                                if (model.recordingEnabled) {
                                    showDisable = true
                                } else {
                                    scope.launch {
                                        try {
                                            model.setRecordingEnabled(environment, true)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            userMessages.showShortMessage(AccountStrings.historyEnableFailed(e.message))
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            },
            bottomBar = {
                if (selectionMode) {
                    Box(Modifier.padding(bottom = innerPadding.calculateBottomPadding())) {
                        HistorySelectionBar(
                            selectedKeys.size,
                            visibleKeys.size,
                            allSelected,
                            onSelectAll = { selectedKeys = if (allSelected) selectedKeys - visibleKeys else selectedKeys + visibleKeys },
                            onDelete = { showDelete = true },
                            enabled = !busy,
                        )
                    }
                }
            },
        ) { scaffoldPadding ->
            val padding = PaddingValues(
                start = scaffoldPadding.calculateStartPadding(layoutDirection),
                top = scaffoldPadding.calculateTopPadding(),
                end = scaffoldPadding.calculateEndPadding(layoutDirection),
                bottom = maxOf(scaffoldPadding.calculateBottomPadding(), innerPadding.calculateBottomPadding()),
            )
            when {
                !account.login -> OnlineHistoryGuestContent(::requestLoginNavigation, openLocalHistory, Modifier.padding(padding))
                !model.recordingEnabled -> AppEmptyState(
                    title = AccountStrings.historyDisabled,
                    modifier = Modifier.fillMaxSize().padding(padding),
                    icon = Icons.Default.History,
                    action = {
                        AppButton(text = AccountStrings.historyEnableAction, enabled = !busy, onClick = {
                            scope.launch {
                                try {
                                    model.setRecordingEnabled(environment, true)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    userMessages.showShortMessage(AccountStrings.historyEnableFailed(e.message))
                                }
                            }
                        })
                    },
                )
                else -> FeedPullToRefresh(model, environment, padding = padding, scrollState = listState) { contentPadding ->
                    /** 底部留白交给列表，末卡可滚出底栏和刷新按钮的遮挡。 */
                    Column(
                        Modifier.fillMaxSize().padding(
                            start = contentPadding.calculateStartPadding(layoutDirection),
                            top = contentPadding.calculateTopPadding(),
                            end = contentPadding.calculateEndPadding(layoutDirection),
                        ),
                    ) {
                        if (clearing) OnlineHistoryClearingRow()
                        HistoryTypeFilterRow(selectedType, model.displayItems.mapNotNullTo(linkedSetOf()) { it.historyType }, {
                            selectedType = it
                            listState.requestScrollToItem(0)
                        }, enabled = !busy)
                        PaginatedList(
                            items = items,
                            listState = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .pageTurnViewportWithGuide(pageTurnTarget, PaddingValues(bottom = padding.calculateBottomPadding()))
                                .testTag("online_history_list"),
                            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                            onLoadMore = { if (!busy) model.loadMore(environment) },
                            isEnd = { model.isEnd },
                            isLoading = { model.isLoading },
                            loadError = { model.errorMessage },
                            onRetry = { if (!busy) model.retry(environment) },
                            key = { it.stableKey },
                        ) { item ->
                            val selected = item.stableKey in selectedKeys
                            val toggle = { selectedKeys = if (item.stableKey in selectedKeys) selectedKeys - item.stableKey else selectedKeys + item.stableKey }
                            val card: @Composable () -> Unit = {
                                FeedCard(
                                    item,
                                    readingQueueSourceId = "history:online".takeIf { isActive && !selectionMode },
                                    titleTrailingContent = { HistoryTypeBadge(item.historyType, item.titleBadges) },
                                    previewActionLabel = (if (selected) AccountStrings.historyDeselectItem else AccountStrings.historySelectItem).takeIf { selectionMode },
                                    previewActionEnabled = !selectionMode || !busy,
                                    onClick = if (selectionMode) ({ _, _ -> if (!busy) toggle() }) else null,
                                    menuItems = { dismiss ->
                                        AppDropdownMenuItem(text = { Text(AccountStrings.historyDeleteItem) }, enabled = !busy, onClick = {
                                            dismiss()
                                            scope.launch {
                                                deleting = true
                                                try {
                                                    if (model.deleteItems(environment, setOf(item.stableKey))) userMessages.showShortMessage(AccountStrings.deleted)
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    userMessages.showShortMessage(AccountStrings.deleteFailedDetail(e.message))
                                                } finally {
                                                    if (environment.httpClient() === accountClient && model.accountId == account.id) deleting = false
                                                }
                                            }
                                        })
                                    },
                                )
                            }
                            if (selectionMode) {
                                HistorySelectableRow(
                                    selected,
                                    { if (!busy) toggle() },
                                    card,
                                    itemTitle = item.title,
                                    itemSummary = item.summary.takeIf { item.historyType == HistoryType.PIN },
                                    enabled = !busy,
                                )
                            } else {
                                card()
                            }
                        }
                    }
                }
            }
        }
        if (isActive && showDisable) {
            AppDialog(
                title = AccountStrings.historyConfirmDisable,
                summary = AccountStrings.historyDisableSummary,
                confirmText = AccountStrings.historyConfirmDisable,
                dismissText = AccountStrings.cancel,
                destructive = true,
                confirmEnabled = !busy,
                onDismissRequest = { showDisable = false },
                onDismiss = { showDisable = false },
                onConfirm = {
                    showDisable = false
                    scope.launch {
                        try {
                            if (model.setRecordingEnabled(environment, false)) {
                                selectionMode = false
                                selectedKeys = emptySet()
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            userMessages.showShortMessage(AccountStrings.historyDisableFailed(e.message))
                        }
                    }
                },
            )
        }
        if (isActive && showClear) {
            AppDialog(
                title = AccountStrings.historyConfirmClearTitle,
                summary = AccountStrings.historyClearSummary,
                confirmText = AccountStrings.historyClearConfirm,
                dismissText = AccountStrings.notNow,
                destructive = true,
                confirmEnabled = !busy,
                onDismissRequest = { showClear = false },
                onDismiss = { showClear = false },
                onConfirm = {
                    showClear = false
                    scope.launch {
                        clearing = true
                        try {
                            if (model.clearAllHistory(environment)) selectedKeys = emptySet()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            userMessages.showShortMessage(AccountStrings.clearFailedDetail(e.message))
                        } finally {
                            if (environment.httpClient() === accountClient && model.accountId == account.id) clearing = false
                        }
                    }
                },
            )
        }
        if (isActive && showDelete) {
            AppDialog(
                title = AccountStrings.historyDeleteSelectedTitle(selectedKeys.size),
                summary = AccountStrings.historyDeleteSelectedSummary,
                confirmText = AccountStrings.delete,
                dismissText = AccountStrings.cancel,
                destructive = true,
                confirmEnabled = !busy && selectedKeys.isNotEmpty(),
                onDismissRequest = { showDelete = false },
                onDismiss = { showDelete = false },
                onConfirm = {
                    showDelete = false
                    val keys = selectedKeys
                    scope.launch {
                        deleting = true
                        try {
                            if (model.deleteItems(environment, keys)) {
                                selectedKeys = emptySet()
                                selectionMode = false
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            userMessages.showShortMessage(AccountStrings.deleteFailedDetail(e.message))
                        } finally {
                            if (environment.httpClient() === accountClient && model.accountId == account.id) deleting = false
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun OnlineHistoryClearingRow() {
    val skin = LocalAppSkinTokens.current
    Row(Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space8).testTag(ONLINE_HISTORY_CLEARING_TAG), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12), verticalAlignment = Alignment.CenterVertically) {
        AppSpinner(size = AppDimens.InlineSpinnerSize)
        Text(AccountStrings.historyClearing, style = skin.body2, color = skin.onSurfaceVariantSummary)
    }
}

@Composable
private fun OnlineHistoryGuestContent(onLogin: () -> Unit, onOpenLocalHistory: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag(ONLINE_HISTORY_GUEST_TAG)) {
        AppEmptyState(
            AccountStrings.historySignInTitle,
            description = AccountStrings.historySignInSummary,
            icon = Icons.Default.History,
            action = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(AppDimens.Space8)) {
                    AppButton(text = AccountStrings.signInZhihu, onClick = onLogin)
                    AppOutlinedButton(text = AccountStrings.historyViewLocal, onClick = onOpenLocalHistory)
                }
            },
        )
    }
}
