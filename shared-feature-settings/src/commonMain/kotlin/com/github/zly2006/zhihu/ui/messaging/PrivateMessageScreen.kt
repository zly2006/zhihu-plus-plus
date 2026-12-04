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

package com.github.zly2006.zhihu.ui.messaging

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.account.accountIdentityKey
import com.github.zly2006.zhihu.data.MobileNotificationAuthor
import com.github.zly2006.zhihu.data.ZhihuPrivateMessage
import com.github.zly2006.zhihu.i18n.AppLocale
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.i18n.NotificationsStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.navigation.WebPage
import com.github.zly2006.zhihu.navigation.resolveNavigationUrl
import com.github.zly2006.zhihu.notification.rememberNotificationSettingsStore
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberNotificationEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.LocalReadingPlayerOverlayPadding
import com.github.zly2006.zhihu.ui.commentSelectionWorkaround
import com.github.zly2006.zhihu.ui.components.AppBottomSheet
import com.github.zly2006.zhihu.ui.components.AppCheckbox
import com.github.zly2006.zhihu.ui.components.AppCompactTopBar
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppFilledTonalIconButton
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppPullToRefreshBox
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.AppTextField
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.ProgressIndicatorFooter
import com.github.zly2006.zhihu.ui.components.rememberAppBottomSheetState
import com.github.zly2006.zhihu.ui.components.rememberNavEntryOnTop
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.ui.platform.PlatformBackHandler
import com.github.zly2006.zhihu.ui.platform.rememberPlainTextClipboard
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.ui.state.rememberAccountUiState
import com.github.zly2006.zhihu.util.formatFullDateTime
import com.github.zly2006.zhihu.util.formatRelativeTime
import com.github.zly2006.zhihu.viewmodel.messaging.PrivateMessageViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Clock

const val PRIVATE_MESSAGE_BACK_BUTTON_TAG = "private_message_back_button"

internal enum class PrivateMessageAction { Delete, Withdraw, Copy, Select, Report }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateMessageScreen(destination: Notification.Message) {
    val navigator = LocalNavigator.current
    val accountStore = rememberZhihuAccountStore()
    val accountClient = accountStore.client
    val accountId = accountStore.session.accountIdentityKey() ?: "guest"
    val environment = rememberNotificationEnvironment(rememberNotificationSettingsStore())
    val viewModel = viewModel(key = "private_message_${destination.peerId}") {
        PrivateMessageViewModel(destination.peerId)
    }
    val peerName = viewModel.peer?.name?.ifBlank { destination.name } ?: destination.name
    val coroutineScope = rememberAccountCoroutineScope()
    val clipboard = rememberPlainTextClipboard()
    val userMessages = rememberUserMessageSink()
    val lifecycleOwner = LocalLifecycleOwner.current
    val selfAvatarUrl = rememberAccountUiState().value.avatarUrl.orEmpty()
    val listState = key(destination.peerId) { rememberLazyListState() }
    val drafts = rememberSaveable(
        destination.peerId,
        saver = mapSaver(
            save = { values: MutableMap<String, TextFieldState> -> values.mapValues { it.value.text.toString() }.filterValues { it.isNotEmpty() } },
            restore = { saved -> saved.mapValues { TextFieldState(it.value as String) }.toMutableMap() },
        ),
    ) { mutableMapOf<String, TextFieldState>() }
    val draft = drafts.getOrPut(accountId) { TextFieldState() }
    var nowEpochSeconds by remember { mutableLongStateOf(Clock.System.now().epochSeconds) }
    var messageActionsFor by remember(accountClient, destination.peerId) { mutableStateOf<ZhihuPrivateMessage?>(null) }
    var selectedIds by remember(accountClient, destination.peerId) { mutableStateOf<Set<String>?>(null) }
    var actionTargets by remember(accountClient, destination.peerId) { mutableStateOf<List<ZhihuPrivateMessage>?>(null) }
    var pendingAction by remember(accountClient, destination.peerId) { mutableStateOf(PrivateMessageAction.Delete) }
    val selfId = accountStore.session.profile
        ?.id
        .orEmpty()
    val selectionMode = selectedIds != null
    val selectedMessages = selectedIds?.let { ids -> viewModel.allData.filter { it.stableId in ids && it.canDelete } }.orEmpty()
    val reportUrl = privateMessageReportUrl(selectedMessages, destination.peerId, viewModel.peer, selfId)
    val onTop = rememberNavEntryOnTop()
    PlatformBackHandler(enabled = selectionMode && onTop && actionTargets == null && !viewModel.isMutating) { selectedIds = null }

