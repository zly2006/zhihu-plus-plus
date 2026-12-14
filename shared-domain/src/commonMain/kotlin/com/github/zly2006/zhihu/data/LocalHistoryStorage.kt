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
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.Topic
import com.github.zly2006.zhihu.navigation.withReadingQueueSource
import com.github.zly2006.zhihu.platform.AppTextFile
import com.github.zly2006.zhihu.platform.DiskTextFile
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.util.AppLog
import kotlinx.atomicfu.locks.reentrantLock
import kotlinx.atomicfu.locks.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement

const val HISTORY_RECORDING_ENABLED_KEY = "historyRecordingEnabled"

private typealias HistoryEntries = LinkedHashMap<NavDestination, NavDestination>

/** 浏览历史只保留能回到内容详情的页面；设置、历史页等工具路由不写也不读。 */
private fun NavDestination.visitSnapshot(): NavDestination? = when (this) {
    is Article -> copy(avatarSrc = null, readingQueueSourceId = null)
    is Person -> copy()
    is Pin, is Question, is Topic -> withReadingQueueSource(null)
    else -> null
}

private fun HistoryEntries.removeVisit(destination: NavDestination): Boolean {
    val before = size
    when (destination) {
        // 旧人物路由可能只有 token，解析 ID 后仍相等但 hash 不同。
        is Person -> entries.removeAll { it.key == destination }

        is Topic -> entries.removeAll { (it.key as? Topic)?.id == destination.id }

        else -> remove(destination)
    }
    return size != before
}

/** 每个文件按调用顺序串行读改写；原生端在后台执行，损坏数据不能被空快照覆盖。 */
class LocalHistoryStorage(
    file: AppTextFile,
    private val settings: SettingsStore,
) {
    constructor(file: Path, settings: SettingsStore) : this(DiskTextFile(file), settings)

    private val owner = fileOwnersLock.withLock { fileOwners.getOrPut(file.key) { FileOwner(file) } }

    val recordingEnabled: Boolean
        get() = settings.getBoolean(HISTORY_RECORDING_ENABLED_KEY, true)

    suspend fun read(): Array<NavDestination> = owner.mutex.withLock {
        withContext(Dispatchers.Default) {
            owner
                .read()
                .values
                .toTypedArray()
                .apply { reverse() }
        }
    }

    internal suspend fun add(destination: NavDestination) {
        val key = destination.visitSnapshot() ?: return
        owner.mutex.withLock {
            withContext(Dispatchers.Default) {
                if (!recordingEnabled) return@withContext
                val entries = owner.read()

                /** 只带 ID 的跳转不能覆盖详情页保存的标题和摘要。 */
                val previous = entries[key]
                val entry = when (key) {
                    is Pin -> {
                        (previous as? Pin)?.let { saved ->
                            if (key.excerpt.isBlank()) saved.copy(authorName = key.authorName.ifBlank { saved.authorName }) else key
                        } ?: key
                    }

                    is Article -> {
                        (previous as? Article)
                            ?.excerpt
                            ?.takeIf { key.excerpt.isNullOrBlank() }
                            ?.let { key.copy(excerpt = it) } ?: key
                    }

                    else -> {
                        key
                    }
                }
                entries.removeVisit(key)
                entries[entry] = entry
                while (entries.size > 1000) entries.remove(entries.keys.first())
                owner.write(entries)
            }
        }
    }

    suspend fun remove(destinations: Set<NavDestination>) {
        if (destinations.isEmpty()) return
        update {
            for (destination in destinations) {
                removeVisit(destination.withReadingQueueSource(null))
            }
        }
    }

    suspend fun clearAndSave() = update { clear() }

    fun setRecordingEnabled(enabled: Boolean) {
        settings.putBoolean(HISTORY_RECORDING_ENABLED_KEY, enabled)
    }

    private suspend fun update(change: HistoryEntries.() -> Unit) = owner.mutex.withLock {
        withContext(Dispatchers.Default) { owner.write(owner.read().apply(change)) }
    }

    companion object {
        private val historyJson = Json { ignoreUnknownKeys = true }
        private val visitTypes = setOf(
            Article.serializer().descriptor.serialName,
            Person.serializer().descriptor.serialName,
            Pin.serializer().descriptor.serialName,
            Question.serializer().descriptor.serialName,
            Topic.serializer().descriptor.serialName,
        )
        private val fileOwnersLock = reentrantLock()
        private val fileOwners = mutableMapOf<String, FileOwner>()

        /** 包括获取存储在内的历史写入都是附带动作，失败不能让已经显示的内容变成错误页。 */
        suspend fun recordVisit(destination: NavDestination, storage: () -> LocalHistoryStorage) {
            try {
                storage().add(destination)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLog.w("LocalHistoryStorage", "本地浏览记录保存失败：${error::class.simpleName}")
            }
        }
    }

    private class FileOwner(
        private val file: AppTextFile,
    ) {
        val mutex = Mutex()

        /** 只保留可回访内容；读取跳过旧工具路由和坏记录，下次写入时一起删除。 */
        fun read(): HistoryEntries {
            val entries = HistoryEntries()
            val text = file.read() ?: return entries
            for (element in historyJson.decodeFromString<List<JsonElement>>(text)) {
                val json = element as? JsonObject
                val type = (json?.get("type") as? JsonPrimitive)?.takeIf { it.isString }?.content
                if (json == null || type == null || type !in visitTypes) continue
                val entry = try {
                    historyJson.decodeFromJsonElement<NavDestination>(json).visitSnapshot()
                } catch (_: SerializationException) {
                    null
                } ?: continue
                entries.removeVisit(entry)
                entries[entry] = entry
            }
            return entries
        }

        fun write(entries: HistoryEntries) {
            file.write(historyJson.encodeToString(entries.values.toTypedArray()))
        }
    }
}
