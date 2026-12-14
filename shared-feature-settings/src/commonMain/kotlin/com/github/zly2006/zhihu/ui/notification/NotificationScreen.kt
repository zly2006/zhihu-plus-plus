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

package com.github.zly2006.zhihu.ui.notification

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.data.MobileNotificationTimelineItem
import com.github.zly2006.zhihu.i18n.NotificationsStrings
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberNotificationEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberNotificationSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppBottomSheet
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppPageTitleBar
import com.github.zly2006.zhihu.ui.components.AppPullToRefreshBox
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.SettingsContent
import com.github.zly2006.zhihu.ui.components.appGroupedPageBackground
import com.github.zly2006.zhihu.ui.components.appPageTitleBarScroll
import com.github.zly2006.zhihu.ui.components.rememberAppBottomSheetState
import com.github.zly2006.zhihu.ui.components.rememberAppPageTitleBarScrollState
import com.github.zly2006.zhihu.ui.messaging.NotificationConversationRow
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.viewmodel.messaging.ConversationViewModel
import com.github.zly2006.zhihu.viewmodel.messaging.ConversationViewModel.ConversationAction
import com.github.zly2006.zhihu.viewmodel.notification.shouldShowNotification
import kotlinx.coroutines.launch

const val NOTIFICATION_SCREEN_BACK_BUTTON_TAG = "notification_screen_back_button"

