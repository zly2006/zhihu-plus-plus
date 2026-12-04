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

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.zly2006.zhihu.ui.navigation.LocalAppNavEntry

internal val LocalRefreshShortcutDispatcher = staticCompositionLocalOf<RefreshShortcutDispatcher?> { null }
private val LocalRefreshShortcutActive = staticCompositionLocalOf<() -> Boolean> { { true } }

/** 导航访问 ID 标识栏位；无对应刷新动作时不把快捷键转发给其他栏。 */
internal class RefreshShortcutDispatcher {
    private class Panes(
        val primary: String?,
        val secondary: String?,
        val isCurrent: () -> Boolean,
    )

    private class Target(
        val entryId: String,
        val active: () -> Boolean,
        val refresh: () -> Unit,
    )

    private var panes by mutableStateOf<Panes?>(null)
    private var selectedEntry by mutableStateOf<String?>(null)
    private val targets = mutableStateListOf<Target>()

    val hasTarget: Boolean get() = currentTarget() != null

    fun showPanes(primary: String?, secondary: String?, isCurrent: () -> Boolean): () -> Unit {
        val layout = Panes(primary, secondary, isCurrent)
        selectedEntry = null
        panes = layout
        return { if (panes === layout) panes = null }
    }

    fun select(entryId: String) {
        val layout = panes ?: return
        if ((entryId == layout.primary || entryId == layout.secondary) && layout.isCurrent()) selectedEntry = entryId
    }

    fun register(entryId: String, active: () -> Boolean, refresh: () -> Unit): () -> Unit {
        val target = Target(entryId, active, refresh)
        targets += target
        return { targets -= target }
    }

    fun dispatch(): Boolean {
        val target = currentTarget() ?: return false
        target.refresh()
        return true
    }

    private fun currentTarget(): Target? {
        val layout = panes?.takeIf { it.isCurrent() } ?: return null
        val entryId = selectedEntry ?: layout.primary ?: return null
        return targets.singleOrNull { it.entryId == entryId && it.active() }
    }
}

@Composable
fun BindRefreshShortcutPanes(primary: String?, secondary: String?, isCurrent: () -> Boolean) {
    val dispatcher = LocalRefreshShortcutDispatcher.current ?: return
    val current by rememberUpdatedState(isCurrent)
    DisposableEffect(dispatcher, primary, secondary) {
        val unbind = dispatcher.showPanes(primary, secondary) { current() }
        onDispose(unbind)
    }
}

/** 点击非焦点内容也能选中栏位，但不消费鼠标事件或抢走现有焦点。 */
@Composable
fun Modifier.refreshShortcutPane(entryId: String): Modifier {
    val dispatcher = LocalRefreshShortcutDispatcher.current ?: return this
    return onFocusChanged { if (it.hasFocus) dispatcher.select(entryId) }
        .focusGroup()
        .pointerInput(dispatcher, entryId) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                dispatcher.select(entryId)
            }
        }
}

/** 预组合的分页不参与当前栏刷新。 */
@Composable
fun RefreshShortcutScope(active: () -> Boolean, content: @Composable () -> Unit) {
    val parent = LocalRefreshShortcutActive.current
    val current by rememberUpdatedState(active)
    val combined = remember(parent) { { parent() && current() } }
    CompositionLocalProvider(LocalRefreshShortcutActive provides combined, content = content)
}

@Composable
fun RegisterRefreshShortcut(onRefresh: () -> Unit) {
    val dispatcher = LocalRefreshShortcutDispatcher.current ?: return
    val entryId = LocalAppNavEntry.current?.id ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val active = LocalRefreshShortcutActive.current
    val textToolbar = LocalTextToolbar.current
    val refresh by rememberUpdatedState(onRefresh)
    DisposableEffect(dispatcher, entryId, lifecycle, active, textToolbar) {
        val unregister = dispatcher.register(
            entryId,
            active = { lifecycle.currentState == Lifecycle.State.RESUMED && active() && textToolbar.status != TextToolbarStatus.Shown },
            refresh = { refresh() },
        )
        onDispose(unregister)
    }
}

/** 浏览器的强制重载组合键留给宿主。 */
internal fun KeyEvent.isRefreshShortcut(): Boolean = type == KeyEventType.KeyDown &&
    !isAltPressed &&
    !isShiftPressed &&
    when (key) {
        Key.F5 -> !isCtrlPressed && !isMetaPressed
        Key.R -> isCtrlPressed != isMetaPressed
        else -> false
    }
