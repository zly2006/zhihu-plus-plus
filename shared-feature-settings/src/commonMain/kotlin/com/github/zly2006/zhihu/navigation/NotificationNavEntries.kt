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

package com.github.zly2006.zhihu.navigation

import com.github.zly2006.zhihu.i18n.NotificationsStrings
import com.github.zly2006.zhihu.ui.navigation.AppNavEntryBuilder
import com.github.zly2006.zhihu.ui.notification.NotificationScreen
import com.github.zly2006.zhihu.ui.notification.NotificationSettingsScreen
import com.github.zly2006.zhihu.ui.notification.NotificationTimelineScreen
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection

fun AppNavEntryBuilder.mainNotificationEntries(swipeBack: NavSwipeDirection) {
    entry<Notification>(swipeDismiss = swipeBack) {
        NotificationScreen()
    }
    entry<Notification.Entry>(swipeDismiss = swipeBack) { entry ->
        NotificationTimelineScreen(entry.entryName, entry.title)
    }
    entry<Notification.Invitations>(swipeDismiss = swipeBack) {
        NotificationTimelineScreen("invite", NotificationsStrings.invitationTitle)
    }
    privateMessageEntry(swipeBack)
    entry<Notification.NotificationSettings>(swipeDismiss = swipeBack) { args ->
        NotificationSettingsScreen(
            setting = args.setting,
        )
    }
}

fun AppNavEntryBuilder.detailNotificationEntries(swipeBack: NavSwipeDirection) {
    entry<Notification.NotificationSettings>(swipeDismiss = swipeBack) { args ->
        NotificationSettingsScreen(setting = args.setting)
    }
    privateMessageEntry(swipeBack)
}
