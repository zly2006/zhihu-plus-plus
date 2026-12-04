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

import com.github.zly2006.zhihu.data.MobileNotificationHeadEntry
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.navigation.resolveContent

enum class MobileNotificationCategory(
    val entryName: String,
    private val matchTitle: String,
    private val alternateTitle: String = matchTitle,
) {
    Comment("comment", "评论转发@", "评论与转发"),
    Like("like", "赞同喜欢", "赞同与感谢"),
    Favorite("favlist_me", "收藏了我"),
    Follow("follow", "关注订阅", "关注"),
    ;

    val detailTitle: String
        get() = when (this) {
            Comment -> DomainStrings.notificationComments
            Like -> DomainStrings.notificationLikes
            Favorite -> DomainStrings.notificationSaves
            Follow -> DomainStrings.notificationFollows
        }

    internal val readAllUrl: String
        get() = "$MOBILE_NOTIFICATION_TIMELINE_URL/$entryName/actions/readall"

    companion object {
        internal fun fromHead(item: MobileNotificationHeadEntry): MobileNotificationCategory? {
            val entry = item.content
                ?.targetLink
                ?.takeIf(String::isNotBlank)
                ?.let(::resolveContent) as? Notification.Entry
            if (entry != null) return entries.find { it.entryName == entry.entryName }
            entries.find { it.entryName == item.id }?.let { return it }
            val title = item.content?.title?.takeIf(String::isNotBlank) ?: item.detailTitle
            return entries.find { it.matchTitle == title || it.alternateTitle == title }
        }
    }
}

internal const val INVITATION_ENTRY_NAME = "invite"
internal const val MOBILE_NOTIFICATION_TIMELINE_URL = "https://api.zhihu.com/notifications/v3/timeline/entry"
