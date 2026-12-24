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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.ZhihuNavController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ZhihuNavHostTransitionJvmTest {
    @Test
    fun popKeepsLeavingEntryMountedOnFirstFrameWithoutBlinkAndDisposesAfterAnimation() = runComposeUiTest {
        mainClock.autoAdvance = false
        val controller = ZhihuNavController()
        val article = Article(type = ArticleType.Answer, id = 99L)
        var articleMountCount = 0
        var articleDisposeCount = 0
        var mainTabsMounted = false
        var articleCoords: LayoutCoordinates? = null
        val popLeftPositions = mutableListOf<Float>()

        setContent {
            ZhihuNavHost(
                navController = controller,
                isLargeLandscape = false,
                listPaneWidth = 360.dp,
                isAccountMainTab = false,
                onDragDivider = {},
                onAdjustDividerBy = {},
                onDragDividerStopped = {},
                onNavigateTopLevel = {},
            ) { entry ->
                when (entry.destination) {
                    MainTabs -> {
                        DisposableEffect(entry.id) {
                            mainTabsMounted = true
                            onDispose { mainTabsMounted = false }
                        }
                        Box(Modifier.fillMaxSize().testTag("root_main")) { Text("Main") }
                    }
                    is Article -> {
                        DisposableEffect(entry.id) {
                            articleMountCount++
                            onDispose { articleDisposeCount++ }
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .testTag("page_article")
                                .onGloballyPositioned { articleCoords = it },
                        ) { Text("Article") }
                    }
                    else -> Unit
                }
            }
        }

        mainClock.advanceTimeByFrame()
        assertEquals(true, mainTabsMounted)

        // Push 后首帧：新旧两层同时在场（旧页在底层不闪消失），动画结束后旧页再离开组合
        controller.navigate(article)
        mainClock.advanceTimeByFrame()
        assertEquals(1, articleMountCount)
        assertEquals(0, articleDisposeCount)
        assertEquals(true, mainTabsMounted)

        mainClock.advanceTimeBy(320)
        mainClock.advanceTimeByFrame()
        assertEquals(false, mainTabsMounted)
        onNodeWithTag("page_article").assertIsDisplayed()

        // Pop 后首帧：离场文章必须连续保持挂载（0 次卸载重建），且逐帧向右平滑退场，
        // 绝不能在 finishTransition 后、卸载前闪回 left=0 正常态
        controller.popBackStack()
        mainClock.advanceTimeByFrame()
        assertEquals(1, articleMountCount)
        assertEquals(0, articleDisposeCount)
        assertEquals(true, mainTabsMounted)
        articleCoords?.takeIf { it.isAttached }?.boundsInWindow()?.let { popLeftPositions += it.left }

        // 逐帧推进 240ms 退场动画及后续卸载帧
        repeat(24) {
            mainClock.advanceTimeBy(16)
            mainClock.advanceTimeByFrame()
            articleCoords?.takeIf { it.isAttached }?.boundsInWindow()?.let { popLeftPositions += it.left }
        }
        assertEquals(1, articleMountCount)
        assertEquals(1, articleDisposeCount)
        assertTrue(popLeftPositions.size >= 5, "Expected multiple recorded pop frames, got $popLeftPositions")
        assertTrue(popLeftPositions.last() > popLeftPositions.first(), "Expected rightward pop exit, got $popLeftPositions")
        for (i in 1 until popLeftPositions.size) {
            assertTrue(
                popLeftPositions[i] >= popLeftPositions[i - 1] - 0.5f,
                "Pop leaving page jumped back left! positions=$popLeftPositions",
            )
        }
        onNodeWithTag("root_main").assertIsDisplayed()
    }

    @Test
    fun switchingBetweenSingleAndDualPaneNeverDisposesOrRemountsArticle() = runComposeUiTest {
        val controller = ZhihuNavController()
        controller.navigate(Article(type = ArticleType.Answer, id = 100L))
        var isLargeLandscape by mutableStateOf(false)
        var articleMountCount = 0
        var articleDisposeCount = 0

        setContent {
            ZhihuNavHost(
                navController = controller,
                isLargeLandscape = isLargeLandscape,
                listPaneWidth = 360.dp,
                isAccountMainTab = false,
                onDragDivider = {},
                onAdjustDividerBy = {},
                onDragDividerStopped = {},
                onNavigateTopLevel = {},
            ) { entry ->
                if (entry.destination is Article) {
                    DisposableEffect(entry.id) {
                        articleMountCount++
                        onDispose { articleDisposeCount++ }
                    }
                    Box(Modifier.fillMaxSize().testTag("page_article")) { Text("Article") }
                } else {
                    Box(Modifier.fillMaxSize().testTag("root_main")) { Text("Main") }
                }
            }
        }

        waitForIdle()
        assertEquals(1, articleMountCount)
        assertEquals(0, articleDisposeCount)

        isLargeLandscape = true
        waitForIdle()
        assertEquals(1, articleMountCount)
        assertEquals(0, articleDisposeCount)
        onNodeWithTag("root_main").assertIsDisplayed()
        onNodeWithTag("page_article").assertIsDisplayed()

        isLargeLandscape = false
        waitForIdle()
        assertEquals(1, articleMountCount)
        assertEquals(0, articleDisposeCount)
        onNodeWithTag("page_article").assertIsDisplayed()
    }
}
