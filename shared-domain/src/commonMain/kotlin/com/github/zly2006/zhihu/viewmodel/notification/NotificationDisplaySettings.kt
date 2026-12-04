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

package com.github.zly2006.zhihu.viewmodel.notification

import com.github.zly2006.zhihu.data.MobileNotificationTimelineItem
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.notification.NotificationSettingsStore
import com.github.zly2006.zhihu.notification.matchNotificationType

/** 动作文案在副标题；不拿私信正文匹配通知偏好，也不移除用户主动打开的邀请列表。 */
fun NotificationSettingsStore.shouldShowNotification(notification: MobileNotificationTimelineItem): Boolean {
    val content = notification.content ?: return true
    if (notification.type == "message" || notification.listDestination is Notification.Message) return true
    val type = listOf(content.subTitle, content.title, content.text).firstNotNullOfOrNull { matchNotificationType(it.trim()) }
    return type == null || getDisplayInAppEnabled(type)
}
