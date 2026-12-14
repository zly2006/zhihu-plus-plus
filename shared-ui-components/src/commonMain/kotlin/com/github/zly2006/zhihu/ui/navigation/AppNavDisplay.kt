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

package com.github.zly2006.zhihu.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Search
import com.github.zly2006.zhihu.ui.components.appNavTransition
import top.yukonga.miuix.kmp.nav.core.LocalNavTransitionScope
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitionScope
import kotlin.reflect.KClass

/** 当前正在组合的访问实例；退场条目仍保留自身身份，不能用实时栈顶反推。 */
val LocalAppNavEntry = staticCompositionLocalOf<AppNavEntry?> { null }

/** 两栏共用展示顺序。被新页面遮住的条目保留面板，但不参与交互。 */
class NavEntryOverlayStack {
    internal val layers = mutableStateListOf<NavEntryOverlayHost.OverlayLayer>()

    fun topEntryId(primary: String?, secondary: String?): String? =
        layers.lastOrNull { it.entryId == primary || it.entryId == secondary }?.entryId
}

val LocalNavEntryOverlayStack = staticCompositionLocalOf<NavEntryOverlayStack?> { null }

/** 面板随条目绘制，保留打开面板时的账号、播放器和导航上下文。 */
class NavEntryOverlayHost internal constructor(
    private val entryId: String,
) {
    internal val layers = mutableStateListOf<OverlayLayer>()

    internal class OverlayLayer(
        val entryId: String,
        val key: Any,
        content: @Composable () -> Unit,
    ) {
        var content by mutableStateOf(content)
    }

    @Composable
    fun Overlay(key: Any, content: @Composable () -> Unit) {
        val stack = LocalNavEntryOverlayStack.current
        val context = currentCompositionLocalContext
        val body: @Composable () -> Unit = { CompositionLocalProvider(context, content) }
        val layer = remember(this, key) { OverlayLayer(entryId, key, body) }
        layer.content = body
        DisposableEffect(stack, layer) {
            layers.add(layer)
            stack?.layers?.add(layer)
            onDispose {
                stack?.layers?.remove(layer)
                layers.remove(layer)
            }
        }
    }
}

val LocalNavEntryOverlayHost = staticCompositionLocalOf<NavEntryOverlayHost?> { null }

class AppNavEntryBuilder {
    @PublishedApi
    internal class Definition(
        val transition: NavTransition?,
        val swipeDismiss: NavSwipeDirection?,
        val content: @Composable (NavDestination) -> Unit,
    )

    @PublishedApi
    internal val definitions = mutableMapOf<KClass<*>, Definition>()

    inline fun <reified T : NavDestination> entry(
        transition: NavTransition? = null,
        swipeDismiss: NavSwipeDirection? = null,
        noinline content: @Composable (T) -> Unit,
    ) {
        definitions[T::class] = Definition(transition, swipeDismiss) { destination -> content(destination as T) }
    }

    @Composable
    internal fun Content(
        entry: AppNavEntry,
        wrapper: @Composable (AppNavEntry, @Composable () -> Unit) -> Unit,
    ) {
        wrapper(entry) {
            checkNotNull(definitions[entry.destination::class]) { "未注册页面 ${entry.destination::class.simpleName}" }
                .content(entry.destination)
        }
    }
}

/**
 * contentKey 隔离访问状态，业务目标的 equals/hashCode 保持不变。
 * [interactiveEntryId] 仅用于仍可见、可交互的来源栏，同时保留绘制；普通覆盖页不传。
 */
