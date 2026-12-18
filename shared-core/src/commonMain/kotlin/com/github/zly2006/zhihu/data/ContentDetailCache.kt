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

package com.github.zly2006.zhihu.data

import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import io.ktor.client.HttpClient
import io.ktor.util.AttributeKey
import kotlinx.atomicfu.locks.reentrantLock
import kotlinx.atomicfu.locks.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** 详情含账号关系和权限；由请求客户端持有，不用全局 Map 延长已关闭客户端的寿命。 */
object ContentDetailCache {
    private val cacheKey = AttributeKey<Entries>("ZhihuContentDetails")

    private fun entries(owner: HttpClient): Entries = owner.attributes.computeIfAbsent(cacheKey) {
        Entries(owner.coroutineContext.job).also { entries ->
            owner.coroutineContext.job.invokeOnCompletion { entries.close() }
        }
    }

    fun get(owner: HttpClient, destination: NavDestination): DataHolder.Content? =
        zhihuContentDetailUrl(destination)?.let { owner.attributes.getOrNull(cacheKey)?.get(it) }

    suspend fun getOrFetch(
        owner: HttpClient,
        destination: NavDestination,
        fetcher: suspend (NavDestination) -> DataHolder.Content?,
    ): DataHolder.Content? {
        val key = zhihuContentDetailUrl(destination) ?: return null
        currentCoroutineContext().ensureActive()
        val entries = entries(owner)
        entries[key]?.let { return it }
        entries.ensureOpen()
        val content = fetcher(destination) ?: return null
        currentCoroutineContext().ensureActive()
        entries.put(key, content)
        return content
    }

    /** 账号先使缓存失效；Ktor 的优雅关闭可能仍在等待在途请求完成。 */
    fun close(owner: HttpClient) {
        entries(owner).close()
    }

    internal class Entries(
        private val ownerJob: Job,
        private val timeSource: TimeSource = TimeSource.Monotonic,
    ) {
        private class Entry(
            val content: DataHolder.Content,
            val writtenAt: TimeMark,
        )

        private val lock = reentrantLock()
        private val values = linkedMapOf<String, Entry>()
        private var closed = false

        fun ensureOpen() = lock.withLock {
            ownerJob.ensureActive()
            if (closed) throw CancellationException("详情缓存所属客户端已关闭")
        }

        operator fun get(key: String): DataHolder.Content? = lock.withLock {
            if (closed || !ownerJob.isActive) return@withLock null
            removeExpired()
            values[key]?.content
        }

        fun put(key: String, content: DataHolder.Content) = lock.withLock {
            ensureOpen()
            removeExpired()
            values.remove(key)
            while (values.size >= MAX_ENTRIES) values.remove(values.keys.first())
            values[key] = Entry(content, timeSource.markNow())
        }

        fun close() = lock.withLock {
            closed = true
            values.clear()
        }

        private fun removeExpired() {
            values.entries.removeAll { it.value.writtenAt.elapsedNow() >= 10.minutes }
        }

        private companion object {
            const val MAX_ENTRIES = 100
        }
    }
}

fun zhihuContentDetailUrl(destination: NavDestination): String? = when (destination) {
    is Article -> {
        when (destination.type) {
            ArticleType.Article -> "https://www.zhihu.com/api/v4/articles/${destination.id}"
            ArticleType.Answer -> "https://www.zhihu.com/api/v4/answers/${destination.id}"
        }
    }

    is Question -> {
        "https://www.zhihu.com/api/v4/questions/${destination.questionId}"
    }

    is Pin -> {
        "https://www.zhihu.com/api/v4/pins/${destination.id}"
    }

    else -> {
        null
    }
}

fun zhihuContentDetailInclude(destination: NavDestination): String = when (destination) {
    is Article -> {
        when (destination.type) {
            ArticleType.Article -> "content,topics,paid_info,can_comment,excerpt,thanks_count,voteup_count,comment_count,visited_count,relationship,ip_info,relationship.vote,author.badge_v2"
            ArticleType.Answer -> ".settings,content,editable_content,paid_info,can_comment,excerpt,thanks_count,voteup_count,comment_count,visited_count,attachment,reaction,ip_info,pagination_info,endorsements,question.topics,question.author,reaction.relation.voting,author.badge_v2,settings.table_of_contents.enabled"
        }
    }

    is Question -> {
        "read_count,visit_count,answer_count,voteup_count,comment_count,follower_count,detail,excerpt,author,relationship.is_following,topics"
    }

    is Pin -> {
        "topics"
    }

    else -> {
        ""
    }
}

suspend fun fetchZhihuContentDetail(
    destination: NavDestination,
    fetchJson: suspend (String, String) -> JsonObject?,
): DataHolder.Content? {
    val url = zhihuContentDetailUrl(destination) ?: return null
    val include = zhihuContentDetailInclude(destination)
    val json = fetchJson(url, include) ?: return null

    // 预取、朗读和导出共用请求地址作为缓存键，不能把其他内容写到目标名下。
    return when (destination) {
        is Article -> decodeArticleContentDetail(destination, json)
        is Question -> decodeQuestionContentDetail(json).takeIf { it.id == destination.questionId }
        is Pin -> decodePinContentDetail(json).takeIf { it.id.toLongOrNull() == destination.id }
        else -> null
    }
}

fun decodeArticleContentDetail(
    article: Article,
    json: JsonObject,
): DataHolder.Content? {
    val normalizedJson = normalizeLongIdContentDetailJson(json)
    return when (article.type) {
        ArticleType.Answer -> ZhihuJson.decodeJson<DataHolder.Answer>(normalizedJson).takeIf { it.id == article.id }
        ArticleType.Article -> ZhihuJson.decodeJson<DataHolder.Article>(normalizedJson).takeIf { it.id == article.id }
    }
}

fun decodeQuestionContentDetail(json: JsonObject): DataHolder.Question =
    ZhihuJson.decodeJson(normalizeLongIdContentDetailJson(json))

fun decodePinContentDetail(json: JsonObject): DataHolder.Pin =
    ZhihuJson.decodeJson(json)

private fun normalizeLongIdContentDetailJson(jo: JsonObject): JsonObject = buildJsonObject {
    jo.entries.forEach { (key, value) ->
        if (key == "id") {
            put(key, JsonPrimitive(value.jsonPrimitive.long))
        } else {
            put(key, value)
        }
    }
}
