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
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.ZhihuVotersResponse
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** 回答和想法共用相同的分页和重试语义；总数仍由所属内容持有。 */
class VotersPageState(
    private val initialUrl: String,
) {
    private val authors = mutableStateListOf<DataHolder.Author>()
    val items: List<DataHolder.Author> get() = authors.toList()
    private var nextUrl by mutableStateOf<String?>(null)
    val canLoadMore: Boolean get() = nextUrl != null
    private var activeLoad by mutableStateOf<Job?>(null)
    val loading: Boolean get() = activeLoad != null
    var firstPage by mutableStateOf(true)
        private set
    val refreshing: Boolean get() = loading && firstPage && authors.isNotEmpty()
    private var failure by mutableStateOf<(() -> String)?>(null)
    val error: String? get() = failure?.invoke()

    /** 详情或票态更新后旧请求失效，已显示的名单保留到新首页成功返回。 */
    internal fun cancelLoad() {
        activeLoad?.cancel()
        activeLoad = null
    }

    fun load(
        environment: ZhihuApiEnvironment,
        scope: CoroutineScope,
        reset: Boolean,
        onTotal: (Int) -> Unit,
    ) {
        if (loading) return
        val owner = environment.accountClient
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val request = coroutineContext.job
            activeLoad = request
            firstPage = reset || nextUrl == null
            failure = null
            try {
                val url = (if (reset) initialUrl else nextUrl ?: initialUrl).replace("http://", "https://")
                val response = environment.fetchJson(url, "") ?: throw DisplayFailure { DomainStrings.votersEmptyResponse }
                val page = ZhihuJson.decodeJson<ZhihuVotersResponse>(response)
                if (activeLoad !== request || !owner.isCurrent || owner !== environment.accountClient) return@launch
                if (reset) authors.clear()
                val ids = authors.mapTo(mutableSetOf()) { it.id }
                authors.addAll(page.data.filter { ids.add(it.id) })
                onTotal(page.paging.totals)
                nextUrl = page.paging.next.takeUnless { page.paging.isEnd || it.isBlank() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (activeLoad === request && owner.isCurrent && owner === environment.accountClient) failure = zhihuFetchFailureText(e)
            } finally {
                if (activeLoad === request) activeLoad = null
            }
        }
    }
}
