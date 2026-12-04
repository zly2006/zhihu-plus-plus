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

package com.github.zly2006.zhihu.filter

import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.account.accountIdentityKey
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.OnlineHistoryItem
import com.github.zly2006.zhihu.data.ZhihuJson.decodeJson
import com.github.zly2006.zhihu.data.ZhihuPaging
import com.github.zly2006.zhihu.data.navDestination
import com.github.zly2006.zhihu.data.target
import com.github.zly2006.zhihu.navigation.resolveContent
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.filter.ContentOpenEvent
import com.github.zly2006.zhihu.viewmodel.filter.ContentOpenEventDao
import com.github.zly2006.zhihu.viewmodel.filter.RemoteHistoryProgress
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlin.time.Clock

internal const val REMOTE_HISTORY_FIRST_URL =
    "https://api.zhihu.com/unify-consumption/read_history?offset=0&limit=50"

/** 同一首页所有者共享同步任务；进度由注入的历史库按账号维护，不读取旧全局设置水位。 */
class RemoteHistorySync(
    private val settingsStore: SettingsStore,
    private val historyDao: ContentOpenEventDao,
) {
    private var job: Job? = null
    private var jobAccountId: String? = null
    private var jobClient: ZhihuAccountClient? = null
    private var recentPage = CompletableDeferred(Unit)
    private val revision = MutableStateFlow(0)
    val importedRevision = revision.asStateFlow()

    fun start(scope: CoroutineScope, environment: PaginationEnvironment, accountId: String): Job? {
        if (accountId.isBlank()) return null
        val owner = environment.accountClient
        if (!owner.isCurrent) return null
        if (job?.isActive == true && jobAccountId == accountId && jobClient === owner) return job
        job?.cancel()
        jobAccountId = accountId
        jobClient = owner

        fun checkOwner() {
            if (!owner.isCurrent || environment.accountClient !== owner || owner.load().accountIdentityKey() != accountId) {
                throw CancellationException("Remote history account changed")
            }
        }
        val pageReady = CompletableDeferred<Unit>()
        recentPage = pageReady
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                checkOwner()
                val progress = historyDao.beginRemoteHistorySync(accountId, Clock.System.now().toEpochMilliseconds()) ?: return@launch
                sync(environment, progress, ::checkOwner, pageReady)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e("RemoteHistorySync", "Failed to sync remote reading history", e)
            } finally {
                pageReady.complete(Unit)
            }
        }
        return job
    }

    // 推荐请求立即发出，历史同步缓慢时不能无限阻塞信息流。
    suspend fun awaitRecentPage() {
        withTimeoutOrNull(300L) { recentPage.await() }
    }

    /** 只读取历史；与前台过滤流水线不同，不额外记录曝光。 */
    suspend fun filterRemoteReads(items: List<FeedDisplayItem>): List<FeedDisplayItem> {
        if (!settingsStore.getBoolean("enableContentFilter", true) || settingsStore.getBoolean("reverseBlock", false)) return items
        val identities = items.associateWith { item ->
            item.navDestination
                ?.let(ContentOpenEventSupport::toTrackedContentIdentity)
                ?.let { "${it.type}:${it.id}" }
        }
        val read = historyDao.getRemotelySyncedContentKeysByKeys(identities.values.filterNotNull()).toSet()
        return items.filter { item ->
            item.feed
                ?.target
                ?.author
                ?.isFollowing == true ||
                identities[item] !in read
        }
    }

    private suspend fun sync(environment: PaginationEnvironment, progress: RemoteHistoryProgress, checkOwner: () -> Unit, pageReady: CompletableDeferred<Unit>) {
        val boundary = progress.readTime
        var newest = boundary
        var previousReadTime = Long.MAX_VALUE
        var ordered = true
        var url = REMOTE_HISTORY_FIRST_URL
        val requested = mutableSetOf<String>()
        var scanned = 0
        var unsupported = 0
        while (requested.add(url)) {
            checkOwner()
            val response = withTimeout(15_000L) { environment.fetchJson(url, "") }
                ?: error("远端历史没有返回 JSON")
            checkOwner()
            val rawItems = response["data"] as? JsonArray ?: error("远端历史缺少 data")
            val items = rawItems.map { decodeJson<OnlineHistoryItem>(it) }
            val paging = response["paging"]?.let { decodeJson<ZhihuPaging>(it) }
                ?: error("远端历史缺少 paging")
            items.forEach {
                val time = it.data.extra.readTime
                if (time > previousReadTime) ordered = false
                previousReadTime = time
                newest = maxOf(newest, time)
            }
            val events = items
                .mapNotNull { item ->
                    val destination = runCatching { resolveContent(item.data.action.url) }.getOrNull()
                        ?: return@mapNotNull null
                    val identity = ContentOpenEventSupport.toTrackedContentIdentity(destination) ?: return@mapNotNull null
                    ContentOpenEvent(
                        contentType = identity.type,
                        contentId = identity.id,
                        questionId = item.data.extra.questionToken
                            .toLongOrNull(),
                        openFrom = "remote_sync",
                        openedAt = item.data.extra.readTime * 1000,
                    )
                }.distinctBy { "${it.contentType}:${it.contentId}" }
            // 接口按阅读时间倒序；需越过本账号已完整导入的水位，整页已知不代表后页没有新内容。
            val crossedBoundary = boundary > 0 && ordered && items.any { it.data.extra.readTime < boundary }
            val completed = paging.isEnd || crossedBoundary
            checkOwner()
            if (!historyDao.commitRemoteHistoryPage(progress.accountId, progress.generation, events, newest.takeIf { completed })) return
            scanned += items.size
            unsupported += items.size - events.size
            if (events.isNotEmpty()) revision.value++
            pageReady.complete(Unit)
            if (completed) {
                AppLog.i("RemoteHistorySync", "Completed pages=${requested.size} records=$scanned unmappedOrDuplicate=$unsupported end=${paging.isEnd} incremental=${boundary > 0}")
                return
            }
            val next = Url(paging.next)
            require(
                next.protocol == URLProtocol.HTTPS &&
                    next.host == "api.zhihu.com" &&
                    next.encodedPath == "/unify-consumption/read_history" &&
                    paging.next !in requested,
            ) { "远端历史分页地址无效" }
            url = paging.next
        }
    }
}
