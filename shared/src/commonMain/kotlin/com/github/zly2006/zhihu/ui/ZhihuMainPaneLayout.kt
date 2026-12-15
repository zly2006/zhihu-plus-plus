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

package com.github.zly2006.zhihu.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.EmptyDetail
import com.github.zly2006.zhihu.navigation.Login
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.isDetailPaneDestination
import com.github.zly2006.zhihu.navigation.isListPaneDestination
import com.github.zly2006.zhihu.navigation.readingDestinationOrNull
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.ui.navigation.AppNavEntry
import com.github.zly2006.zhihu.ui.navigation.AppNavHost

/** 主栈与详情栏共用的可变状态；路由和界面读写同一份。 */
@Stable
internal class ZhihuMainPaneState(
    private val detailHost: AppNavHost,
    private val detailOwners: SnapshotStateMap<String, String>,
    initialListPaneRatio: Float,
) {
    /**
     * 详情栈顶所属的主栈条目：窄屏覆盖详情时保留原条目，返回原来源后恢复。
     * 每层详情各记打开它的主栈条目，未登记的层沿用下层；详情退栈后归属随之回到下层。
     */
    var detailOwnerEntryId: String?
        get() = detailHost.pageEntries
            .toList()
            .asReversed()
            .firstNotNullOfOrNull { detailOwners[it.id] }
        set(value) {
            val top = detailHost.topEntryId ?: return
            if (top == detailHost.pageEntries.first().id) return
            if (value == null) detailOwners.remove(top) else detailOwners[top] = value
        }

    /** 浏览器前进历史必须保存每层来源，不能只记录栈顶。 */
    fun saveDetailOwners(): Map<String, String> = buildMap {
        var owner: String? = null
        for (entry in detailHost.pageEntries) {
            owner = detailOwners[entry.id] ?: owner
            owner?.let { put(entry.id, it) }
        }
    }

    fun restoreDetailOwners(owners: Map<String, String>) {
        detailOwners.clear()
        detailOwners.putAll(owners.filterKeys(detailHost::containsEntry))
    }

    /** 主栈阅读被下一答替换时，已打开的问题列表仍属于这次阅读。 */
    fun replaceDetailOwner(previous: String, replacement: String) {
        for ((detail, owner) in detailOwners.toMap()) {
            if (owner == previous) detailOwners[detail] = replacement
        }
    }

    /** 清掉已出栈详情层的归属。 */
    fun pruneDetailOwners() {
        val ids = detailHost.pageEntries.map { it.id }.toSet()
        detailOwners.keys.retainAll(ids)
    }

    val mainStack = ZhihuPaneStackState()
    val detailStack = ZhihuPaneStackState()

    var navigationRailWidth by mutableStateOf(0.dp)
    var savedListPaneRatio by mutableFloatStateOf(initialListPaneRatio)
    var previewListPaneRatio by mutableStateOf<Float?>(null)
    val listPaneRatio: Float get() = previewListPaneRatio ?: savedListPaneRatio
}

/** 同一栈展宽为两栏时，保留来源页直到首个详情退场完成。 */
@Stable
internal class ZhihuPaneStackState {
    var renderedListEntry by mutableStateOf<AppNavEntry?>(null)
    var renderedDetailEntryId by mutableStateOf<String?>(null)

    fun listEntry(navHost: AppNavHost): AppNavEntry? =
        navHost.listEntryForMainDetail() ?: renderedListEntry?.takeIf { it.id == navHost.topEntryId }
}

@Composable
internal fun rememberZhihuMainPaneState(settings: SettingsStore, detailHost: AppNavHost): ZhihuMainPaneState {
    val detailOwners = rememberSaveable(saver = detailOwnersSaver) { mutableStateMapOf() }

    fun savedRatio() = settings.getFloat(LANDSCAPE_LIST_PANE_RATIO_KEY, DEFAULT_LIST_PANE_RATIO)

    val state = remember(settings, detailHost, detailOwners) { ZhihuMainPaneState(detailHost, detailOwners, savedRatio()) }
    DisposableEffect(state) {
        val subscription = settings.observeKeyChanges { key ->
            if (key == LANDSCAPE_LIST_PANE_RATIO_KEY) state.savedListPaneRatio = savedRatio()
        }
        state.savedListPaneRatio = savedRatio()
        onDispose(subscription::close)
    }
    return state
}

