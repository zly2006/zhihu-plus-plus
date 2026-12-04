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

package com.github.zly2006.zhihu.viewmodel

import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.ZhihuPaging
import com.github.zly2006.zhihu.i18n.DomainStrings
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

data class CollectionHtmlExportProgress(
    val totalCount: Int,
    val processedCount: Int,
    val successCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val currentTitle: String = "",
)

data class CollectionHtmlExportResult(
    val totalCount: Int,
    val successCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val zipFilePath: String?,
    val delivery: ArticleExportResult? = null,
)

/** 导出只借用账号读取内容，不持有 UI 分页或本地列表存储。 */
interface CollectionExportEnvironment : ZhihuApiEnvironment {
    suspend fun exportCollectionItemsToHtmlZip(
        collectionTitle: String,
        items: List<CollectionItem>,
        includeImages: Boolean,
        onProgress: suspend (CollectionHtmlExportProgress) -> Unit,
    ): CollectionHtmlExportResult

    suspend fun handleCollectionExportFailure(error: Exception)
}

/** 导出独立遍历完整列表；分页异常不得把部分结果交给文件导出。 */
internal suspend fun ZhihuApiEnvironment.loadCollectionItemsForExport(
    collectionId: String,
    include: String,
): List<CollectionItem> {
    var cursor = "https://www.zhihu.com/api/v4/collections/$collectionId/items"
    val items = mutableListOf<CollectionItem>()
    val visited = mutableSetOf<String>()
    while (true) {
        ensureExportAccountActive()
        @Suppress("HttpUrlsUsage")
        val url = cursor.replace("http://", "https://")
        check(visited.add(url)) { DomainStrings.exportFailed }
        val json = fetchJson(url, include) ?: throw PageFormatException { DomainStrings.emptyResponse }
        ensureExportAccountActive()
        val rawData = json["data"] as? JsonArray ?: throw PageFormatException { DomainStrings.missingList }
        val pagingJson = json["paging"] as? JsonObject ?: throw PageFormatException { DomainStrings.invalidResponse }
        val terminal = (pagingJson["is_end"] ?: pagingJson["isEnd"])?.jsonPrimitive?.booleanOrNull == true
        val paging = ZhihuJson.decodeJson<ZhihuPaging>(
            if (terminal && "next" !in pagingJson) JsonObject(pagingJson + ("next" to JsonPrimitive(""))) else pagingJson,
        )
        items.addAll(
            decodeJsonListItems(rawData, { decodeJsonListItem(CollectionItem.serializer(), it) }) { item, error ->
                logDecodeFailure("CollectionContentViewModel", item, error)
            },
        )
        ensureExportAccountActive()
        if (paging.isEnd) return items.toList()
        check(paging.next.isNotBlank()) { DomainStrings.exportFailed }
        cursor = paging.next
    }
}

@Serializable
class CollectionItem(
    val created: String,
    val content: Feed.Target,
)
