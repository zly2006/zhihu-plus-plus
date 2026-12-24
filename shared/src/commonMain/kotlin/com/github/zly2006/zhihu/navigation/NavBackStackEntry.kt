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

package com.github.zly2006.zhihu.navigation

import androidx.compose.runtime.Stable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * 托管返回栈条目的 [ViewModelStore]，绑定到宿主 [ViewModelStoreOwner]（如 Android `MainActivity`）。
 *
 * 配置变更（旋屏、深色模式、分屏、字号切换）时宿主 ViewModel 存活，重建后的同 `entryId` 条目
 * 重新认领原 [ViewModelStore]；仅在条目真正出栈或宿主最终销毁时释放。
 */
internal class NavBackStackViewModelStore : ViewModel() {
    private val stores = mutableMapOf<String, ViewModelStore>()

    fun getOrCreate(entryId: String): ViewModelStore = stores.getOrPut(entryId) { ViewModelStore() }

    fun clearEntry(entryId: String) {
        stores.remove(entryId)?.clear()
    }

    fun retainForPrefix(
        prefix: String,
        activeEntryIds: Set<String>,
    ) {
        val iterator = stores.iterator()
        while (iterator.hasNext()) {
            val (id, store) = iterator.next()
            if (id.startsWith(prefix) && id !in activeEntryIds) {
                store.clear()
                iterator.remove()
            }
        }
    }

    override fun onCleared() {
        stores.values.forEach(ViewModelStore::clear)
        stores.clear()
    }
}

/**
 * 统一逻辑返回栈中的通用页面条目，独立持有该页的 [ViewModelStore] 与 [Lifecycle]。
 */
@Stable
open class NavBackStackEntry<out T>(
    val id: String,
    val destination: T,
    private val viewModelStoreProvider: ((String) -> ViewModelStore)? = null,
    private val onClearViewModelStore: ((String) -> Unit)? = null,
) : ViewModelStoreOwner,
    LifecycleOwner {
    private val localViewModelStore: ViewModelStore? =
        if (viewModelStoreProvider == null) ViewModelStore() else null

    override val viewModelStore: ViewModelStore
        get() = viewModelStoreProvider?.invoke(id) ?: checkNotNull(localViewModelStore)

    @Suppress("VisibleForTests")
    private val lifecycleRegistry = LifecycleRegistry.createUnsafe(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry

    init {
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    fun setLifecycleState(targetState: Lifecycle.State) {
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED && lifecycleRegistry.currentState != targetState) {
            lifecycleRegistry.currentState = targetState
        }
    }

    /** 仅结束当前条目的 [Lifecycle]（配置变更重建组合时调用，保留宿主托管的 [ViewModelStore]）。 */
    fun destroyLifecycleOnly() {
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        }
    }

    /** 条目真正出栈或无宿主托管销毁时调用，同步释放 [Lifecycle] 与 [ViewModelStore]。 */
    fun destroy() {
        destroyLifecycleOnly()
        onClearViewModelStore?.invoke(id) ?: localViewModelStore?.clear()
    }
}

enum class PaneSlot {
    Full,
    Left,
    Right,
}

/**
 * 将同一条逻辑返回栈投影到当前窗口尺寸下的可见区域。
 */
sealed interface ProjectedPanes<E : NavBackStackEntry<*>> {
    val activeEntries: List<E>

    data class SinglePane<E : NavBackStackEntry<*>>(
        val top: E,
        val previous: E?,
    ) : ProjectedPanes<E> {
        override val activeEntries: List<E> get() = listOf(top)
    }

    data class DualPane<E : NavBackStackEntry<*>>(
        val left: E,
        val right: E?,
        val backTargetPane: PaneSlot?,
        val backRevealedEntry: E?,
    ) : ProjectedPanes<E> {
        override val activeEntries: List<E> get() = listOfNotNull(left, right)
    }
}
