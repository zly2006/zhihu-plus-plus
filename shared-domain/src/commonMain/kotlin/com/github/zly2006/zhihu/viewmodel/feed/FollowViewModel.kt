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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.sourceLabel
import com.github.zly2006.zhihu.data.target
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.viewmodel.FeedDisplaySettings
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class FollowViewModel : RemoteFeedViewModel() {
    override val initialUrl: String
        get() = "https://www.zhihu.com/api/v3/moments?limit=10&desktop=true"

    override fun createDisplayItem(settings: FeedDisplaySettings, feed: Feed): FeedDisplayItem {
        val item = super.createDisplayItem(settings, feed)
        return if (item.isFiltered || feed.sourceLabel == null) {
            item
        } else {
            item.copy(details = feed.target?.detailsText ?: item.details)
        }
    }
}

class FollowRecommendViewModel : RemoteFeedViewModel() {
    override val initialUrl: String
        get() = "https://api.zhihu.com/moments_v3?feed_type=recommend"
}

class FollowPinViewModel : RemoteFeedViewModel() {
    override val initialUrl: String
        get() = "https://api.zhihu.com/moments_v3?feed_type=pin"

    /** 续页使用服务端完整 next，不覆盖其中的查询参数。 */
    override val include: String
        get() = if (lastPaging == null) super.include else ""

    /** 官方关注注册表的同型标识共用已有模型，原始响应仍由分页层保留。 */
    override suspend fun decodePage(environment: PaginationEnvironment, rawData: JsonArray): List<Feed> {
        val normalized = JsonArray(
            rawData.map { item ->
                val objectValue = item as? JsonObject ?: return@map item
                val values = objectValue.toMutableMap()
                if ((values["type"] as? JsonPrimitive)?.content in setOf("moments_top_feed", "moments_recommend_feed")) {
                    values["type"] = JsonPrimitive("moments_feed")
                }
                val target = values["target"] as? JsonObject
                if (target != null && (target["type"] as? JsonPrimitive)?.content == "moments_pin") {
                    values["target"] = JsonObject(target + ("type" to JsonPrimitive("pin")))
                }
                JsonObject(values)
            },
        )
        val data = super.decodePage(environment, normalized)
        if (rawData.isNotEmpty() && data.isEmpty()) throw DisplayFailure { DomainStrings.unsupportedFollowPins }
        return data
    }

    override suspend fun prepareResponse(environment: PaginationEnvironment, data: List<Feed>, rawData: JsonArray): () -> Unit {
        val pins = rawData
            .mapNotNull { raw ->
                val target = (raw as? JsonObject)?.get("target") as? JsonObject ?: return@mapNotNull null
                if ((target["type"] as? JsonPrimitive)?.content !in setOf("pin", "moments_pin")) return@mapNotNull null
                runCatching { ZhihuJson.decodeJson<DataHolder.Pin>(target) }.getOrNull()
            }.associateBy { it.id }
        val items = createDisplayItems(environment.feedDisplaySettings(), data).map { item ->
            val pin = (item.feed?.target as? Feed.PinTarget)?.id?.toString()?.let(pins::get)
            if (pin == null) item else item.copy(raw = pin)
        }
        return { commitDisplayPage(items, data, rawData) }
    }
}

class RecentMomentsViewModel : ViewModel() {
    @Serializable
    data class Actor(
        val id: String,
        val urlToken: String,
        val name: String,
        val avatarUrl: String,
    )

    @Serializable
    data class FollowingUserItem(
        val actor: Actor,
        val unreadCount: Int,
        val brief: String = "",
        private val type: String? = null,
    ) {
        val isSpecialFollow: Boolean get() = type == "top"
    }

    var users = mutableStateListOf<FollowingUserItem>()
    var isLoading by mutableStateOf(false)
    private var loadFailure by mutableStateOf<Exception?>(null)
    val errorMessage: String? get() = loadFailure?.let { DomainStrings.followActivityFailed(it.message.orEmpty()) }
    private val pendingSpecialFollowIds = mutableStateSetOf<String>()

