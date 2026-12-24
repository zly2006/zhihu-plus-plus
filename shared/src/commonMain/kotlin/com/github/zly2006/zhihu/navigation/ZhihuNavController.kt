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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.filter.ContentOpenEventSupport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer

/**
 * 统一逻辑返回栈中的单个页面条目，独立持有该页的 [ViewModelStore] 与 [Lifecycle]。
 */
@Stable
class ZhihuNavEntry internal constructor(
    val id: String,
    val destination: NavDestination,
) : ViewModelStoreOwner,
    LifecycleOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()

    @Suppress("VisibleForTests")
    private val lifecycleRegistry = LifecycleRegistry.createUnsafe(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    init {
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    internal fun setLifecycleState(targetState: Lifecycle.State) {
        if (lifecycleRegistry.currentState == Lifecycle.State.DESTROYED) return
        if (lifecycleRegistry.currentState != targetState) {
            lifecycleRegistry.currentState = targetState
        }
    }

    internal fun destroy() {
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        }
        viewModelStore.clear()
    }
}

internal enum class PaneSlot {
    Left,
    Right,
}

/**
 * 将同一条逻辑返回栈投影到当前窗口尺寸下的可见区域。
 */
internal sealed interface ProjectedZhihuPanes {
    val activeEntries: List<ZhihuNavEntry>

    data class SinglePane(
        val top: ZhihuNavEntry,
        val previous: ZhihuNavEntry?,
    ) : ProjectedZhihuPanes {
        override val activeEntries: List<ZhihuNavEntry>
            get() = listOf(top)
    }

    data class DualPane(
        val left: ZhihuNavEntry,
        val right: ZhihuNavEntry?,
        val backTargetPane: PaneSlot?,
        val backRevealedEntry: ZhihuNavEntry?,
    ) : ProjectedZhihuPanes {
        override val activeEntries: List<ZhihuNavEntry>
            get() = listOfNotNull(left, right)
    }
}

internal fun projectZhihuPanes(
    backStack: List<ZhihuNavEntry>,
    isLargeLandscape: Boolean,
): ProjectedZhihuPanes {
    require(backStack.isNotEmpty()) { "backStack must not be empty" }
    val top = backStack.last()
    if (!isLargeLandscape) {
        return ProjectedZhihuPanes.SinglePane(
            top = top,
            previous = backStack.getOrNull(backStack.lastIndex - 1),
        )
    }
    val current = projectWidePanes(backStack)
        ?: return ProjectedZhihuPanes.SinglePane(
            top = top,
            previous = backStack.getOrNull(backStack.lastIndex - 1),
        )
    if (backStack.size <= 1) {
        return ProjectedZhihuPanes.DualPane(
            left = current.first,
            right = current.second,
            backTargetPane = null,
            backRevealedEntry = null,
        )
    }
    val afterPop = projectWidePanes(backStack.dropLast(1))
    val backTargetPane: PaneSlot
    val backRevealedEntry: ZhihuNavEntry?
    if (current.second?.id == top.id) {
        backTargetPane = PaneSlot.Right
        backRevealedEntry = afterPop?.second
    } else {
        backTargetPane = PaneSlot.Left
        backRevealedEntry = afterPop?.first
    }
    return ProjectedZhihuPanes.DualPane(
        left = current.first,
        right = current.second,
        backTargetPane = backTargetPane,
        backRevealedEntry = backRevealedEntry,
    )
}

private fun projectWidePanes(
    backStack: List<ZhihuNavEntry>,
): Pair<ZhihuNavEntry, ZhihuNavEntry?>? {
    val top = backStack.last()
    return when {
        top.destination.isSecondaryPaneDestination() -> {
            var idx = backStack.lastIndex - 1
            while (idx >= 0 && backStack[idx].destination.isSecondaryPaneDestination()) {
                idx--
            }
            val left = backStack.getOrNull(idx)?.takeIf { it.destination.isListPaneDestination() }
            left?.let { it to top }
        }
        top.destination.isListPaneDestination() -> {
            val preservedRight = backStack
                .getOrNull(backStack.lastIndex - 1)
                ?.takeIf { it.destination.isDetailPaneDestination() }
            top to preservedRight
        }
        else -> null
    }
}

/**
 * Zhihu++ 自研统一单栈导航控制器。
 *
 * 整个应用（手机、平板、桌面端、macOS）只维护一条逻辑返回栈 [backStack]；
 * 窄屏投影为单栏、宽屏横屏投影为左右双栏，彻底消除双 NavHost 同步与返回露白问题。
 */
