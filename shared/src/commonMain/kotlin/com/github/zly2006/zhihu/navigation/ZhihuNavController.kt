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
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.filter.ContentOpenEventSupport
import com.github.zly2006.zhihu.filter.ContentOpenFrom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer

/**
 * 知乎业务返回栈中的单个页面条目，复用通用 [NavBackStackEntry] 并附带本次跳转上下文。
 */
@Stable
class ZhihuNavEntry internal constructor(
    id: String,
    destination: NavDestination,
    val openFrom: String = ContentOpenFrom.UNKNOWN,
    initialCommentId: String? = null,
) : NavBackStackEntry<NavDestination>(id = id, destination = destination) {
    private var pendingCommentId: String? = initialCommentId

    /** 一次性取出本次跳转附带的评论锚点 ID（如通知点击评论），不依赖全局单例。 */
    fun consumeInitialCommentId(): String? = pendingCommentId.also { pendingCommentId = null }
}

internal fun projectZhihuPanes(
    backStack: List<ZhihuNavEntry>,
    isLargeLandscape: Boolean,
): ProjectedPanes<ZhihuNavEntry> {
    require(backStack.isNotEmpty()) { "backStack must not be empty" }
    val top = backStack.last()
    val wide = if (isLargeLandscape) projectWidePanes(backStack) else null
    if (wide == null) {
        return ProjectedPanes.SinglePane(top = top, previous = backStack.getOrNull(backStack.lastIndex - 1))
    }
    if (backStack.size <= 1) {
        return ProjectedPanes.DualPane(wide.first, wide.second, backTargetPane = null, backRevealedEntry = null)
    }
    val afterPop = projectWidePanes(backStack.dropLast(1))
    val popsRight = wide.second?.id == top.id
    return ProjectedPanes.DualPane(
        left = wide.first,
        right = wide.second,
        backTargetPane = if (popsRight) PaneSlot.Right else PaneSlot.Left,
        backRevealedEntry = if (popsRight) afterPop?.second else afterPop?.first,
    )
}