    // 已确认的改动只合并到当前读取，避免迟到的列表覆盖它。
    private val specialFollowChangesDuringLoad = mutableMapOf<String, String>()

    fun isUpdatingSpecialFollow(actorId: String): Boolean = actorId in pendingSpecialFollowIds

    fun toggleSpecialFollow(environment: ZhihuApiEnvironment, actorId: String, onFailure: () -> Unit) {
        val user = users.firstOrNull { it.actor.id == actorId } ?: return
        if (!environment.isLoggedIn || !pendingSpecialFollowIds.add(actorId)) return
        val owner = environment.accountClient
        val add = !user.isSpecialFollow
        viewModelScope.launch {
            try {
                val url = "https://api.zhihu.com/moments/recent/people/${actorId.encodeURLPathPart()}/top"
                val response = if (add) environment.post(url) else environment.delete(url)
                check(response.status.value in 200..299) { "HTTP ${response.status.value}" }
                currentCoroutineContext().ensureActive()
                if (!owner.isCurrent || owner !== environment.accountClient) return@launch
                val type = if (add) "top" else "normal"
                if (isLoading) specialFollowChangesDuringLoad[actorId] = type
                val index = users.indexOfFirst { it.actor.id == actorId }
                if (index != -1) users[index] = users[index].copy(type = type)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("RecentMomentsVM", "特别关注操作失败：${e::class.simpleName}")
                if (owner.isCurrent && owner === environment.accountClient) onFailure()
            } finally {
                pendingSpecialFollowIds.remove(actorId)
            }
        }
    }

    /** brief 是服务端的不透明动态令牌，不能从 actor id 推导。 */
    fun markRead(
        environment: ZhihuApiEnvironment,
        actorId: String,
    ) {
        val index = users.indexOfFirst { it.actor.id == actorId }
        if (index == -1) return
        val previous = users[index]
        if (previous.unreadCount <= 0) return
        users[index] = previous.copy(unreadCount = 0)
        if (previous.brief.isBlank()) return
        viewModelScope.launch {
            try {
                val response = environment.post("https://api.zhihu.com/moments/recent/read") {
                    url { parameters["brief"] = previous.brief }
                }
                val acknowledged = ZhihuJson.json
                    .parseToJsonElement(response.bodyAsText())
                    .jsonObject["success"]
                    ?.jsonPrimitive
                    ?.booleanOrNull == true
                check(response.status.value in 200..299 && acknowledged) {
                    DomainStrings.markFollowReadFailed(response.status.value)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val currentIndex = users.indexOfFirst { it.actor.id == actorId }
                if (currentIndex != -1 && users[currentIndex].unreadCount == 0) {
                    users[currentIndex] = users[currentIndex].copy(unreadCount = previous.unreadCount)
                }
                environment.handleFetchFailure("RecentMomentsVM", e)
            }
        }
    }

    fun load(environment: ZhihuApiEnvironment) {
        if (isLoading) return
        isLoading = true
        loadFailure = null
        viewModelScope.launch {
            try {
                val json = environment.fetchJson("https://api.zhihu.com/moments/recent?type=raw", "")
                    ?: throw DisplayFailure { DomainStrings.followingUnavailable }
                val dataArray = json["data"]?.jsonArray ?: throw DisplayFailure { DomainStrings.followingMissingList }
                val loadedUsers = dataArray
                    .mapNotNull { item ->
                        try {
                            val user = ZhihuJson.decodeJson<FollowingUserItem>(item)
                            specialFollowChangesDuringLoad[user.actor.id]?.let { user.copy(type = it) } ?: user
                        } catch (e: Exception) {
                            environment.logDecodeFailure("RecentMomentsVM", item, e)
                            null
                        }
                    }.distinctBy { it.actor.id }
                users.clear()
                users.addAll(loadedUsers)
                loadFailure = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                environment.handleFetchFailure("RecentMomentsVM", e)
                loadFailure = e
            } finally {
                specialFollowChangesDuringLoad.clear()
                isLoading = false
            }
        }
    }
}
