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
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.filter.ContentOpenEventSupport
import com.github.zly2006.zhihu.filter.ContentOpenFrom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * 知乎业务返回栈中的单个页面条目，复用通用 [NavBackStackEntry] 并附带本次跳转上下文。
 */
@Stable
class ZhihuNavEntry internal constructor(
    id: String,
    destination: NavDestination,
    val openFrom: String = ContentOpenFrom.UNKNOWN,
    initialCommentId: String? = null,
    viewModelStoreProvider: ((String) -> ViewModelStore)? = null,
    onClearViewModelStore: ((String) -> Unit)? = null,
) : NavBackStackEntry<NavDestination>(
        id = id,
        destination = destination,
        viewModelStoreProvider = viewModelStoreProvider,
        onClearViewModelStore = onClearViewModelStore,
    ) {
    internal var pendingCommentId: String? = initialCommentId
        private set

    /** 一次性取出本次跳转附带的评论锚点 ID（如通知点击评论），不依赖全局单例。 */
    fun consumeInitialCommentId(): String? = pendingCommentId.also { pendingCommentId = null }
}

@Serializable
internal data class SavedZhihuNavEntry(
    val id: String,
    val destination: NavDestination,
    val openFrom: String = ContentOpenFrom.UNKNOWN,
    val pendingCommentId: String? = null,
)

@Serializable
internal data class SavedZhihuNavState(
    val controllerId: String,
    val nextEntryNumber: Long,
    val entries: List<SavedZhihuNavEntry>,
)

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
class ZhihuNavController internal constructor(
    savedState: SavedZhihuNavState,
    private val viewModelStoreHost: NavBackStackViewModelStore? = null,
    onRouteAccepted: (NavDestination) -> Unit = {},
    onVideoNavigate: (Video, NavDestination?) -> Unit = { _, _ -> },
) {
    constructor(
        initialDestinations: List<NavDestination> = listOf(MainTabs),
        onRouteAccepted: (NavDestination) -> Unit = {},
        onVideoNavigate: (Video, NavDestination?) -> Unit = { _, _ -> },
    ) : this(
        savedState = createFreshState(initialDestinations),
        viewModelStoreHost = null,
        onRouteAccepted = onRouteAccepted,
        onVideoNavigate = onVideoNavigate,
    )

    internal val controllerId: String = savedState.controllerId
    internal var onRouteAccepted: (NavDestination) -> Unit = onRouteAccepted
    internal var onVideoNavigate: (Video, NavDestination?) -> Unit = onVideoNavigate
    internal var hostAttached: Boolean = false
    internal var onBackStackChanged: ((List<ZhihuNavEntry>, List<ZhihuNavEntry>) -> Unit)? = null

    private var nextEntryNumber: Long = maxOf(
        savedState.nextEntryNumber,
        savedState.entries.size.toLong(),
        savedState.entries.mapNotNull { it.id.substringAfterLast(':').toLongOrNull() }.maxOrNull() ?: 0L,
    )
    private val pendingDestroyEntries = mutableMapOf<String, ZhihuNavEntry>()
    private val initialStack = savedState.entries.map(::instantiateEntry)
    private val _backStack = MutableStateFlow(initialStack)

    init {
        viewModelStoreHost?.retainForPrefix(
            prefix = "$controllerId:",
            activeEntryIds = initialStack.mapTo(mutableSetOf()) { it.id },
        )
    }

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
    ) = replaceEntry(currentEntry.id, route, source)

    /** 原子替换栈中指定条目，用于同题切答与宽屏右栏听读切歌（支持替换非栈顶但可见的右栏条目）。 */
    fun replaceEntry(
        entryId: String,
        route: NavDestination,
        source: NavDestination? = null,
    ) {
        val stack = currentBackStack
        val index = stack.indexOfLast { it.id == entryId }
        if (index < 0) {
            navigate(route, source = source)
            return
        }
        val prepared = prepareRoute(route, source ?: stack[index].destination) ?: return
        updateBackStack(
            buildList(stack.size) {
                addAll(stack.subList(0, index))
                add(createEntry(prepared))
                addAll(stack.subList(index + 1, stack.size))
            },
        )
    }

    /** 听读队列切项或手动点击队列项时的统一单栈路由规则。 */
    fun openReadingDestination(
        destination: NavDestination,
        isLargeLandscape: Boolean,
        onlyIfReading: Boolean = false,
    ) {
        val stack = currentBackStack
        val projected = projectZhihuPanes(stack, isLargeLandscape)
        val isReading = projected.activeEntries.any { it.destination.isReadingDestination() }
        if ((onlyIfReading && !isReading) || projected.activeEntries.any { it.destination == destination }) return
        val topDest = stack.last().destination
        when {
            stack.getOrNull(stack.lastIndex - 1)?.destination == destination -> popBackStack()
            isLargeLandscape && destination.isDetailPaneDestination() -> {
                val rightReading = (projected as? ProjectedPanes.DualPane)
                    ?.right
                    ?.takeIf { it.destination.isReadingDestination() }
                if (rightReading != null) {
                    replaceEntry(rightReading.id, destination, source = rightReading.destination)
                } else {
                    navigate(destination, source = topDest)
                }
            }
            topDest.isReadingDestination() -> replaceTop(destination, source = topDest)
            else -> navigate(destination, source = topDest)
        }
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

    /**
     * 组合退出时清理：已出栈待回收条目彻底销毁；仍在栈上的条目如由宿主 [NavBackStackViewModelStore]
     * 托管，则只结束本次组合的 [Lifecycle] 并保留其 [ViewModelStore] 供配置变更重建后认领。
     */
    internal fun disposeComposition() {
        pendingDestroyEntries.values.forEach(ZhihuNavEntry::destroy)
        pendingDestroyEntries.clear()
        if (viewModelStoreHost != null) {
            _backStack.value.forEach(ZhihuNavEntry::destroyLifecycleOnly)
        } else {
            _backStack.value.forEach(ZhihuNavEntry::destroy)
        }
    }

    internal fun serializeState(): String = ZhihuJson.json.encodeToString(
        SavedZhihuNavState.serializer(),
        SavedZhihuNavState(
            controllerId = controllerId,
            nextEntryNumber = nextEntryNumber,
            entries = _backStack.value.map { entry ->
                SavedZhihuNavEntry(
                    id = entry.id,
                    destination = entry.destination,
                    openFrom = entry.openFrom,
                    pendingCommentId = entry.pendingCommentId,
                )
            },
        ),
    )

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
        if (!forceFresh && anchorIndex == stack.lastIndex && stack.getOrNull(anchorIndex - 1)?.destination == prepared.destination) {
            return stack
        }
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

    private fun instantiateEntry(saved: SavedZhihuNavEntry): ZhihuNavEntry = ZhihuNavEntry(
        id = saved.id,
        destination = saved.destination,
        openFrom = saved.openFrom,
        initialCommentId = saved.pendingCommentId,
        viewModelStoreProvider = viewModelStoreHost?.let { host -> host::getOrCreate },
        onClearViewModelStore = viewModelStoreHost?.let { host -> host::clearEntry },
    )

    private fun createEntry(prepared: PreparedNavigation): ZhihuNavEntry = instantiateEntry(
        SavedZhihuNavEntry(
            id = "$controllerId:${++nextEntryNumber}",
            destination = prepared.destination,
            openFrom = prepared.openFrom,
            pendingCommentId = prepared.initialCommentId,
        ),
    )

    companion object {
        internal fun createFreshState(initialDestinations: List<NavDestination>): SavedZhihuNavState {
            val controllerId = Random.nextLong().toULong().toString(36)
            val destinations = initialDestinations.ifEmpty { listOf(MainTabs) }
            val entries = destinations.mapIndexed { index, destination ->
                SavedZhihuNavEntry(
                    id = "$controllerId:${index + 1}",
                    destination = destination,
                )
            }
            return SavedZhihuNavState(
                controllerId = controllerId,
                nextEntryNumber = entries.size.toLong(),
                entries = entries,
            )
        }

        internal fun restore(
            raw: String,
            fallbackStart: NavDestination = MainTabs,
            viewModelStoreHost: NavBackStackViewModelStore? = null,
            onRouteAccepted: (NavDestination) -> Unit = {},
            onVideoNavigate: (Video, NavDestination?) -> Unit = { _, _ -> },
        ): ZhihuNavController = ZhihuNavController(
            savedState = deserializeState(raw, fallbackStart),
            viewModelStoreHost = viewModelStoreHost,
            onRouteAccepted = onRouteAccepted,
            onVideoNavigate = onVideoNavigate,
        )

        internal fun deserializeState(
            raw: String,
            fallbackStart: NavDestination = MainTabs,
        ): SavedZhihuNavState = runCatching {
            ZhihuJson.json.decodeFromString(SavedZhihuNavState.serializer(), raw)
        }.getOrNull()
            ?.takeIf { it.controllerId.isNotBlank() && it.entries.isNotEmpty() }
            ?: createFreshState(listOf(fallbackStart))
    }
}

