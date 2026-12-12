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

import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.Video
import com.github.zly2006.zhihu.navigation.isDetailPaneDestination
import com.github.zly2006.zhihu.navigation.readingDestinationOrNull
import com.github.zly2006.zhihu.ui.navigation.AppNavHost

/**
 * 主栈与详情栏之间的路由：决定一个目的地进主栈还是进详情栏，以及打开前要不要先退栈。
 * [layout] 提供创建时的窗口约束，选栏时从当前两栈读取页面和归属。
 */
internal class ZhihuMainRouter(
    private val navHost: AppNavHost,
    private val detailHost: AppNavHost,
    private val paneState: ZhihuMainPaneState,
    private val layout: ZhihuMainPaneLayout,
    private val navigationCoordinator: ZhihuMainNavigationCoordinator,
) {
    /** 打开到详情栈，并记下此刻的主栈顶；两栈按这份记录还原打开顺序。 */
    fun openListDetail(destination: NavDestination) {
        val owner = navHost.topEntryId
        val previousDetailTop = detailHost.topEntryId
        navigationCoordinator.navigate(destination, targetHost = detailHost)
        if (detailHost.topEntryId != previousDetailTop) paneState.detailOwnerEntryId = owner
    }

    fun replaceFromMainPane(destination: NavDestination) {
        val previous = navHost.topEntryId
        navHost.back()
        navigationCoordinator.navigate(destination, targetHost = navHost)
        val replacement = navHost.topEntryId
        if (previous != null && replacement != null && previous != replacement) {
            paneState.replaceDetailOwner(previous, replacement)
        }
    }

    fun replaceFromDetailPane(destination: NavDestination) {
        detailHost.back()
        openListDetail(destination)
    }

    /** 朗读队列切换到另一篇内容时打开它；[onlyIfReading] 为 true 时，当前不在阅读页就不跳转。 */
    fun openReadingDestination(destination: NavDestination, onlyIfReading: Boolean = false) {
        val panes = currentLayout()
        val current = if (panes.hasOpenDetail) panes.selectedContentDestination else panes.stacks.currentDestination.readingDestinationOrNull()
        if (onlyIfReading && current == null) return
        if (current == destination) {
            // 手动点当前朗读项时揭开窄屏的问题覆盖页。自动跟读和分栏不改变问题栈。
            if (!onlyIfReading && panes.hasMainReadingListContext && !panes.isLargeLandscape) detailHost.back()
            return
        }
        if (destination is Question && current?.isDetailPaneDestination() == true) {
            if (panes.hasOpenDetail) navigateFromDetailPane(destination) else navigateFromMainPane(destination)
            return
        }
        if (panes.hasMainReadingListContext && destination.isDetailPaneDestination()) {
            navigateFromDetailPane(destination)
        } else if (panes.hasOpenDetail) {
            /** 队列切换只替换当前阅读，不清掉下方的问题、设置或收藏夹。 */
            replaceFromDetailPane(destination)
        } else if (current != null) {
            replaceFromMainPane(destination)
        } else {
            navigateFromMainPane(destination)
        }
    }

    /** 返回和打开可能在同一回调内执行，路由判定须读取当前栈。 */
    private fun currentLayout(): ZhihuMainPaneLayout =
        layout.copy(stacks = readZhihuMainStackFacts(navHost, detailHost, paneState))

    /** 主栈里的页面发起的导航。 */
    fun navigateFromMainPane(destination: NavDestination) {
        val current = currentLayout()
        val opensInDetailHost = (destination is Question && current.stacks.currentDestination?.isDetailPaneDestination() == true) ||
            (current.useSecondaryContentNavigation && destination.opensInDetailPane())
        if (opensInDetailHost) openListDetail(destination) else navigationCoordinator.navigate(destination, targetHost = navHost)
    }

    /** 详情栏里的页面发起的导航。 */
    fun navigateFromDetailPane(destination: NavDestination) {
        val current = currentLayout()
        when {
            !current.isLargeLandscape || current.showDetailStackListDetail -> openListDetail(destination)
            current.hasMainReadingListContext && destination.isDetailPaneDestination() -> navigationCoordinator.navigate(destination, targetHost = navHost)
            destination is Question && current.hasMainReadingListContext -> openListDetail(destination)
            destination is Video && current.hasMainReadingListContext -> navigationCoordinator.navigate(destination, targetHost = navHost)
            destination is Video || destination.opensInDetailPane() -> openListDetail(destination)
            else -> navigationCoordinator.navigate(destination, targetHost = navHost)
        }
    }
}
