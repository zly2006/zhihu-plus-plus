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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.MobileNotificationTimelineItem
import com.github.zly2006.zhihu.i18n.NotificationsStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.ui.components.AppBadge
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.FeedItemSurface
import com.github.zly2006.zhihu.ui.components.contentClickable
import com.github.zly2006.zhihu.ui.notification.NotificationPreviewText
import com.github.zly2006.zhihu.ui.notification.avatarDestination
import com.github.zly2006.zhihu.ui.notification.avatarUrl
import com.github.zly2006.zhihu.ui.notification.displayTitle
import com.github.zly2006.zhihu.ui.notification.formatUnreadCount
import com.github.zly2006.zhihu.ui.notification.navDestination
import com.github.zly2006.zhihu.util.twoDigitString
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

@Composable
internal fun NotificationConversationRow(
    notification: MobileNotificationTimelineItem,
    showUnreadBadge: Boolean,
    onOpenActions: (() -> Unit)?,
) {
    val unread = showUnreadBadge && notification.isUnread
    val destination = notification.navDestination()
    val navigator = LocalNavigator.current
    val authorDestination = notification.avatarDestination()
    val contextInput = if (onOpenActions == null) Modifier else Modifier.notificationActionShortcuts(onOpenActions)
    FeedItemSurface(
        onClick = destination?.let { { navigator.onNavigate(it) } },
        onClickLabel = NotificationsStrings.openMessage,
        onLongClick = onOpenActions,
        onLongClickLabel = NotificationsStrings.privateConversationActions,
        containerTint = if (unread) MaterialTheme.colorScheme.primary.copy(alpha = 0.04f) else Color.Transparent,
        modifier = contextInput.testTag("notification_message_${notification.stableId}").semantics {
            if (showUnreadBadge) {
                stateDescription = when {
                    notification.unreadCount > 0 -> NotificationsStrings.unreadMessages(notification.unreadCount)
                    unread -> NotificationsStrings.unread
                    else -> NotificationsStrings.read
                }
            }
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val avatarUrl = notification.avatarUrl()
            val avatarModifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .then(
                    if (authorDestination != null) {
                        Modifier
                            .testTag("notification_avatar_${notification.stableId}")
                            .contentClickable(onClickLabel = NotificationsStrings.openProfile, shape = CircleShape) {
                                navigator.onNavigate(authorDestination)
                            }
                    } else {
                        Modifier
                    },
                )
            if (avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = authorDestination?.let { NotificationsStrings.avatarDescription(it.name) },
                    modifier = avatarModifier.background(MaterialTheme.colorScheme.surfaceVariant),
                )
            } else {
                Surface(
                    modifier = avatarModifier,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AppIcon(Icons.Outlined.Notifications, contentDescription = authorDestination?.let { NotificationsStrings.avatarDescription(it.name) })
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = notification.displayTitle(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    notification.notificationListDate().takeIf { it.isNotBlank() }?.let { created ->
                        Text(
                            text = created,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                NotificationPreviewText(
                    html = notification.bodyPreview.ifBlank { notification.quotedPreview },
                    messageId = notification.stableId,
                    maxLines = 1,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (unread) {
                Spacer(Modifier.width(8.dp))
                AppBadge(if (notification.unreadCount > 0) formatUnreadCount(notification.unreadCount) else null)
            }
        }
    }
}

@Composable
internal fun Modifier.notificationActionShortcuts(onOpenActions: () -> Unit): Modifier {
    val openActions by rememberUpdatedState(onOpenActions)
    return this
        .onKeyEvent { event ->
            val menuKey = event.key == Key.Menu || (event.key == Key.F10 && event.isShiftPressed)
            if (event.type == KeyEventType.KeyDown && menuKey) {
                openActions()
                true
            } else {
                false
            }
        }.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed && !event.buttons.isPrimaryPressed) {
                        event.changes.forEach { it.consume() }
                        openActions()
                    }
                }
            }
        }
}

private fun MobileNotificationTimelineItem.notificationListDate(): String {
    val epochSeconds = created.takeIf { it > 0 } ?: createdStr.toLongOrNull()
        ?: return createdStr
    val dateTime = Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(TimeZone.currentSystemDefault())
    return "${dateTime.month.number.twoDigitString()}-${dateTime.day.twoDigitString()}"
}
