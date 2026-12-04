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
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.account.ZhihuAccountStore
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** 访问持有此模型；业务 store 按客户端实例划分，不按可能不变的账号资料划分。 */
class AccountScopedViewModelStore(
    private val accounts: ZhihuAccountStore,
) : ViewModel() {
    private var owner: ClientOwner? = null
    private var cleared = false

    private class ClientOwner(
        val client: ZhihuAccountClient,
    ) : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
        var closed by mutableStateOf(false)
            private set
        var closeSubscription: AutoCloseable? = null

        fun release() = client.sessionLock.withLock {
            if (closed) return@withLock
            closed = true
            closeSubscription?.close()
            closeSubscription = null
            client.sessionLock.releaseAfterUnlock { viewModelStore.clear() }
        }
    }

    init {
        // 隐藏的导航条目也必须清理旧账号任务，不能等页面重新进入组合。
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            snapshotFlow { accounts.client }.collect { current() }
        }
    }

    /** 仅从主线程使用；失效客户端不能再提供新业务模型。 */
    fun current(): ViewModelStoreOwner? = accounts.sessionLock.withLock {
        if (cleared) return@withLock null
        val client = accounts.client
        if (owner?.client !== client) {
            owner?.release()
            owner = if (client.isCurrent) createOwner(client) else null
        }
        owner?.takeIf { !it.closed && client.isCurrent }
    }

    override fun onCleared() {
        cleared = true
        owner?.release()
        owner = null
    }

    private fun createOwner(client: ZhihuAccountClient): ClientOwner = ClientOwner(client).also { next ->
        next.closeSubscription = client.invokeOnClose {
            // 外部会话事件也可能在其它线程关闭 client；只在主线程清理捕获的那一代。
            viewModelScope.launch { next.release() }
        }
    }
}
