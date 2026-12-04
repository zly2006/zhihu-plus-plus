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

package com.github.zly2006.zhihu.viewmodel.feed

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.HotListFeed
import com.github.zly2006.zhihu.data.flattenFeeds
import com.github.zly2006.zhihu.viewmodel.FeedDisplaySettings

class HotListViewModel : RemoteFeedViewModel() {
    override val initialUrl: String
        get() = "https://www.zhihu.com/api/v3/feed/topstory/hot-lists/total?limit=50&mobile=true"

    init {
        allowGuestAccess = true
    }

    /** 原始响应的次序不会因内容过滤后的可见条目而改变。 */
    val ranks by derivedStateOf { hotListRanks(allData) }

    override fun createDisplayItem(settings: FeedDisplaySettings, feed: Feed): FeedDisplayItem = super.createDisplayItem(settings, feed).copy(
        authorName = null,
        avatarSrc = null,
    )
}

internal fun hotListRanks(feeds: List<Feed>): Map<String, Int> = buildMap {
    feeds.flattenFeeds().filterIsInstance<HotListFeed>().forEachIndexed { index, feed ->
        if (feed.id !in this) put(feed.id, index + 1)
    }
}
