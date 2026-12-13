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

import com.github.zly2006.zhihu.data.ZhihuJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val skippedListEntryTypes = setOf("invited_answer", "tab_list", "feed_item_index_group")

/** 标准 JSON 列表的逐项解码；自定义投影只依赖分页生命周期，不必提供虚假的序列化类型。 */
abstract class JsonPaginationViewModel<T : Any>(
    private val itemSerializer: KSerializer<T>,
    retainPagingOnRefreshFailure: Boolean = false,
) : PaginationViewModel<T>(retainPagingOnRefreshFailure) {
    protected abstract val initialUrl: String

    protected open fun resolvePageUrl(): String = lastPaging?.next ?: initialUrl

    /** 请求的通用附加字段；子类可覆盖以包含接口所需字段。 */
    open val include = "data[*].content,excerpt,headline,target.author.badge_v2"

    protected open suspend fun fetchPageJson(environment: PaginationEnvironment, url: String): JsonObject? =
        environment.fetchJson(url, if (lastPaging?.next != null) "" else include)

    override suspend fun fetchFeeds(environment: PaginationEnvironment) = loadJsonPage(
        environment,
        fetch = {
            @Suppress("HttpUrlsUsage")
            val url = resolvePageUrl().replace("http://", "https://")
            fetchPageJson(environment, url)
        },
        decode = { decodePage(environment, it) },
    )

    protected open fun decodeItem(item: JsonElement): T? = decodeJsonListItem(itemSerializer, item)

    protected suspend fun decodePage(environment: PaginationEnvironment, rawData: JsonArray): List<T> = decodeJsonListItems(rawData, ::decodeItem) { item, error ->
        environment.logDecodeFailure(this::class.simpleName, item, error)
    }
}

internal fun <T : Any> decodeJsonListItem(itemSerializer: KSerializer<T>, item: JsonElement): T? {
    val type = (item as? JsonObject)?.get("type") as? JsonPrimitive
    if (type?.content in skippedListEntryTypes) return null
    return ZhihuJson.decodeJson(itemSerializer, item)
}

/** 只在后台做逐项转换。预览、请求代次校验和分页提交仍由调用方处理。 */
internal suspend fun <T : Any> decodeJsonListItems(
    rawData: JsonArray,
    decodeItem: (JsonElement) -> T?,
    onDecodeFailure: (JsonElement, Exception) -> Unit,
): List<T> = withContext(Dispatchers.Default) {
    rawData.mapNotNull { item ->
        ensureActive()
        try {
            decodeItem(item)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            onDecodeFailure(item, error)
            null
        }
    }
}