@Composable
fun rememberZhihuNavController(
    startDestination: NavDestination = MainTabs,
    onRouteAccepted: (NavDestination) -> Unit = {},
    onVideoNavigate: (Video, NavDestination?) -> Unit = { _, _ -> },
): ZhihuNavController {
    val hostViewModelStoreOwner = LocalViewModelStoreOwner.current
    val viewModelStoreHost = hostViewModelStoreOwner?.let { owner ->
        viewModel(viewModelStoreOwner = owner) { NavBackStackViewModelStore() }
    }
    val controller = rememberSaveable(
        saver = Saver<ZhihuNavController, String>(
            save = { it.serializeState() },
            restore = { saved ->
                ZhihuNavController.restore(
                    raw = saved,
                    fallbackStart = startDestination,
                    viewModelStoreHost = viewModelStoreHost,
                    onRouteAccepted = onRouteAccepted,
                    onVideoNavigate = onVideoNavigate,
                )
            },
        ),
    ) {
        ZhihuNavController(
            savedState = ZhihuNavController.createFreshState(listOf(startDestination)),
            viewModelStoreHost = viewModelStoreHost,
            onRouteAccepted = onRouteAccepted,
            onVideoNavigate = onVideoNavigate,
        )
    }
    SideEffect {
        controller.onRouteAccepted = onRouteAccepted
        controller.onVideoNavigate = onVideoNavigate
    }
    DisposableEffect(controller) { onDispose(controller::disposeComposition) }
    return controller
}

val LocalZhihuNavController = staticCompositionLocalOf<ZhihuNavController?> { null }
internal val LocalZhihuNavEntry = staticCompositionLocalOf<ZhihuNavEntry?> { null }
internal val LocalIsZhihuNavEntryActive = compositionLocalOf { true }