private val detailOwnersSaver = listSaver<SnapshotStateMap<String, String>, String>(
    save = { owners -> owners.flatMap { (detail, owner) -> listOf(detail, owner) } },
    restore = { saved -> mutableStateMapOf<String, String>().apply { saved.chunked(2).forEach { (detail, owner) -> put(detail, owner) } } },
)

/** 从现有导航栈及栏位状态读取的事实，不持有可写状态。 */
@Immutable
internal data class ZhihuMainStackFacts(
    val currentDestination: NavDestination?,
    val currentEntryId: String?,
    val detailTop: NavDestination?,
    val detailOwnerEntryId: String?,
    val topReadingEntryIds: List<String>,
    val mainListEntry: AppNavEntry?,
    val mainDetailStartIndex: Int,
    val detailListEntry: AppNavEntry?,
    val detailDetailStartIndex: Int,
)

internal fun readZhihuMainStackFacts(
    navHost: AppNavHost,
    detailHost: AppNavHost,
    paneState: ZhihuMainPaneState,
): ZhihuMainStackFacts {
    fun detailStartIndex(host: AppNavHost, listEntry: AppNavEntry?) =
        listEntry?.let { host.pageEntries.indexOfFirst { entry -> entry.id == it.id } + 1 } ?: -1

    val mainListEntry = paneState.mainStack.listEntry(navHost)
    val detailListEntry = paneState.detailStack.listEntry(detailHost)
    return ZhihuMainStackFacts(
        currentDestination = navHost.top,
        currentEntryId = navHost.topEntryId,
        detailTop = detailHost.top,
        detailOwnerEntryId = paneState.detailOwnerEntryId,
        topReadingEntryIds = navHost.topReadingEntryIds(),
        mainListEntry = mainListEntry,
        mainDetailStartIndex = detailStartIndex(navHost, mainListEntry),
        detailListEntry = detailListEntry,
        detailDetailStartIndex = detailStartIndex(detailHost, detailListEntry),
    )
}

/** 栏位规则由栈快照和窗口尺寸决定；动作可换入最新的 [stacks]，仍沿用渲染时的窗口约束。 */
@Immutable
internal data class ZhihuMainPaneLayout(
    val stacks: ZhihuMainStackFacts,
    val sideRailEligible: Boolean,
    val minimumListWidth: Dp,
    val minimumDetailWidth: Dp,
    val isLargeLandscape: Boolean,
    val enableLandscapeListDetail: Boolean,
) {
    val selectedContentDestination: NavDestination?
        get() = stacks.detailTop.readingDestinationOrNull()

    val hasOpenSecondaryDetail: Boolean
        get() = stacks.detailTop != null && stacks.detailTop != EmptyDetail

    val showMainNavigation: Boolean
        get() = stacks.currentDestination == MainTabs

    val useSideRail: Boolean
        get() = sideRailEligible && showMainNavigation

    /**
     * 主栈阅读保持原 entry；它打开的问题使用第二栈，宽屏放左、窄屏暂时覆盖。
     * 宽屏从问题打开的阅读留在主栈；窄屏后续页面留在问题所在栈，转屏时就地分栏。
     */
    val hasMainReadingListContext: Boolean
        get() = hasOpenSecondaryDetail &&
            stacks.detailTop is Question &&
            stacks.currentDestination?.isDetailPaneDestination() == true &&
            if (isLargeLandscape) {
                stacks.detailOwnerEntryId in stacks.topReadingEntryIds
            } else {
                stacks.currentEntryId == stacks.detailOwnerEntryId
            }

    /** 按打开顺序返回：详情栈顶由当前主栈页打开时详情较新，由详情栏处理；否则先退主栈。 */
    val detailPaneHandlesBack: Boolean
        get() = stacks.detailOwnerEntryId == null || stacks.detailOwnerEntryId == stacks.currentEntryId

    private val detailCoversMain: Boolean
        get() = hasOpenSecondaryDetail && stacks.currentEntryId == stacks.detailOwnerEntryId

    private enum class Split { None, MainStack, DetailStack, ReadingList, ListDetail }

    /** 分栏方案互斥；覆盖关系和返回归属仍按各栈条目独立计算。 */
    private val split = when {
        !isLargeLandscape -> Split.None
        detailCoversMain && stacks.detailListEntry != null && stacks.detailTop != Login -> Split.DetailStack
        hasMainReadingListContext -> Split.ReadingList
        stacks.mainListEntry != null && !detailCoversMain -> Split.MainStack
        stacks.currentDestination.isListPaneDestination() -> Split.ListDetail
        else -> Split.None
    }

    val showDetailStackListDetail: Boolean get() = split == Split.DetailStack
    val showMainReadingListContext: Boolean get() = split == Split.ReadingList
    val showMainStackListDetail: Boolean get() = split == Split.MainStack
    val showListDetail: Boolean get() = split == Split.ListDetail

    val showDetailPane: Boolean
        get() = showDetailStackListDetail ||
            (hasOpenSecondaryDetail && (showListDetail || detailCoversMain) && !showMainStackListDetail && !hasMainReadingListContext)

    val mainPaneVisible: Boolean
        get() = !showDetailStackListDetail &&
            (showListDetail || !showDetailPane) &&
            !(hasMainReadingListContext && !isLargeLandscape)

    val detailPaneVisible: Boolean
        get() = !showMainStackListDetail && (showListDetail || showDetailPane || hasMainReadingListContext)

    val hasSplitPanes: Boolean
        get() = split != Split.None

    val hasOpenDetail: Boolean
        get() = showDetailPane && selectedContentDestination != null

    /** 竖屏使用主栈，避免预测返回预览到详情栏占位页。 */
    val useSecondaryContentNavigation: Boolean
        get() = enableLandscapeListDetail && showListDetail

    val isOnReadingDetail: Boolean
        get() = hasOpenDetail || stacks.currentDestination.readingDestinationOrNull() != null

    val isOnArticle: Boolean
        get() = (hasOpenDetail && stacks.detailTop is Article) || stacks.currentDestination is Article

    val isMainTabsPaneVisible: Boolean
        get() = (showListDetail || !showDetailPane) &&
            (showMainNavigation || (showMainStackListDetail && stacks.currentDestination != Login && stacks.mainListEntry?.destination == MainTabs))
}

