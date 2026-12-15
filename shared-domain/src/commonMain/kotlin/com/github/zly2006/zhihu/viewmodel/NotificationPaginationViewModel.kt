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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.account.ZhihuRequestProfile
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.NotificationsStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.confirmedZhihuJson
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpMethod
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.cancellation.CancellationException

/** 消息概览可能只有分类或会话，缺少两者的响应不能用默认值清零未读数。 */
suspend fun HttpResponse.confirmedNotificationPage(url: String): JsonObject {
    val page = confirmedZhihuJson(url, HttpMethod.Get, DomainStrings::networkFailed)
    if (page == null || (page["head"] !is JsonArray && page["data"] !is JsonArray)) {
        throw DisplayFailure { DomainStrings.invalidResponse }
    }
    return page
}

abstract class NotificationPaginationViewModel<T : Any> : PaginationViewModel<T>() {
    protected abstract val initialUrl: String

    protected fun resolvePageUrl(): String = lastPaging?.next ?: initialUrl

    private var accountClient: HttpClient? = null
    private var manualRefresh by mutableStateOf(false)

    /** 列表提交后还可能等待已读回执或会话资料，不能从列表是否为空推断刷新来源。 */
    val isRefreshingByUser: Boolean get() = isLoading && manualRefresh

    protected fun useAccount(environment: MobileHomeFeedEnvironment): HttpClient {
        val client = environment.httpClient(ZhihuRequestProfile.Mobile)
        if (accountClient !== client) {
            val changed = accountClient != null
            accountClient = client
            if (changed) {
                resetForRefresh()
                mutableData.clear()
                onAccountChanged()
            }
        }
        return client
    }

    protected open fun onAccountChanged() = Unit

    protected fun isCurrentAccount(environment: MobileHomeFeedEnvironment, client: HttpClient): Boolean =
        accountClient === client &&
            environment.accountClient.isCurrent &&
            runCatching { environment.httpClient(ZhihuRequestProfile.Mobile) }.getOrNull() === client

    protected suspend fun requestForAccount(
        environment: MobileHomeFeedEnvironment,
        client: HttpClient,
        url: String,
        method: HttpMethod = HttpMethod.Get,
        block: suspend HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse {
        val owner = environment.accountClient
        check(isCurrentAccount(environment, client)) { "账号已切换" }
        check(owner.httpClient(ZhihuRequestProfile.Mobile) === client) { "账号已切换" }
        return environment.request(url, method, ZhihuRequestProfile.Mobile) {
            if (!owner.isCurrent || environment.accountClient !== owner || !isCurrentAccount(environment, client)) throw CancellationException("请求期间账号已切换")
            block()
        }
    }

    protected suspend fun readAllForAccount(
        environment: MobileHomeFeedEnvironment,
        client: HttpClient,
        entryName: String,
        url: String,
    ) {
        val owner = environment.accountClient
        check(isCurrentAccount(environment, client)) { "账号已切换" }
        check(owner.httpClient(ZhihuRequestProfile.Mobile) === client) { "账号已切换" }
        val confirm = owner.beginNotificationReadAll(entryName)
        requestForAccount(environment, client, url, HttpMethod.Post)
            .confirmedZhihuJson(url, HttpMethod.Post, NotificationsStrings::markCategoriesReadPartial)
        currentCoroutineContext().ensureActive()
        if (owner.isCurrent && isCurrentAccount(environment, client)) confirm()
    }

    override fun loadMore(environment: PaginationEnvironment) {
        useAccount(environment)
        if (!isLoading) manualRefresh = false
        super.loadMore(environment)
    }

    override fun refresh(environment: PaginationEnvironment) {
        useAccount(environment)
        super.refresh(environment)
    }

    fun refreshByUser(environment: PaginationEnvironment) {
        if (isLoading || !environment.accountClient.isCurrent) return
        refresh(environment)
        manualRefresh = true
    }

    /** 空页也有游标；恢复页面不能因列表为空重新启动正在进行的首屏。 */
    fun loadFor(environment: PaginationEnvironment) {
        useAccount(environment)
        if (!isLoading && lastPaging == null && errorText == null) {
            refresh(environment)
        }
    }

    fun loadNextPage(environment: PaginationEnvironment) {
        useAccount(environment)
        if (hasNextPage && errorText == null) loadMore(environment)
    }
}
