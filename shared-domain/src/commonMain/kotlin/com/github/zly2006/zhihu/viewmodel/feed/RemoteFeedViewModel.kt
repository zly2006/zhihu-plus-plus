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

import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.decodeJsonListItem
import com.github.zly2006.zhihu.viewmodel.decodeJsonListItems
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.serializer

/** 单来源网络列表；本地列表与混合首页不依赖 URL 或标准 Feed 解码。 */
abstract class RemoteFeedViewModel : BaseFeedViewModel() {
    private val itemSerializer = serializer<Feed>()
    protected abstract val initialUrl: String
    open val include = "data[*].content,excerpt,headline,target.author.badge_v2"

    protected fun resolvePageUrl(): String = lastPaging?.next ?: initialUrl

    override suspend fun fetchFeeds(environment: PaginationEnvironment) = loadJsonPage(
        environment,
        fetch = {
            @Suppress("HttpUrlsUsage")
            val nextUrl = lastPaging?.next
            val url = (nextUrl ?: initialUrl).replace("http://", "https://")
            environment.fetchJson(url, if (nextUrl != null) "" else include)
        },
        decode = { decodePage(environment, it) },
    )

    protected open suspend fun decodePage(environment: PaginationEnvironment, rawData: JsonArray): List<Feed> = decodeJsonListItems(
        rawData,
        { decodeJsonListItem(itemSerializer, it) },
    ) { item, error ->
        environment.logDecodeFailure(this::class.simpleName, item, error)
    }
}