    LaunchedEffect(viewModel, listState) {
        var previousLatestId = viewModel.allData.firstOrNull()?.stableId
        snapshotFlow { viewModel.allData.firstOrNull()?.stableId }.collect { latestId ->
            if (latestId != null && latestId != previousLatestId && !listState.isScrollInProgress) {
                // 倒序列表插入消息后可能已按 key 锚定旧首项；仍贴着旧最新消息才继续跟随底部。
                val anchoredToPreviousLatest = previousLatestId != null &&
                    listState.layoutInfo.visibleItemsInfo
                        .firstOrNull()
                        ?.key == previousLatestId &&
                    listState.firstVisibleItemScrollOffset == 0
                if (!listState.canScrollBackward || anchoredToPreviousLatest) {
                    listState.requestScrollToItem(0)
                }
            }
            previousLatestId = latestId
        }
    }

    LaunchedEffect(lifecycleOwner, destination.peerId, environment, accountClient) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            nowEpochSeconds = Clock.System.now().epochSeconds
            viewModel.loadFor(environment)
            while (true) {
                delay(PRIVATE_MESSAGE_POLL_INTERVAL_MILLIS)
                nowEpochSeconds = Clock.System.now().epochSeconds
                viewModel.refreshLatest(environment)
            }
        }
    }

    AppScaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            AppCompactTopBar(
                title = if (selectionMode) NotificationsStrings.privateSelectedCount(selectedMessages.size) else peerName.ifBlank { NotificationsStrings.privateTitle },
                onBack = { if (selectionMode) selectedIds = null else navigator.onNavigateBack() },
                backTag = PRIVATE_MESSAGE_BACK_BUTTON_TAG,
                centered = true,
                containerColor = MaterialTheme.colorScheme.surface,
            )
        },
        bottomBar = {
            if (selectionMode) {
                val skin = LocalAppSkinTokens.current
                Surface(color = skin.surface) {
                    Row(
                        Modifier
                            .navigationBarsPadding()
                            .imePadding()
                            .then(conversationColumnModifier)
                            .padding(vertical = AppDimens.Space4),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                    ) {
                        AppTextButton(
                            text = CommentsStrings.delete,
                            onClick = {
                                pendingAction = PrivateMessageAction.Delete
                                actionTargets = selectedMessages
                            },
                            enabled = !viewModel.isMutating && selectedMessages.isNotEmpty(),
                            modifier = Modifier.weight(1f).testTag("private_message_delete_selected"),
                            contentColor = skin.error,
                        )
                        AppTextButton(
                            text = CommentsStrings.report,
                            onClick = {
                                if (reportUrl != null && accountStore.client === accountClient) {
                                    selectedIds = null
                                    navigator.onNavigate(WebPage(reportUrl))
                                }
                            },
                            enabled = reportUrl != null && !viewModel.isMutating,
                            modifier = Modifier.weight(1f).testTag("private_message_report_selected"),
                        )
                    }
                }
            } else {
                PrivateMessageComposer(draft, viewModel.isSending) {
                    val content = draft.text.toString()
                    coroutineScope.launch {
                        if (accountStore.client !== accountClient) return@launch
                        val succeeded = viewModel.sendMessage(content, environment)
                        if (accountStore.client !== accountClient) return@launch
                        if (succeeded) {
                            if (draft.text.contentEquals(content)) {
                                draft.clearText()
                                draft.undoState.clearHistory()
                            }
                            listState.requestScrollToItem(0)
                        } else {
                            userMessages.showMessage(viewModel.sendError ?: NotificationsStrings.sendFailed)
                        }
                    }
                }
            }
        },
    ) { paddingValues ->
        AppPullToRefreshBox(
            isRefreshing = viewModel.isLoadingFirstPage,
            onRefresh = { viewModel.refresh(environment) },
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp + LocalReadingPlayerOverlayPadding.current),
            scrollState = listState,
            reverseLayout = true,
        ) { contentPadding ->
            PaginatedList(
                items = viewModel.allData,
                onLoadMore = { viewModel.loadNextPage(environment) },
                isEnd = { viewModel.isEnd },
                isLoading = { viewModel.isLoading },
                loadError = { viewModel.errorMessage },
                onRetry = { viewModel.retry(environment) },
                reverseLayout = true,
                showEndOfList = false,
                // 保留列表淡入，由新消息高度连续变化带动旧消息让位，避免独立的位置动画造成重叠。
                animateItemPlacement = false,
                listState = listState,
                contentPadding = contentPadding,
                modifier = Modifier.fillMaxSize(),
                footer = ProgressIndicatorFooter,
                key = { it.stableId },
            ) { message ->
                var appeared by rememberSaveable(message.stableId) { mutableStateOf(false) }
                val visibility = remember(message.stableId) {
                    MutableTransitionState(appeared).apply { targetState = true }
                }
                LaunchedEffect(message.stableId) { appeared = true }
                AnimatedVisibility(
                    visibleState = visibility,
                    modifier = Modifier.clipToBounds(),
                    enter = slideInVertically(tween(240)) { it } +
                        expandVertically(tween(240), expandFrom = Alignment.Bottom, clip = true),
                ) {
                    PrivateMessageBubble(
                        message = message,
                        destination = destination,
                        peer = viewModel.peer,
                        selfAvatarUrl = selfAvatarUrl,
                        nowEpochSeconds = nowEpochSeconds,
                        onOpenActions = { if (accountStore.client === accountClient) messageActionsFor = message },
                        selected = selectedIds?.contains(message.stableId),
                        onToggleSelection = if (message.canDelete && !viewModel.isMutating) {
                            { checked ->
                                if (accountStore.client === accountClient) {
                                    selectedIds = selectedIds?.let { ids -> if (checked) ids + message.stableId else ids - message.stableId }
                                }
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
    messageActionsFor?.let { target ->
        key(target.stableId) {
            PrivateMessageActionsSheet(
                message = target,
                canWithdraw = target.canWithdraw(selfId, nowEpochSeconds),
                actionsEnabled = !viewModel.isMutating,
                onDismiss = { messageActionsFor = null },
                canReport = privateMessageReportUrl(listOf(target), destination.peerId, viewModel.peer, selfId) != null,
                onCopy = { text ->
                    if (accountStore.client === accountClient) clipboard(NotificationsStrings.privateContentLabel, text)
                },
                onChooseAction = { action ->
                    if (accountStore.client === accountClient) {
                        messageActionsFor = null
                        if (viewModel.allData.any { it === target }) {
                            when (action) {
                                PrivateMessageAction.Delete, PrivateMessageAction.Withdraw -> {
                                    pendingAction = action
                                    actionTargets = listOf(target)
                                }
                                PrivateMessageAction.Select -> selectedIds = setOf(target.stableId)
                                PrivateMessageAction.Report -> privateMessageReportUrl(listOf(target), destination.peerId, viewModel.peer, selfId)?.let {
                                    navigator.onNavigate(WebPage(it))
                                }
                                PrivateMessageAction.Copy -> Unit
                            }
                        }
                    }
                },
            )
        }
    }
    actionTargets?.let { targets ->
        val withdrawing = pendingAction == PrivateMessageAction.Withdraw
        val single = targets.singleOrNull()
        val failure = when {
            withdrawing -> NotificationsStrings.privateWithdrawFailed
            single != null -> NotificationsStrings.privateDeleteFailed
            else -> NotificationsStrings.privateDeleteSelectedFailed
        }
        AppDialog(
            title = when {
                withdrawing -> NotificationsStrings.privateWithdrawTitle
                single != null -> NotificationsStrings.privateDeleteTitle
                else -> NotificationsStrings.privateDeleteSelectedTitle(targets.size)
            },
            summary = if (withdrawing) NotificationsStrings.privateWithdrawSummary else NotificationsStrings.privateDeleteSummary,
            confirmText = if (withdrawing) NotificationsStrings.privateWithdraw else NotificationsStrings.privateDelete,
            dismissText = NotificationsStrings.cancel,
            destructive = true,
            confirmEnabled = !viewModel.isMutating && (!withdrawing || single?.canWithdraw(selfId, nowEpochSeconds) == true),
            onDismissRequest = { if (!viewModel.isMutating) actionTargets = null },
            onConfirm = {
                if (!viewModel.isMutating && accountStore.client === accountClient) {
                    coroutineScope.launch {
                        val succeeded = if (withdrawing) {
                            single?.let { viewModel.withdrawMessage(it, environment) } == true
                        } else {
                            viewModel.deleteMessages(targets, environment)
                        }
                        if (accountStore.client !== accountClient) return@launch
                        if (succeeded) {
                            actionTargets = null
                            selectedIds = null
                        } else {
                            userMessages.showMessage(viewModel.mutationError ?: failure)
                        }
                    }
                }
            },
        )
    }
}

private val conversationColumnModifier = Modifier
    .fillMaxWidth()
    .wrapContentWidth()
    .widthIn(max = AppDimens.ArticleReadingMaxWidth)
    .fillMaxWidth()
    .padding(horizontal = AppDimens.PageHorizontalPadding)

@Composable
internal fun PrivateMessageComposer(draft: TextFieldState, isSending: Boolean, onSend: () -> Unit) {
    val skin = LocalAppSkinTokens.current
    val miuix = settingSkinIsMiuix()
    Surface(color = skin.surface) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .imePadding()
                .then(conversationColumnModifier)
                .testTag("private_message_composer")
                .padding(vertical = AppDimens.Space8),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppTextField(
                state = draft,
                modifier = Modifier
                    .weight(1f)
                    .testTag("private_message_input")
                    .semantics { contentDescription = NotificationsStrings.privateContentLabel },
                placeholder = NotificationsStrings.privatePlaceholder,
                enabled = !isSending,
                miuixFocusColor = skin.onSurfaceVariantActions,
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
            )
            AppFilledTonalIconButton(
                onClick = onSend,
                enabled = draft.text.isNotBlank() && !isSending,
                modifier = Modifier
                    .size(AppDimens.TouchTarget)
                    .testTag("private_message_send")
                    .semantics { contentDescription = NotificationsStrings.send },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (miuix) skin.onSurface else skin.primary,
                    contentColor = if (miuix) skin.surface else skin.onPrimary,
                    disabledContainerColor = skin.surfaceContainerHigh,
                    disabledContentColor = skin.disabledOnSurface,
                ),
            ) {
                if (isSending) {
                    AppSpinner(size = AppDimens.IconSizeCompact, color = LocalContentColor.current)
                } else {
                    AppIcon(Icons.AutoMirrored.Outlined.Send, null, Modifier.size(AppDimens.IconSizeMedium))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrivateMessageActionsSheet(
    message: ZhihuPrivateMessage,
    canWithdraw: Boolean,
    actionsEnabled: Boolean,
    onDismiss: () -> Unit,
    canReport: Boolean,
    onCopy: (String) -> Unit,
    onChooseAction: (PrivateMessageAction) -> Unit,
) {
    val sheetState = rememberAppBottomSheetState(skipPartiallyExpanded = true)
    var nextAction by remember { mutableStateOf<PrivateMessageAction?>(null) }
    val chooseAction by rememberUpdatedState(onChooseAction)
    val preview = remember(message.content, message.plugin, AppLocale.current) {
        message.displayContent(Color.Unspecified) {}.text
    }
    val canCopy = preview.isNotBlank() && (message.content.isNotBlank() || !message.plugin?.excerpt.isNullOrBlank())
    val actions = buildList {
        if (canCopy) add(PrivateMessageAction.Copy to WidgetsStrings.copy)
        if (message.canDelete) add(PrivateMessageAction.Select to NotificationsStrings.privateSelectMultiple)
        if (canWithdraw) add(PrivateMessageAction.Withdraw to NotificationsStrings.privateWithdraw)
        if (canReport) add(PrivateMessageAction.Report to CommentsStrings.report)
        if (message.canDelete) add(PrivateMessageAction.Delete to NotificationsStrings.privateDelete)
    }
    AppBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("private_message_actions_${message.stableId}"),
        sheetState = sheetState,
        title = NotificationsStrings.privateActions,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            actions.forEach { (action, label) ->
                AppDropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        if (nextAction == null) {
                            nextAction = action
                            // 浏览器剪贴板权限需要保留这次点击的用户手势。
                            if (action == PrivateMessageAction.Copy) onCopy(preview)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = nextAction == null && (actionsEnabled || action == PrivateMessageAction.Copy),
                )
            }
            SelectionContainer(Modifier.padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space12)) {
                Text(preview, modifier = Modifier.commentSelectionWorkaround())
            }
        }
    }
    LaunchedEffect(sheetState, nextAction) {
        val action = nextAction ?: return@LaunchedEffect
        try {
            if (sheetState.hide()) chooseAction(action)
        } finally {
            nextAction = null
        }
    }
}

@Composable
internal fun PrivateMessageBubble(
    message: ZhihuPrivateMessage,
    destination: Notification.Message,
    peer: MobileNotificationAuthor?,
    selfAvatarUrl: String,
    nowEpochSeconds: Long,
    onOpenActions: () -> Unit,
    selected: Boolean? = null,
    onToggleSelection: ((Boolean) -> Unit)? = null,
) {
    val incoming = message.isFromPeer(destination.peerId, peer)
    val avatarUrl = if (incoming) {
        message.sender
            ?.avatarUrl
            .orEmpty()
            .ifBlank { peer?.avatarUrl.orEmpty().ifBlank { destination.avatarUrl } }
    } else {
        selfAvatarUrl
    }
    val navigator = LocalNavigator.current
    val skin = LocalAppSkinTokens.current
    if (message.isCanceled) {
        Text(
            text = message.content.ifBlank { NotificationsStrings.privateCanceled },
            style = MaterialTheme.typography.bodySmall,
            color = skin.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
            modifier = conversationColumnModifier
                .testTag("private_message_${message.stableId}")
                .padding(vertical = AppDimens.Space8),
        )
        return
    }
    val miuix = settingSkinIsMiuix()
    val bubbleColor = when {
        incoming -> MaterialTheme.colorScheme.surfaceContainerLow
        miuix -> skin.secondaryVariant
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val bubbleContentColor = when {
        incoming -> skin.onSurface
        miuix -> skin.onSecondaryVariant
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val displayText = remember(message.content, message.plugin, bubbleContentColor, navigator, AppLocale.current) {
        message.displayContent(bubbleContentColor) { url ->
            resolveNavigationUrl(url)?.let(navigator.onNavigate)
        }
    }
    var showFullTime by rememberSaveable(message.stableId) { mutableStateOf(false) }
    val openActions by rememberUpdatedState(onOpenActions)
    val side = if (incoming) Alignment.Start else Alignment.End
    val selectionModifier = if (selected == null || onToggleSelection == null) {
        Modifier
    } else {
        Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = onToggleSelection)
    }
    val bubbleModifier = if (selected != null) {
        Modifier
    } else {
        Modifier
            .notificationActionShortcuts(onOpenActions)
            .focusable()
            .semantics(mergeDescendants = true) {
                stateDescription = if (incoming) NotificationsStrings.privateIncoming else NotificationsStrings.privateOutgoing
                onLongClick(NotificationsStrings.privateActions) {
                    openActions()
                    true
                }
            }.pointerInput(Unit) {
                // 短点仍由文字链接处理，只在长按成立后拦截释放。
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (down.type == PointerType.Mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                    if (awaitLongPressOrCancellation(down.id) != null) {
                        openActions()
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                }
            }
    }
    Row(
        modifier = conversationColumnModifier
            .testTag("private_message_${message.stableId}")
            .then(selectionModifier)
            .padding(vertical = AppDimens.Space6),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8, side),
        verticalAlignment = Alignment.Top,
    ) {
        if (selected != null && message.canDelete) {
            AppCheckbox(checked = selected, onCheckedChange = null, enabled = onToggleSelection != null, modifier = Modifier.align(Alignment.CenterVertically))
        }
        if (incoming) PrivateMessageAvatar(avatarUrl)
        Column(
            modifier = Modifier.weight(1f, fill = false).widthIn(max = AppDimens.ContentMaxWidth),
            horizontalAlignment = side,
        ) {
            Surface(
                modifier = bubbleModifier,
                shape = RoundedCornerShape(
                    topStart = if (incoming) AppDimens.BubbleTailCorner else AppDimens.BubbleCornerRadius,
                    topEnd = if (incoming) AppDimens.BubbleCornerRadius else AppDimens.BubbleTailCorner,
                    bottomEnd = AppDimens.BubbleCornerRadius,
                    bottomStart = AppDimens.BubbleCornerRadius,
                ),
                color = bubbleColor,
                contentColor = bubbleContentColor,
            ) {
                Text(
                    text = if (selected == null) displayText else AnnotatedString(displayText.text),
                    style = skin.main,
                    modifier = Modifier.padding(horizontal = AppDimens.Space14, vertical = AppDimens.Space10),
                )
            }
            Text(
                text = if (showFullTime) {
                    formatFullDateTime(message.createdTime)
                } else {
                    formatRelativeTime(message.createdTime, nowEpochSeconds)
                },
                style = MaterialTheme.typography.labelSmall,
                color = skin.onSurfaceVariantSummary,
                modifier = Modifier
                    .testTag("private_message_time_${message.stableId}")
                    .clip(RoundedCornerShape(AppDimens.SmallCornerRadius))
                    .then(if (selected == null) Modifier.clickable { showFullTime = !showFullTime } else Modifier)
                    .padding(horizontal = AppDimens.Space4, vertical = AppDimens.Space2),
            )
        }
        if (!incoming) PrivateMessageAvatar(avatarUrl)
    }
}

@Composable
private fun PrivateMessageAvatar(avatarUrl: String) {
    AsyncImage(
        model = avatarUrl.takeIf(String::isNotBlank),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(AppDimens.AvatarSizeCompact)
            .clip(CircleShape)
            .background(LocalAppSkinTokens.current.surfaceVariant),
    )
}

private const val PRIVATE_MESSAGE_POLL_INTERVAL_MILLIS = 5_000L
