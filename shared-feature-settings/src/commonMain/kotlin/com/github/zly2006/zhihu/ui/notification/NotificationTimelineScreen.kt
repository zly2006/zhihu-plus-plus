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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.data.MobileNotificationTimelineItem
import com.github.zly2006.zhihu.i18n.NotificationsStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.WriteAnswer
import com.github.zly2006.zhihu.navigation.resolveContent
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberNotificationEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberNotificationSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppCard
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppPageTitleBar
import com.github.zly2006.zhihu.ui.components.AppPullToRefreshBox
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.AppTextField
import com.github.zly2006.zhihu.ui.components.FeedItemSurface
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.SettingsContent
import com.github.zly2006.zhihu.ui.components.appGroupedPageBackground
import com.github.zly2006.zhihu.ui.components.appPageTitleBarScroll
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberAppPageTitleBarScrollState
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.util.twoDigitString
import com.github.zly2006.zhihu.viewmodel.notification.MobileNotificationCategory
import com.github.zly2006.zhihu.viewmodel.notification.NotificationTimelineViewModel
import com.github.zly2006.zhihu.viewmodel.notification.shouldShowNotification
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

const val NOTIFICATION_TIMELINE_BACK_BUTTON_TAG = "notification_timeline_back_button"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationTimelineScreen(
    entryName: String,
    title: String,
) {
    val navigator = LocalNavigator.current
    val accountStore = rememberZhihuAccountStore()
    val accountClient = accountStore.client
    val scope = rememberAccountCoroutineScope()
    var replyItem by remember(accountClient, entryName) { mutableStateOf<MobileNotificationTimelineItem?>(null) }
    val settingsStore = rememberNotificationSettingsStore()
    val environment = rememberNotificationEnvironment(settingsStore)
    val userMessages = rememberUserMessageSink()
    val viewModel = viewModel(key = "notification_timeline_$entryName") {
        NotificationTimelineViewModel(entryName, settingsStore)
    }
    val invitations = entryName == INVITATION_ENTRY_NAME
    val listState = key(entryName) { rememberLazyListState() }
    val titleBarScrollState = rememberAppPageTitleBarScrollState()
    val background = appGroupedPageBackground()
    val pageTurnTarget = rememberPageTurnTarget(
        listState = listState,
        enabled = MobileNotificationCategory.entries.any { it.entryName == entryName },
    )

    LaunchedEffect(viewModel, accountClient) {
        viewModel.loadFor(environment)
    }

    AppScaffold(
        modifier = Modifier.fillMaxSize().appPageTitleBarScroll(titleBarScrollState),
        containerColor = background,
        topBar = {
            AppPageTitleBar(
                title = title.ifBlank {
                    if (invitations) {
                        NotificationsStrings.invitationTitle
                    } else {
                        MobileNotificationCategory.entries.firstOrNull { it.entryName == entryName }?.detailTitle ?: NotificationsStrings.messages
                    }
                },
                onBack = navigator.onNavigateBack,
                backTag = NOTIFICATION_TIMELINE_BACK_BUTTON_TAG,
                scrollState = titleBarScrollState,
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
                items = viewModel.allData.filter { it.type != "empty" && (invitations || settingsStore.shouldShowNotification(it)) },
                canAutoLoadMore = viewModel.hasNextPage,
                showEndOfList = false,
                emptyTitle = viewModel.allData
                    .firstOrNull { it.type == "empty" }
                    ?.emptyInfo
                    ?.text
                    ?.takeIf(String::isNotBlank) ?: NotificationsStrings.empty,
                onLoadMore = { viewModel.loadNextPage(environment) },
                isEnd = { viewModel.isEnd },
                isLoading = { viewModel.isLoading },
                loadError = { viewModel.errorMessage },
                onRetry = { viewModel.retry(environment) },
                listState = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .pageTurnViewportWithGuide(pageTurnTarget)
                    .testTag("notification_timeline_list"),
                key = { it.stableId },
            ) { notification ->
                SettingsContent {
                    if (invitations) {
                        InvitationAnswerItem(notification)
                    } else {
                        NotificationItemView(notification, entryName, showUnreadBadge = settingsStore.getUnreadBadgeEnabled()) {
                            if (entryName == MobileNotificationCategory.Comment.entryName) {
                                notification.commentActionTarget?.let { target ->
                                    val enabled = !viewModel.isCommentActionPending(target.commentId)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        AppTextButton(NotificationsStrings.reply, { replyItem = notification }, enabled = enabled)
                                        notification.extraAction?.data?.voting?.let { liked ->
                                            AppTextButton(if (liked) NotificationsStrings.unlike else NotificationsStrings.like, {
                                                scope.launch {
                                                    val ok = viewModel.toggleCommentLike(environment, notification)
                                                    if (!ok && accountStore.client === accountClient) userMessages.showMessage(NotificationsStrings.likeFailed)
                                                }
                                            }, enabled = enabled)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    replyItem?.let { item ->
        val target = item.commentActionTarget ?: return@let
        val pending = viewModel.isCommentActionPending(target.commentId)
        val draft = rememberSaveable(accountClient, item.stableId, target.commentId, saver = TextFieldState.Saver) {
            TextFieldState()
        }
        var failure by remember(item, draft.text.toString()) { mutableStateOf<String?>(null) }
        AppAlertDialog(
            onDismissRequest = { if (!pending) replyItem = null },
            title = {
                Text(
                    item.extraAction
                        ?.authorName
                        ?.takeIf(String::isNotBlank)
                        ?.let { NotificationsStrings.replyTo(it) } ?: NotificationsStrings.replyComment,
                )
            },
            text = {
                Column {
                    AppTextField(
                        state = draft,
                        placeholder = NotificationsStrings.replyPlaceholder,
                        lineLimits = TextFieldLineLimits.MultiLine(),
                        enabled = !pending,
                    )
                    failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                AppTextButton(NotificationsStrings.send, {
                    val content = draft.text.toString()
                    scope.launch {
                        if (accountStore.client !== accountClient) return@launch
                        var reason: String? = null
                        val ok = viewModel.replyToComment(environment, item, content) { reason = it }
                        if (accountStore.client !== accountClient) return@launch
                        if (ok) {
                            replyItem = null
                            userMessages.showMessage(NotificationsStrings.replySent)
                        } else {
                            failure = reason ?: NotificationsStrings.replyFailed
                        }
                    }
                }, enabled = !pending && draft.text.isNotBlank())
            },
            dismissButton = { AppTextButton(NotificationsStrings.cancel, { replyItem = null }, enabled = !pending) },
        )
    }
}

@Composable
private fun InvitationAnswerItem(notification: MobileNotificationTimelineItem) {
    val navigate = LocalNavigator.current.onNavigate
    val target = notification.target
    val deleted = notification.content?.isDeleted == true || notification.targetSource?.isDeleted == true
    val question = target?.takeIf { !deleted && it.type == "question" }?.let {
        it.id
            .toLongOrNull()
            ?.takeIf { id -> id > 0 }
            ?.let { id -> Question(id, it.title.ifBlank { notification.targetSource?.text.orEmpty() }) }
    }
    val existingAnswer = target?.myAnswerUrl?.takeIf(String::isNotBlank)?.let(::resolveContent) as? Article
    val answer = question?.let {
        when {
            existingAnswer?.type == ArticleType.Answer -> existingAnswer
            target.hasAnswer -> null
            else -> WriteAnswer(it.questionId, it.title)
        }
    }
    val author = notification.head?.author
    val authorName = notification.content
        ?.title
        ?.takeIf { it.isNotBlank() }
        ?: author?.name?.takeIf { it.isNotBlank() }
        ?: notification.detailTitle
    val avatarUrl = notification.avatarUrl()
    val rewardText = notification.additionalInfo
        .firstOrNull()
        ?.text
        ?.takeIf { it.isNotBlank() }
        ?.let { Ksoup.parse(it).text() }
        .orEmpty()
    FeedItemSurface(modifier = Modifier.testTag("invitation_${notification.stableId}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            } else {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {}
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = authorName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    notification.head?.labels?.firstOrNull()?.text?.takeIf { it.isNotBlank() }?.let { label ->
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                notification.content?.subTitle?.takeIf(String::isNotBlank)?.let { event ->
                    Text(
                        text = event,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = notification.invitationTime(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        AppCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("invitation_question_${notification.stableId}"),
            onClick = question?.let { { navigate(it) } },
            shape = if (settingSkinIsMiuix()) null else RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(Modifier.padding(14.dp)) {
                if (rewardText.isNotBlank()) {
                    Text(
                        text = rewardText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    text = if (deleted) NotificationsStrings.contentDeleted else target?.title.orEmpty().ifBlank { notification.targetSource?.text.orEmpty() },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (deleted) "" else notification.targetSource?.subText.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (answer != null) {
                    Spacer(Modifier.height(10.dp))
                    AppButton(
                        onClick = { navigate(answer) },
                        modifier = Modifier.width(IntrinsicSize.Max).align(Alignment.End).testTag("invitation_answer_${notification.stableId}"),
                    ) {
                        AppIcon(
                            if (answer is Article) Icons.Default.Visibility else Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(if (answer is Article) NotificationsStrings.viewAnswer else NotificationsStrings.writeAnswer)
                    }
                }
            }
        }
    }
}

private fun MobileNotificationTimelineItem.invitationTime(): String {
    if (created <= 0) return ""
    val timeZone = TimeZone.currentSystemDefault()
    val dateTime = Instant.fromEpochSeconds(created).toLocalDateTime(timeZone)
    val today = Clock.System
        .now()
        .toLocalDateTime(timeZone)
        .date
    val date = dateTime.date
    return when {
        date == today -> "${dateTime.hour.twoDigitString()}:${dateTime.minute.twoDigitString()}"
        date.toEpochDays() == today.toEpochDays() - 1 -> NotificationsStrings.yesterday
        else -> "${date.month.number.twoDigitString()}-${date.day.twoDigitString()}"
    }
}

private const val INVITATION_ENTRY_NAME = "invite"