@Stable
class ZhihuNavController(
    initialDestinations: List<NavDestination> = listOf(MainTabs),
    onRouteAccepted: (NavDestination) -> Unit = {},
    onVideoNavigate: (Video, NavDestination?) -> Unit = { _, _ -> },
) {
    internal var onRouteAccepted: (NavDestination) -> Unit = onRouteAccepted
    internal var onVideoNavigate: (Video, NavDestination?) -> Unit = onVideoNavigate
    internal var hostAttached: Boolean = false

    private var nextEntryNumber = 0L
    private val pendingDestroyEntries = mutableMapOf<String, ZhihuNavEntry>()

    private val _backStack = MutableStateFlow(
        initialDestinations.ifEmpty { listOf(MainTabs) }.map(::createEntry),
    )
    val backStack: StateFlow<List<ZhihuNavEntry>> = _backStack.asStateFlow()

    val currentBackStack: List<ZhihuNavEntry>
        get() = _backStack.value

    val currentEntry: ZhihuNavEntry
        get() = _backStack.value.last()

    val currentDestination: NavDestination
        get() = currentEntry.destination

    val canPopBack: Boolean
        get() = _backStack.value.size > 1

    var currentMainTabOpenFrom: String? = null

    var pendingMainTabTarget: TopLevelDestination? by mutableStateOf(null)
        private set

    fun navigate(
        route: NavDestination,
        popup: Boolean = false,
        launchSingleTop: Boolean = false,
        source: NavDestination? = null,
        replaceDetailTailFromEntryId: String? = null,
    ) {
        val targetRoute = prepareRoute(route, source) ?: return
        val stack = _backStack.value
        val newStack = when {
            popup -> {
                val root = stack.first()
                when {
                    targetRoute == root.destination -> listOf(root)
                    stack.size == 2 && stack.last().destination == targetRoute && route !is CommentHolder -> stack
                    else -> listOf(root, createEntry(targetRoute))
                }
            }
            launchSingleTop && stack.last().destination == targetRoute && route !is CommentHolder -> stack
            replaceDetailTailFromEntryId != null -> {
                val anchorIndex = stack.indexOfLast { it.id == replaceDetailTailFromEntryId }
                val tailIsSecondary = anchorIndex >= 0 &&
                    stack.drop(anchorIndex + 1).all { it.destination.isSecondaryPaneDestination() }
                if (tailIsSecondary) {
                    val sameSingleDetail = anchorIndex + 1 == stack.lastIndex &&
                        stack.last().destination == targetRoute &&
                        route !is CommentHolder
                    if (sameSingleDetail) {
                        stack
                    } else {
                        stack.take(anchorIndex + 1) + createEntry(targetRoute)
                    }
                } else {
                    stack + createEntry(targetRoute)
                }
            }
            else -> stack + createEntry(targetRoute)
        }
        updateBackStack(newStack)
    }

    /**
     * 原子替换当前栈顶条目（不产生中间空帧），用于同题回答切换与听读队列切歌。
     */
    fun replaceTop(
        route: NavDestination,
        source: NavDestination? = null,
    ) {
        val targetRoute = prepareRoute(route, source) ?: return
        val stack = _backStack.value
        val newStack = if (stack.size > 1) {
            stack.dropLast(1) + createEntry(targetRoute)
        } else {
            stack + createEntry(targetRoute)
        }
        updateBackStack(newStack)
    }

    fun popBackStack(): Boolean {
        val stack = _backStack.value
        if (stack.size <= 1) return false
        updateBackStack(stack.dropLast(1))
        return true
    }

    /**
     * 当主栈根为 [MainTabs] 且其上方全是满足 [predicate] 的详情页时，收起这些详情页回到 [MainTabs]。
     */
    fun popSecondaryAboveMainTabs(predicate: (NavDestination) -> Boolean) {
        val stack = _backStack.value
        if (stack.size <= 1 || stack.first().destination != MainTabs) return
        if (stack.drop(1).all { predicate(it.destination) }) {
            updateBackStack(stack.take(1))
        }
    }

    fun navigateToMainTab(
        destination: TopLevelDestination,
        clearBackStack: Boolean = false,
    ) {
        pendingMainTabTarget = destination
        if (clearBackStack && _backStack.value.size > 1) {
            updateBackStack(_backStack.value.take(1))
        }
    }

    fun consumePendingMainTabTarget(destination: TopLevelDestination) {
        if (pendingMainTabTarget == destination) {
            pendingMainTabTarget = null
        }
    }

    internal fun reclaimDestroyedEntries(retainedEntryIds: Set<String>): List<String> {
        val activeIds = _backStack.value.mapTo(mutableSetOf()) { it.id }
        val toDestroy = pendingDestroyEntries.values.filter {
            it.id !in activeIds && it.id !in retainedEntryIds
        }
        toDestroy.forEach { entry ->
            pendingDestroyEntries.remove(entry.id)
            entry.destroy()
        }
        return toDestroy.map { it.id }
    }

    internal fun clear() {
        pendingDestroyEntries.values.forEach(ZhihuNavEntry::destroy)
        pendingDestroyEntries.clear()
        _backStack.value.forEach(ZhihuNavEntry::destroy)
    }

    internal fun serializeDestinations(): String =
        ZhihuJson.json.encodeToString(
            ListSerializer(NavDestination.serializer()),
            _backStack.value.map { it.destination },
        )

    private fun prepareRoute(
        route: NavDestination,
        source: NavDestination?,
    ): NavDestination? {
        val targetRoute = CommentNavigationHandoff.resolveDestination(route)
        val effectiveSource = source ?: currentDestination
        val openFrom = if (effectiveSource == MainTabs) {
            currentMainTabOpenFrom
        } else {
            null
        } ?: ContentOpenEventSupport.inferOpenFrom(effectiveSource, targetRoute)
        ContentOpenEventSupport.preparePendingOpen(targetRoute, openFrom)
        onRouteAccepted(targetRoute)

        if (targetRoute is Video) {
            val videoSource = (source ?: currentDestination)
                .takeIf { it is Article || it is Question }
                ?: _backStack.value.lastOrNull { it.destination is Article || it.destination is Question }?.destination
            onVideoNavigate(targetRoute, videoSource)
            return null
        }
        if (targetRoute == MainTabs) {
            navigateToMainTab(Home, clearBackStack = true)
            return null
        }
        return targetRoute
    }

    private fun updateBackStack(newStack: List<ZhihuNavEntry>) {
        val oldStack = _backStack.value
        if (oldStack == newStack) return
        val newIds = newStack.mapTo(mutableSetOf()) { it.id }
        val removed = oldStack.filter { it.id !in newIds }
        _backStack.value = newStack
        if (hostAttached) {
            removed.forEach { pendingDestroyEntries[it.id] = it }
        } else {
            removed.forEach(ZhihuNavEntry::destroy)
        }
    }

    private fun createEntry(destination: NavDestination): ZhihuNavEntry =
        ZhihuNavEntry(id = "nav_${++nextEntryNumber}", destination = destination)

    companion object {
        internal fun deserializeDestinations(
            raw: String,
            fallbackStart: NavDestination = MainTabs,
        ): List<NavDestination> = runCatching {
            ZhihuJson.json.decodeFromString(ListSerializer(NavDestination.serializer()), raw)
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: listOf(fallbackStart)
    }
}

private fun zhihuNavControllerSaver(startDestination: NavDestination): Saver<ZhihuNavController, String> = Saver(
    save = { it.serializeDestinations() },
    restore = { raw ->
        ZhihuNavController(
            initialDestinations = ZhihuNavController.deserializeDestinations(raw, startDestination),
        )
    },
)

@Composable
fun rememberZhihuNavController(
    startDestination: NavDestination = MainTabs,
    onRouteAccepted: (NavDestination) -> Unit = {},
    onVideoNavigate: (Video, NavDestination?) -> Unit = { _, _ -> },
): ZhihuNavController {
    val controller = rememberSaveable(saver = zhihuNavControllerSaver(startDestination)) {
        ZhihuNavController(
            initialDestinations = listOf(startDestination),
            onRouteAccepted = onRouteAccepted,
            onVideoNavigate = onVideoNavigate,
        )
    }
    SideEffect {
        controller.onRouteAccepted = onRouteAccepted
        controller.onVideoNavigate = onVideoNavigate
    }
    DisposableEffect(controller) {
        onDispose {
            controller.clear()
        }
    }
    return controller
}

val LocalZhihuNavController = staticCompositionLocalOf<ZhihuNavController?> { null }
internal val LocalZhihuNavEntry = staticCompositionLocalOf<ZhihuNavEntry?> { null }
internal val LocalIsZhihuNavEntryActive = compositionLocalOf { true }