private fun projectWidePanes(backStack: List<ZhihuNavEntry>): Pair<ZhihuNavEntry, ZhihuNavEntry?>? {
    val top = backStack.last()
    return when {
        top.destination.isSecondaryPaneDestination() -> {
            var idx = backStack.lastIndex - 1
            while (idx >= 0 && backStack[idx].destination.isSecondaryPaneDestination()) idx--
            backStack.getOrNull(idx)?.takeIf { it.destination.isListPaneDestination() }?.let { it to top }
        }
        top.destination.isListPaneDestination() ->
            top to backStack.getOrNull(backStack.lastIndex - 1)?.takeIf { it.destination.isDetailPaneDestination() }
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
    internal var onBackStackChanged: ((List<ZhihuNavEntry>, List<ZhihuNavEntry>) -> Unit)? = null

    private var nextEntryNumber = 0L
    private val pendingDestroyEntries = mutableMapOf<String, ZhihuNavEntry>()
    private val initialStack = initialDestinations.ifEmpty { listOf(MainTabs) }.map(::createEntry)
    private val _backStack = MutableStateFlow(initialStack)

    val backStack: StateFlow<List<ZhihuNavEntry>> = _backStack.asStateFlow()
    var currentBackStack: List<ZhihuNavEntry> by mutableStateOf(initialStack)
        private set
    val currentEntry: ZhihuNavEntry get() = currentBackStack.last()
    val currentDestination: NavDestination get() = currentEntry.destination
    val canPopBack: Boolean get() = currentBackStack.size > 1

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
        val prepared = prepareRoute(route, source) ?: return
        val stack = currentBackStack
        val forceFresh = prepared.initialCommentId != null
        val newStack = when {
            popup -> when {
                prepared.destination == stack.first().destination -> stack.take(1)
                !forceFresh && stack.size == 2 && stack.last().destination == prepared.destination -> stack
                else -> listOf(stack.first(), createEntry(prepared))
            }
            launchSingleTop && !forceFresh && stack.last().destination == prepared.destination -> stack
            replaceDetailTailFromEntryId != null ->
                replaceDetailTail(stack, replaceDetailTailFromEntryId, prepared, forceFresh)
            else -> stack + createEntry(prepared)
        }
        updateBackStack(newStack)
    }

    /** 原子替换当前栈顶条目（不产生中间空帧），用于同题回答切换与听读队列切歌。 */
    fun replaceTop(
        route: NavDestination,
        source: NavDestination? = null,
    ) {
        val prepared = prepareRoute(route, source) ?: return
        val stack = currentBackStack
        updateBackStack((if (stack.size > 1) stack.dropLast(1) else stack) + createEntry(prepared))
    }

    fun popBackStack(): Boolean {
        val stack = _backStack.value
        if (stack.size <= 1) return false
        updateBackStack(stack.dropLast(1))
        return true
    }

    /** 当主栈根为 [MainTabs] 且其上方全是满足 [predicate] 的详情页时，收起这些详情页回到 [MainTabs]。 */
    fun popSecondaryAboveMainTabs(predicate: (NavDestination) -> Boolean) {
        val stack = _backStack.value
        if (stack.size > 1 && stack.first().destination == MainTabs && stack.drop(1).all { predicate(it.destination) }) {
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
        if (pendingMainTabTarget == destination) pendingMainTabTarget = null
    }

    internal fun reclaimDestroyedEntries(retainedEntryIds: Set<String>): List<String> {
        val activeIds = _backStack.value.mapTo(mutableSetOf()) { it.id }
        val toDestroy = pendingDestroyEntries.values.filter { it.id !in activeIds && it.id !in retainedEntryIds }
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
        ZhihuJson.json.encodeToString(ListSerializer(NavDestination.serializer()), _backStack.value.map { it.destination })

    private data class PreparedNavigation(
        val destination: NavDestination,
        val openFrom: String,
        val initialCommentId: String?,
    )

    private fun replaceDetailTail(
        stack: List<ZhihuNavEntry>,
        anchorEntryId: String,
        prepared: PreparedNavigation,
        forceFresh: Boolean,
    ): List<ZhihuNavEntry> {
        val anchorIndex = stack.indexOfLast { it.id == anchorEntryId }
        val canReplaceTail = anchorIndex >= 0 && stack.drop(anchorIndex + 1).all { it.destination.isSecondaryPaneDestination() }
        if (!canReplaceTail) return stack + createEntry(prepared)
        if (!forceFresh && anchorIndex + 1 == stack.lastIndex && stack.last().destination == prepared.destination) return stack
        return stack.take(anchorIndex + 1) + createEntry(prepared)
    }

    private fun prepareRoute(
        route: NavDestination,
        source: NavDestination?,
    ): PreparedNavigation? {
        val initialCommentId = (route as? CommentHolder)?.commentId
        val targetRoute = (route as? CommentHolder)?.article ?: route
        val effectiveSource = source ?: currentDestination
        val openFrom = (if (effectiveSource == MainTabs) currentMainTabOpenFrom else null)
            ?: ContentOpenEventSupport.inferOpenFrom(effectiveSource, targetRoute)
        onRouteAccepted(targetRoute)

        if (targetRoute is Video) {
            val videoSource = effectiveSource.takeIf { it is Article || it is Question }
                ?: currentBackStack.lastOrNull { it.destination is Article || it.destination is Question }?.destination
            onVideoNavigate(targetRoute, videoSource)
            return null
        }
        if (targetRoute == MainTabs) {
            navigateToMainTab(Home, clearBackStack = true)
            return null
        }
        return PreparedNavigation(
            destination = targetRoute,
            openFrom = openFrom,
            initialCommentId = initialCommentId,
        )
    }

    private fun updateBackStack(newStack: List<ZhihuNavEntry>) {
        val oldStack = currentBackStack
        if (oldStack == newStack) return
        val newIds = newStack.mapTo(mutableSetOf()) { it.id }
        val removed = oldStack.filter { it.id !in newIds }
        Snapshot.withMutableSnapshot {
            currentBackStack = newStack
            _backStack.value = newStack
            onBackStackChanged?.invoke(oldStack, newStack)
        }
        if (hostAttached) {
            removed.forEach { pendingDestroyEntries[it.id] = it }
        } else {
            removed.forEach(ZhihuNavEntry::destroy)
        }
    }

    private fun createEntry(prepared: PreparedNavigation): ZhihuNavEntry = ZhihuNavEntry(
        id = "nav_${++nextEntryNumber}",
        destination = prepared.destination,
        openFrom = prepared.openFrom,
        initialCommentId = prepared.initialCommentId,
    )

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

@Composable
fun rememberZhihuNavController(
    startDestination: NavDestination = MainTabs,
    onRouteAccepted: (NavDestination) -> Unit = {},
    onVideoNavigate: (Video, NavDestination?) -> Unit = { _, _ -> },
): ZhihuNavController {
    val controller = rememberSaveable(
        saver = Saver<ZhihuNavController, String>(
            save = { it.serializeDestinations() },
            restore = { ZhihuNavController(ZhihuNavController.deserializeDestinations(it, startDestination)) },
        ),
    ) {
        ZhihuNavController(listOf(startDestination), onRouteAccepted, onVideoNavigate)
    }
    SideEffect {
        controller.onRouteAccepted = onRouteAccepted
        controller.onVideoNavigate = onVideoNavigate
    }
    DisposableEffect(controller) { onDispose(controller::clear) }
    return controller
}

val LocalZhihuNavController = staticCompositionLocalOf<ZhihuNavController?> { null }
internal val LocalZhihuNavEntry = staticCompositionLocalOf<ZhihuNavEntry?> { null }
internal val LocalIsZhihuNavEntryActive = compositionLocalOf { true }