/** 分类显示与自动已读由通知偏好控制，刷新不能改变默认开关。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationScreen() {
    val titleBarScrollState = rememberAppPageTitleBarScrollState()
    val background = appGroupedPageBackground()
    val navigator = LocalNavigator.current
    val settingsStore = rememberNotificationSettingsStore()
    val accountStore = rememberZhihuAccountStore()
    val accountClient = accountStore.client
    var markingAllRead by remember(accountClient) { mutableStateOf(false) }
    var conversationActionsFor by remember(accountClient) { mutableStateOf<MobileNotificationTimelineItem?>(null) }
    var deletingConversation by remember(accountClient) { mutableStateOf<MobileNotificationTimelineItem?>(null) }
    val viewModel = viewModel { ConversationViewModel() }
    val environment = rememberNotificationEnvironment(settingsStore)
    val coroutineScope = rememberAccountCoroutineScope()
    val userMessages = rememberUserMessageSink()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow
        .collectAsState()
    val resumed = lifecycleState == Lifecycle.State.RESUMED
    val listState = rememberLazyListState()

    LaunchedEffect(viewModel, accountClient, resumed) {
        if (resumed) viewModel.resume(environment)
    }

    AppScaffold(
        modifier = Modifier.fillMaxSize().appPageTitleBarScroll(titleBarScrollState),
        containerColor = background,
        topBar = {
            AppPageTitleBar(
                title = ReaderStrings.notifications,
                onBack = navigator.onNavigateBack,
                backTag = NOTIFICATION_SCREEN_BACK_BUTTON_TAG,
                scrollState = titleBarScrollState,
                actions = {
                    if (viewModel.unreadCount > 0 || markingAllRead) {
                        AppIconButton(
                            enabled = !markingAllRead,
                            onClick = {
                                if (!markingAllRead && accountStore.client === accountClient) {
                                    markingAllRead = true
                                    coroutineScope.launch {
                                        try {
                                            val succeeded = viewModel.markAllAsRead(environment)
                                            if (accountStore.client === accountClient) {
                                                userMessages.showMessage(if (succeeded) NotificationsStrings.markCategoriesReadSuccess else NotificationsStrings.markCategoriesReadPartial)
                                            }
                                        } finally {
                                            markingAllRead = false
                                        }
                                    }
                                }
                            },
                        ) {
                            AppIcon(Icons.Default.MarkChatRead, contentDescription = NotificationsStrings.markCategoriesRead)
                        }
                    }
                    AppIconButton(onClick = { navigator.onNavigate(Notification.NotificationSettings()) }) {
                        AppIcon(Icons.Default.Settings, contentDescription = NotificationsStrings.settingsTitle)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            )
        },
    ) { paddingValues ->
        AppPullToRefreshBox(
            isRefreshing = viewModel.isRefreshingByUser,
            refreshEnabled = !viewModel.isLoading,
            onRefresh = { viewModel.refreshByUser(environment) },
            modifier = Modifier.fillMaxSize().consumeWindowInsets(paddingValues),
            contentPadding = notificationListPadding(paddingValues),
            scrollState = listState,
        ) { contentPadding ->
            PaginatedList(
                contentPadding = contentPadding,
                items = viewModel.allData.filter(settingsStore::shouldShowNotification),
                canAutoLoadMore = resumed && viewModel.hasNextPage,
                onLoadMore = { viewModel.loadNextPage(environment) },
                emptyTitle = NotificationsStrings.empty,
                showEndOfList = false,
                isEnd = { viewModel.isEnd },
                isLoading = { viewModel.isLoading },
                loadError = { viewModel.errorMessage },
                onRetry = { viewModel.retry(environment) },
                modifier = Modifier.fillMaxSize().testTag("notification_list"),
                listState = listState,
                key = { it.stableId },
                topContent = {
                    item(key = "notification_categories") {
                        SettingsContent {
                            NotificationCategoryGroup(
                                unreadCounts = viewModel.categoryUnreadCounts,
                                invitation = viewModel.invitation,
                                showUnreadBadges = settingsStore.getUnreadBadgeEnabled(),
                                onCategoryClick = { navigator.onNavigate(Notification.Entry(it.entryName, title = "")) },
                                onInvitationClick = { navigator.onNavigate(Notification.Invitations) },
                            )
                        }
                    }
                },
            ) { notification ->
                SettingsContent {
                    NotificationConversationRow(
                        notification,
                        showUnreadBadge = settingsStore.getUnreadBadgeEnabled(),
                        onOpenActions = if (!viewModel.isConversationActionPending &&
                            (notification.canPinConversation || notification.canMuteConversation || notification.canDeleteConversation)
                        ) {
                            { if (accountStore.client === accountClient) conversationActionsFor = notification }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
    conversationActionsFor?.let { selection ->
        val target = viewModel.allData.firstOrNull { it.stableId == selection.stableId && it.id == selection.id } ?: return@let
        val sheetState = rememberAppBottomSheetState(skipPartiallyExpanded = true)
        var pendingAction by remember(target.stableId) { mutableStateOf<Pair<ConversationAction, MobileNotificationTimelineItem>?>(null) }
        val enabled = !viewModel.isConversationActionPending && pendingAction == null
        AppBottomSheet(
            onDismissRequest = { conversationActionsFor = null },
            modifier = Modifier.testTag("notification_message_actions_${target.stableId}"),
            sheetState = sheetState,
            title = NotificationsStrings.privateConversationActions,
        ) {
            if (target.canPinConversation) {
                AppDropdownMenuItem(
                    text = { Text(if (target.actionInfo?.isTop == true) NotificationsStrings.privateConversationUnpin else NotificationsStrings.privateConversationPin) },
                    onClick = { pendingAction = ConversationAction.Pin to target },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                )
            }
            if (target.canMuteConversation) {
                AppDropdownMenuItem(
                    text = { Text(if (target.actionInfo?.muteStatus == true) NotificationsStrings.privateConversationUnmute else NotificationsStrings.privateConversationMute) },
                    onClick = { pendingAction = ConversationAction.Mute to target },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                )
            }
            if (target.canDeleteConversation) {
                AppDropdownMenuItem(
                    text = { Text(NotificationsStrings.privateDeleteConversation) },
                    onClick = { pendingAction = ConversationAction.Delete to target },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                )
            }
        }
        LaunchedEffect(pendingAction, sheetState) {
            val (action, notification) = pendingAction ?: return@LaunchedEffect
            try {
                if (sheetState.hide() && accountStore.client === accountClient) {
                    conversationActionsFor = null
                    if (action == ConversationAction.Delete) {
                        deletingConversation = notification
                    } else {
                        coroutineScope.launch {
                            if (!viewModel.changeConversation(notification, environment, action) && accountStore.client === accountClient) {
                                userMessages.showMessage(if (action == ConversationAction.Pin) NotificationsStrings.privateConversationPinFailed else NotificationsStrings.privateConversationMuteFailed)
                            }
                        }
                    }
                }
            } finally {
                pendingAction = null
            }
        }
    }
    deletingConversation?.let { target ->
        AppDialog(
            title = NotificationsStrings.privateDeleteConversationTitle,
            summary = NotificationsStrings.privateDeleteConversationSummary,
            confirmText = NotificationsStrings.privateDeleteConversation,
            dismissText = NotificationsStrings.cancel,
            destructive = true,
            confirmEnabled = !viewModel.isConversationActionPending,
            onDismissRequest = { if (viewModel.deletingConversationId == null) deletingConversation = null },
            onConfirm = {
                if (!viewModel.isConversationActionPending && accountStore.client === accountClient) {
                    coroutineScope.launch {
                        val succeeded = viewModel.deleteConversation(target, environment)
                        if (accountStore.client !== accountClient) return@launch
                        if (succeeded) {
                            deletingConversation = null
                        } else {
                            userMessages.showMessage(viewModel.mutationError ?: NotificationsStrings.privateDeleteConversationFailed)
                        }
                    }
                }
            },
        )
    }
}
