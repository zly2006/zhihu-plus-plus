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

package com.github.zly2006.zhihu.ui.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.viewmodel.AccountScopedViewModelStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

private val LocalVisitViewModelStoreOwner = staticCompositionLocalOf<ViewModelStoreOwner?> { null }
private val LocalAccountViewModelStoreOwner = staticCompositionLocalOf<ViewModelStoreOwner?> { null }

/** 当前导航 entry 保存账号子 store；主线程同步检查补上账号流与重组的调度间隙。 */
@Composable
private fun rememberAccountViewModelStore(): ViewModelStoreOwner? {
    val inherited = LocalAccountViewModelStoreOwner.current
    if (inherited != null && LocalViewModelStoreOwner.current === inherited) return inherited
    val accounts = rememberZhihuAccountStore()
    val stores = viewModel { AccountScopedViewModelStore(accounts) }
    return stores.current()
}

/** 默认 VM 归账号；访问状态和 SaveableStateRegistry 仍归原 entry，不重建整页组合。 */
@Composable
fun AccountViewModelStoreProvider(content: @Composable () -> Unit) {
    val visitOwner = checkNotNull(LocalViewModelStoreOwner.current)
    if (visitOwner === LocalAccountViewModelStoreOwner.current) {
        content()
        return
    }
    val accountOwner = rememberAccountViewModelStore() ?: return
    CompositionLocalProvider(
        LocalVisitViewModelStoreOwner provides visitOwner,
        LocalAccountViewModelStoreOwner provides accountOwner,
        LocalViewModelStoreOwner provides accountOwner,
        content = content,
    )
}

/** 阅读访问、滚动和选择状态显式使用此 owner，不随账号客户端重建。 */
@Composable
fun rememberVisitViewModelStoreOwner(): ViewModelStoreOwner {
    val owner = checkNotNull(LocalViewModelStoreOwner.current)
    return if (owner === LocalAccountViewModelStoreOwner.current) {
        checkNotNull(LocalVisitViewModelStoreOwner.current)
    } else {
        owner
    }
}

private class AccountTasks : ViewModel()

/** 保留组合的 UI 调度器；页面离开组合或账号 store 清理时均取消，不触碰页面草稿。 */
@Composable
fun rememberAccountCoroutineScope(): CoroutineScope {
    val accountJob = rememberAccountViewModelStore()?.let { owner ->
        viewModel(viewModelStoreOwner = owner) { AccountTasks() }.viewModelScope.coroutineContext.job
    }
    val compositionScope = rememberCoroutineScope()
    val scope = remember(accountJob, compositionScope) {
        val job = Job(compositionScope.coroutineContext.job)
        if (accountJob == null || !accountJob.isActive) job.cancel()
        CoroutineScope(compositionScope.coroutineContext + job)
    }
    DisposableEffect(accountJob, scope) {
        val cancellation = accountJob?.invokeOnCompletion { scope.cancel() }
        onDispose {
            cancellation?.dispose()
            scope.cancel()
        }
    }
    return scope
}

/** 加载既随页面 effect 键重启，也随隐藏 entry 的账号 owner 清理而取消。 */
@Composable
fun AccountLaunchedEffect(vararg keys: Any?, block: suspend CoroutineScope.() -> Unit) {
    val scope = rememberAccountCoroutineScope()
    DisposableEffect(scope, *keys) {
        val job = scope.launch(block = block)
        onDispose { job.cancel() }
    }
}
