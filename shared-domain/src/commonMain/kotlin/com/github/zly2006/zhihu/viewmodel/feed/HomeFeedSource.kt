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

import com.github.zly2006.zhihu.data.AdvertisementFeed
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.ZhihuPaging
import com.github.zly2006.zhihu.data.flattenFeeds
import com.github.zly2006.zhihu.data.toDisplayItem
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.decodeJsonListItem
import com.github.zly2006.zhihu.viewmodel.decodeJsonListItems
import com.github.zly2006.zhihu.viewmodel.decodePaging
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer

internal data class HomeFeedPage(
    val items: List<FeedDisplayItem>,
    val data: List<Feed>,
    val rawData: JsonArray,
    val paging: ZhihuPaging?,
)

internal interface HomeFeedSource {
    val initialUrl: String

    suspend fun load(environment: PaginationEnvironment, url: String): HomeFeedPage
}

internal class WebHomeFeedSource(
    private val asGuest: Boolean,
) : HomeFeedSource {
    override val initialUrl = "https://api.zhihu.com/topstory/recommend"

    override suspend fun load(environment: PaginationEnvironment, url: String): HomeFeedPage {
        val json = environment.fetchJson(url.replace("http://", "https://"), "data[*].content,excerpt,headline,target.author.badge_v2", asGuest = asGuest)
            ?: throw DisplayFailure { DomainStrings.emptyResponse }
        val rawData = json["data"] as? JsonArray ?: throw DisplayFailure { DomainStrings.missingList }
        val serializer = serializer<Feed>()
        val data = decodeJsonListItems(rawData, { decodeJsonListItem(serializer, it) }) { item, error ->
            environment.logDecodeFailure("WebHomeFeedSource", item, error)
        }
        // 结构广告保留原始身份交给统一规则分流，不能先发布到列表。
        val items = data.flattenFeeds().map { it.toDisplayItem(enableQualityFilter = false, reverseBlock = it is AdvertisementFeed) }
        return HomeFeedPage(items, data, rawData, decodeHomeFeedPaging(json))
    }
}

internal fun decodeHomeFeedPaging(json: JsonObject): ZhihuPaging? = (json["paging"] as? JsonObject)?.decodePaging()
