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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.zly2006.zhihu.data.ZhihuJson.decodeJson
import com.github.zly2006.zhihu.data.ZhihuPaging
import com.github.zly2006.zhihu.i18n.DomainStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

abstract class PaginationViewModel<T : Any>(
    private val retainPagingOnRefreshFailure: Boolean = false,
) : ViewModel() {
    protected val mutableData = mutableStateListOf<T>()
    val allData: List<T> get() = mutableData.toList()
    var isLoading: Boolean by mutableStateOf(false)
        protected set
    var errorText by mutableStateOf<(() -> String)?>(null)
        protected set
    val errorMessage: String? get() = errorText?.invoke()
    protected var lastPaging: ZhihuPaging? by mutableStateOf(null)
    protected var isRefreshPending by mutableStateOf(false)
        protected set
    val isRefreshingPage: Boolean get() = isLoading && isRefreshPending

    /** 刷新失败后即使恢复了原分页游标，重试目标仍是第一页。 */
    val isRefreshFailure: Boolean get() = errorText != null && (isRefreshPending || retryFirstPage)
    open val isEnd: Boolean get() = lastPaging?.isEnd == true
    open val hasNextPage: Boolean get() = lastPaging?.let { !it.isEnd && it.next.isNotBlank() } == true
    val pageGeneration: Int get() = pagingGeneration
    private var currentJob: Job? = null
    private var pagingBeforeRefresh: ZhihuPaging? = null
    private var retryFirstPage by mutableStateOf(false)
    protected var pagingGeneration = 0
        private set

    open fun refresh(environment: PaginationEnvironment) {
        resetForRefresh()
        loadMore(environment)
    }

    /** 重置一轮分页但不发请求；混合推荐需要同时重置两个来源后再并行加载。 */
    internal open fun resetForRefresh() {
        if (retainPagingOnRefreshFailure && !isRefreshPending) pagingBeforeRefresh = lastPaging
        retryFirstPage = false
        pagingGeneration++
        currentJob?.cancel()
        currentJob = null
        isLoading = false
        errorText = null
        isRefreshPending = true
        lastPaging = null
    }

    /** 准备阶段允许失败或挂起；返回的动作只能提交已经准备好的值。 */
    protected open fun preparePageMetadata(json: JsonObject): () -> Unit = {}

    protected open suspend fun prepareResponse(environment: PaginationEnvironment, data: List<T>, rawData: JsonArray): () -> Unit = {
        if (isRefreshPending) {
            mutableData.clear()
            isRefreshPending = false
        }
        mutableData.addAll(data)
    }

    /** 候选只用于显示；结束回调不提交分页，错误仍由原请求处理。 */
    protected open fun previewPage(environment: PaginationEnvironment, data: List<T>, rawData: JsonArray): ((Throwable?) -> Unit)? = null

    protected suspend fun commitPage(
        environment: PaginationEnvironment,
        data: List<T>,
        rawData: JsonArray,
        paging: ZhihuPaging? = null,
        metadata: JsonObject? = null,
        onCommit: () -> Unit = {},
    ) {
        val generation = pagingGeneration
        val owner = environment.accountClient
        currentCoroutineContext().ensureActive()
        if (!owner.isCurrent) return
        val finishPreview = previewPage(environment, data, rawData)
        try {
            val commit = prepareResponse(environment, data, rawData)
            val commitMetadata = metadata?.let(::preparePageMetadata)
            currentCoroutineContext().ensureActive()
            if (generation != pagingGeneration || !owner.isCurrent || environment.accountClient !== owner) {
                finishPreview?.invoke(CancellationException("分页请求已失效"))
                return
            }
            Snapshot.withMutableSnapshot {
                commit()
                if (paging != null) lastPaging = paging
                commitMetadata?.invoke()
                onCommit()
                finishPreview?.invoke(null)
            }
        } catch (error: Throwable) {
            finishPreview?.invoke(error)
            throw error
        }
    }

    protected abstract suspend fun fetchFeeds(environment: PaginationEnvironment)

    protected suspend fun loadJsonPage(
        environment: PaginationEnvironment,
        fetch: suspend () -> JsonObject?,
        decode: suspend (JsonArray) -> List<T>,
    ) {
        val generation = pagingGeneration
        val owner = environment.accountClient
        try {
            val json = fetch() ?: throw PageFormatException { DomainStrings.emptyResponse }
            currentCoroutineContext().ensureActive()
            if (generation != pagingGeneration || !owner.isCurrent || environment.accountClient !== owner) return

            val jsonArray = json["data"] as? JsonArray
                ?: throw PageFormatException { DomainStrings.missingList }
            val paging = (json["paging"] as? JsonObject)?.decodePaging()
            val data = decode(jsonArray)
            currentCoroutineContext().ensureActive()
            if (generation != pagingGeneration || !owner.isCurrent || environment.accountClient !== owner) return
            commitPage(environment, data, jsonArray, paging, json)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (generation == pagingGeneration && owner.isCurrent && environment.accountClient === owner) {
                environment.handleFetchFailure(this::class.simpleName, e)
                if (generation == pagingGeneration && owner.isCurrent && environment.accountClient === owner) errorHandle(e)
            }
        } finally {
            if (generation == pagingGeneration && owner.isCurrent && environment.accountClient === owner) isLoading = false
        }
    }

    open fun loadMore(environment: PaginationEnvironment) {
        launchPageRequest(environment)
    }

    /** 下拉、刷新按钮和追加共用同一个任务，刷新可以取消整条旧分页链。 */
    protected fun launchPageRequest(environment: PaginationEnvironment): Job? {
        val owner = environment.accountClient
        if (isLoading || isEnd || !owner.isCurrent) return null
        retryFirstPage = false
        errorText = null
        isLoading = true
        val generation = pagingGeneration
        currentJob = viewModelScope.launch {
            try {
                if (!owner.isCurrent || environment.accountClient !== owner) return@launch
                fetchFeeds(environment)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == pagingGeneration && owner.isCurrent && environment.accountClient === owner) errorHandle(e)
            } finally {
                if (generation == pagingGeneration && owner.isCurrent && environment.accountClient === owner) isLoading = false
            }
        }
        return currentJob
    }

    open fun retry(environment: PaginationEnvironment) {
        if (errorText == null) return
        if (retryFirstPage) resetForRefresh()
        loadMore(environment)
    }

    protected fun errorHandle(e: Exception) {
        if (e !is CancellationException) {
            if (retainPagingOnRefreshFailure && isRefreshPending && pagingBeforeRefresh != null) {
                lastPaging = pagingBeforeRefresh
                isRefreshPending = false
                retryFirstPage = true
            }
            errorText = zhihuFetchFailureText(e)
            isLoading = false
        }
    }
}

/** 只有明确到达末页才允许缺少下一页地址。 */
internal fun JsonObject.decodePaging(
    terminal: Boolean = (this["is_end"] ?: this["isEnd"])?.jsonPrimitive?.booleanOrNull == true,
): ZhihuPaging = decodeJson(if (terminal && "next" !in this) JsonObject(this + ("next" to JsonPrimitive(""))) else this)
