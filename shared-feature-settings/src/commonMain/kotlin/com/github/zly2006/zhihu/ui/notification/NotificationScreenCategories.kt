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

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material.icons.outlined.ContactPage
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.github.zly2006.zhihu.data.MobileNotificationColumnHead
import com.github.zly2006.zhihu.i18n.NotificationsStrings
import com.github.zly2006.zhihu.ui.components.AppBadgedBox
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.viewmodel.notification.MobileNotificationCategory

@Composable
internal fun NotificationCategoryGroup(
    unreadCounts: Map<MobileNotificationCategory, Int>,
    invitation: MobileNotificationColumnHead?,
    showUnreadBadges: Boolean,
    onCategoryClick: (MobileNotificationCategory) -> Unit,
    onInvitationClick: () -> Unit,
) {
    SettingItemGroup {
        MobileNotificationCategory.entries.forEach { category ->
            val unreadCount = unreadCounts[category] ?: 0
            SettingItem(
                modifier = Modifier.testTag("notification_category_${category.entryName}").semantics {
                    if (showUnreadBadges) {
                        stateDescription = if (unreadCount > 0) NotificationsStrings.unreadNotifications(unreadCount) else NotificationsStrings.read
                    }
                },
                title = { AppBadgedBox(if (showUnreadBadges) unreadCount else 0) { Text(category.detailTitle) } },
                icon = { AppIcon(category.homeIcon(), contentDescription = null) },
                onClick = { onCategoryClick(category) },
            )
        }
        if (invitation != null) {
            val preview = invitation.textPrefix + invitation.text
            SettingItem(
                modifier = Modifier.testTag("notification_invitation").semantics {
                    if (showUnreadBadges) {
                        stateDescription = if (invitation.unreadCount > 0) NotificationsStrings.unreadInvitations(invitation.unreadCount) else NotificationsStrings.read
                    }
                },
                title = {
                    AppBadgedBox(if (showUnreadBadges) invitation.unreadCount else 0) {
                        Text(invitation.title.ifBlank { NotificationsStrings.invitationTitle })
                    }
                },
                description = if (preview.isBlank()) null else ({ Text(preview, maxLines = 2, overflow = TextOverflow.Ellipsis) }),
                icon = { AppIcon(Icons.Outlined.ContactPage, contentDescription = null) },
                onClick = onInvitationClick,
            )
        }
    }
}

private fun MobileNotificationCategory.homeIcon(): ImageVector = when (this) {
    MobileNotificationCategory.Comment -> Icons.AutoMirrored.Outlined.Comment
    MobileNotificationCategory.Like -> Icons.Filled.Favorite
    MobileNotificationCategory.Favorite -> Icons.Filled.Bookmark
    MobileNotificationCategory.Follow -> Icons.Filled.PersonAddAlt1
}
