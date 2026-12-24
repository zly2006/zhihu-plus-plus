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
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * 统一逻辑返回栈中的通用页面条目，独立持有该页的 [ViewModelStore] 与 [Lifecycle]。
 */
@Stable
open class NavBackStackEntry<out T>(
    val id: String,
    val destination: T,
) : ViewModelStoreOwner,
    LifecycleOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()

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

    fun destroy() {
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        }
        viewModelStore.clear()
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