/** 读取两个导航栈和窗口尺寸，算出本次重组的栏位快照。 */
@Composable
internal fun zhihuMainPaneLayout(
    navHost: AppNavHost,
    detailHost: AppNavHost,
    paneState: ZhihuMainPaneState,
    containerWidth: Dp,
    containerHeight: Dp,
    showMainNavigationBar: Boolean,
    floatingBottomBar: Boolean,
    enableLandscapeListDetail: Boolean,
    isListDetailCapable: Boolean,
    landscapeListDetailEnabled: Boolean,
): ZhihuMainPaneLayout {
    val stacks = readZhihuMainStackFacts(navHost, detailHost, paneState)
    val sideRailEligible = containerWidth >= 600.dp && containerWidth > containerHeight && showMainNavigationBar && !floatingBottomBar
    val paneFontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val sideRailWidth = if (sideRailEligible && (stacks.currentDestination == MainTabs || stacks.mainListEntry?.destination == MainTabs)) {
        paneState.navigationRailWidth
    } else {
        0.dp
    }

    // 最小宽度约束的是可读内容，分栏两端还需分别容纳屏幕缺口或系统栏。
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current

    /** 阅读与其打开的问题共用来源栏宽约束，避免暂时隐藏侧栏时改变已保存的分栏位置。 */
    val minimumListWidth = minimumListContentWidth(paneFontScale) + sideRailWidth + safe.calculateStartPadding(direction)
    val minimumDetailWidth = MIN_DETAIL_PANE_WIDTH * paneFontScale + safe.calculateEndPadding(direction)
    return ZhihuMainPaneLayout(
        stacks = stacks,
        sideRailEligible = sideRailEligible,
        minimumListWidth = minimumListWidth,
        minimumDetailWidth = minimumDetailWidth,
        isLargeLandscape = canShowLandscapeListDetail(
            enabled = enableLandscapeListDetail,
            deviceSupportsListDetail = isListDetailCapable,
            preferenceEnabled = landscapeListDetailEnabled,
            width = containerWidth,
            height = containerHeight,
            minimumListWidth = minimumListWidth,
            minimumDetailWidth = minimumDetailWidth,
        ),
        enableLandscapeListDetail = enableLandscapeListDetail,
    )
}