@Composable
fun AppNavDisplay(
    navHost: AppNavHost,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = navHost::onBack,
    transition: NavTransition = appNavTransition(),
    effects: NavDisplayEffects = NavDisplayEffects(),
    entryWrapper: @Composable (AppNavEntry, @Composable () -> Unit) -> Unit = { _, content -> content() },
    entryTransition: ((AppNavEntry, NavTransition) -> NavTransition)? = null,
    interactiveEntryId: String? = null,
    content: AppNavEntryBuilder.() -> Unit,
) {
    val definitions = remember(content) { AppNavEntryBuilder().apply(content) }
    val current = navHost.top?.let { definitions.definitions[it::class] }
    val reading = definitions.definitions[Article::class]
    val searching = definitions.definitions[Search::class]
    val activeEntryId = interactiveEntryId?.takeIf(navHost::containsEntry)

    /** 来源栏的父 owner 必须取自 NavDisplay 外，不能继承库内已降级、禁用的 covered entry。 */
    val paneLifecycleOwner = rememberLifecycleOwner(
        maxLifecycle = if (activeEntryId != null) Lifecycle.State.RESUMED else Lifecycle.State.CREATED,
    )
    val paneDispatcherOwner = rememberNavigationEventDispatcherOwner(
        enabled = activeEntryId != null,
        parent = LocalNavigationEventDispatcherOwner.current,
    )

    /** miuix-nav 0.9.4 不跨 display 共享保存槽；绑定原 scope 只改布局，避免展宽丢状态：https://github.com/zly2006/zhihu-plus-plus/pull/777 */
    val scopedEntries = remember { mutableStateMapOf<NavTransitionScope, AppNavEntry>() }
    val scopedContent: @Composable (AppNavEntry) -> Unit = { entry ->
        val scope = LocalNavTransitionScope.current
        if (entryTransition != null) {
            DisposableEffect(scope, entry) {
                scopedEntries[scope] = entry
                onDispose { scopedEntries.remove(scope) }
            }
        }
        val overlayHost = remember(entry.id) { NavEntryOverlayHost(entry.id) }

        /** 固定 Provider 调用点，窄宽切换不搬动内容；其他条目保留库的 owner（可为空）。 */
        val entryLocals = if (entry.id == activeEntryId) {
            arrayOf(
                LocalAppNavEntry provides entry,
                LocalNavEntryOverlayHost provides overlayHost,
                LocalLifecycleOwner provides paneLifecycleOwner,
                LocalNavigationEventDispatcherOwner provides paneDispatcherOwner,
            )
        } else {
            arrayOf(
                LocalAppNavEntry provides entry,
                LocalNavEntryOverlayHost provides overlayHost,
            )
        }
        CompositionLocalProvider(*entryLocals) {
            Box(Modifier.fillMaxSize()) {
                definitions.Content(entry, entryWrapper)
                overlayHost.layers.forEach { layer ->
                    key(layer.key) {
                        layer.content()
                    }
                }
            }
        }
    }

    @Composable
    fun scoped(base: NavTransition): NavTransition = if (entryTransition == null) {
        base
    } else {
        remember(base, entryTransition, activeEntryId) {
            object : NavTransition by base {
                override val opaqueDepth: Float
                    get() = if (activeEntryId == null) {
                        base.opaqueDepth
                    } else {
                        maxOf(
                            base.opaqueDepth,
                            scopedEntries.entries
                                .firstOrNull { it.value.id == activeEntryId }
                                ?.key
                                ?.relativeDepth
                                ?: (navHost.pageEntries.count() - navHost.pageEntries.indexOfFirst { it.id == activeEntryId } - 1).coerceAtLeast(1).toFloat(),
                        )
                    }

                override fun Modifier.transformEntry(scope: NavTransitionScope): Modifier {
                    /** 尺寸变化或退场重建 scope 后，同一层仍须读取原条目的实时深度。 */
                    val entry = scopedEntries[scope] ?: scopedEntries.entries
                        .singleOrNull { it.key.relativeDepth == scope.relativeDepth }
                        ?.value
                    val applied = if (entry == null) base else entryTransition(entry, base)
                    return with(applied) { transformEntry(scope) }
                }
            }
        }
    }
    val hostTransition = scoped(transition)
    val readingTransition = scoped(reading?.transition ?: transition)
    val searchingTransition = scoped(searching?.transition ?: transition)
    NavDisplay(
        backStack = navHost.entries,
        modifier = modifier,
        onBack = onBack,
        transition = hostTransition,
        effects = effects,
    ) {
        entry<AppNavEntry.Root>(contentKey = { it.id }, swipeDismiss = NavSwipeDirection.None) { scopedContent(it) }
        entry<AppNavEntry.Page>(contentKey = { it.id }, swipeDismiss = current?.swipeDismiss) { scopedContent(it) }
        entry<AppNavEntry.Reading>(contentKey = { it.id }, transition = readingTransition, swipeDismiss = reading?.swipeDismiss) { scopedContent(it) }
        entry<AppNavEntry.Searching>(contentKey = { it.id }, transition = searchingTransition, swipeDismiss = searching?.swipeDismiss) { scopedContent(it) }
    }
}
