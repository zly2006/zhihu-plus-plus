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

import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.github.zly2006.zhihu.filter.ContentOpenEventSupport
import com.github.zly2006.zhihu.filter.ContentOpenFrom
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.CommentNavigationHandoff
import com.github.zly2006.zhihu.navigation.Home
import com.github.zly2006.zhihu.navigation.Login
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.PaneSlot
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.ProjectedZhihuPanes
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.Search
import com.github.zly2006.zhihu.navigation.Video
import com.github.zly2006.zhihu.navigation.WriteAnswer
import com.github.zly2006.zhihu.navigation.ZhihuNavController
import com.github.zly2006.zhihu.navigation.isDetailPaneDestination
import com.github.zly2006.zhihu.navigation.projectZhihuPanes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AdaptiveListDetailTest {
    @Test
    fun defaultRatioMatchesReferenceAndRespectsMinimumWidths() {
        assertEquals((1264f / 3f).dp, normalizedListPaneWidth(1280.dp, DEFAULT_LIST_PANE_RATIO))
        assertEquals(MIN_LIST_PANE_WIDTH, normalizedListPaneWidth(840.dp, 0f))
        assertEquals(344.dp, normalizedListPaneWidth(840.dp, 1f))
    }

    @Test
    fun detailPaneDestinationClassificationExcludesQuestionLists() {
        assertTrue(Article(type = ArticleType.Article, id = 1).isDetailPaneDestination())
        assertTrue(Pin(id = 3).isDetailPaneDestination())
        assertFalse(Question(questionId = 2).isDetailPaneDestination())
        assertFalse(Search().isDetailPaneDestination())
        assertTrue(CommentHolder("comment", Article(type = ArticleType.Answer, id = 1)).isDetailPaneDestination())
        assertFalse(CommentHolder("comment", Question(questionId = 2)).isDetailPaneDestination())
    }

    @Test
    fun landscapeListDetailNeedsEnabledPreferenceAndTabletOrDesktopCapability() {
        assertTrue(
            canShowLandscapeListDetail(
                enabled = true,
                deviceSupportsListDetail = true,
                preferenceEnabled = true,
                width = 1000.dp,
                height = 600.dp,
            ),
        )
        assertFalse(
            canShowLandscapeListDetail(
                enabled = true,
                deviceSupportsListDetail = false,
                preferenceEnabled = true,
                width = 1000.dp,
                height = 600.dp,
            ),
        )
        assertFalse(
            canShowLandscapeListDetail(
                enabled = true,
                deviceSupportsListDetail = true,
                preferenceEnabled = false,
                width = 1000.dp,
                height = 600.dp,
            ),
        )
    }

    @Test
    fun singleStackUnwindsDeepNestedQuestionAnswerChainAndDestroysPoppedEntries() {
        val controller = ZhihuNavController()
        val answerA = Article(type = ArticleType.Answer, id = 10L)
        val question1 = Question(questionId = 100L)
        val answerB = Article(type = ArticleType.Answer, id = 20L)
        val question2 = Question(questionId = 200L)
        val answerC = Article(type = ArticleType.Answer, id = 30L)

        controller.navigate(answerA)
        controller.navigate(question1)
        controller.navigate(answerB)
        controller.navigate(question2)
        controller.navigate(answerC)

        val poppedEntry = controller.currentEntry
        assertEquals(listOf(MainTabs, answerA, question1, answerB, question2, answerC), controller.currentBackStack.map { it.destination })

        val single = assertIs<ProjectedZhihuPanes.SinglePane>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = false))
        assertEquals(answerC, single.top.destination)
        assertEquals(question2, single.previous?.destination)

        assertTrue(controller.popBackStack())
        assertEquals(Lifecycle.State.DESTROYED, poppedEntry.lifecycle.currentState)
        assertEquals(question2, controller.currentDestination)
        assertTrue(controller.popBackStack())
        assertEquals(answerB, controller.currentDestination)
        assertTrue(controller.popBackStack())
        assertEquals(question1, controller.currentDestination)
        assertTrue(controller.popBackStack())
        assertEquals(answerA, controller.currentDestination)
        assertTrue(controller.popBackStack())
        assertEquals(MainTabs, controller.currentDestination)
        assertFalse(controller.popBackStack())
    }

    @Test
    fun wideLandscapeProjectionTracksLeftAndRightBackTargetsAndPreservesAncestorOnSameListReplace() {
        val controller = ZhihuNavController()
        val answerA = Article(type = ArticleType.Answer, id = 10L)
        val questionQ = Question(questionId = 100L)
        val answerB = Article(type = ArticleType.Answer, id = 20L)
        val answerC = Article(type = ArticleType.Answer, id = 30L)

        // [MainTabs] -> DualPane(MainTabs | null)
        val rootPane = assertIs<ProjectedZhihuPanes.DualPane>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true))
        assertEquals(MainTabs, rootPane.left.destination)
        assertNull(rootPane.right)
        assertNull(rootPane.backTargetPane)

        // [MainTabs, A] -> DualPane(MainTabs | A), back peels Right -> null
        controller.navigate(answerA)
        val withA = assertIs<ProjectedZhihuPanes.DualPane>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true))
        assertEquals(MainTabs, withA.left.destination)
        assertEquals(answerA, withA.right?.destination)
        assertEquals(PaneSlot.Right, withA.backTargetPane)
        assertNull(withA.backRevealedEntry)

        // [MainTabs, A, Q] -> DualPane(Q | A), back peels Left -> MainTabs while keeping A
        controller.navigate(questionQ)
        val qEntry = controller.currentEntry
        val withQ = assertIs<ProjectedZhihuPanes.DualPane>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true))
        assertEquals(questionQ, withQ.left.destination)
        assertEquals(answerA, withQ.right?.destination)
        assertEquals(PaneSlot.Left, withQ.backTargetPane)
        assertEquals(MainTabs, withQ.backRevealedEntry?.destination)

        // [MainTabs, A, Q, B] -> DualPane(Q | B), back peels Right -> A
        controller.navigate(answerB, source = questionQ, replaceDetailTailFromEntryId = qEntry.id)
        val withB = assertIs<ProjectedZhihuPanes.DualPane>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true))
        assertEquals(questionQ, withB.left.destination)
        assertEquals(answerB, withB.right?.destination)
        assertEquals(PaneSlot.Right, withB.backTargetPane)
        assertEquals(answerA, withB.backRevealedEntry?.destination)

        // Click C in left pane Q: replaces B after Q, preserving A below Q!
        controller.navigate(answerC, source = questionQ, replaceDetailTailFromEntryId = qEntry.id)
        assertEquals(listOf(MainTabs, answerA, questionQ, answerC), controller.currentBackStack.map { it.destination })
    }

    @Test
    fun fullScreenDestinationAndSettingsFromLoginStaySinglePaneEvenOnWideLandscape() {
        val controller = ZhihuNavController()
        controller.navigate(Article(type = ArticleType.Answer, id = 1L))
        controller.navigate(WriteAnswer(questionId = 2L))
        val writePane = assertIs<ProjectedZhihuPanes.SinglePane>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true))
        assertEquals(WriteAnswer(questionId = 2L), writePane.top.destination)

        controller.popBackStack()
        controller.navigate(Login)
        controller.navigate(Account.SystemAndUpdateSettings("allowTelemetry"), source = Login)
        val telemetryPane = assertIs<ProjectedZhihuPanes.SinglePane>(
            projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true),
        )
        assertEquals(Account.SystemAndUpdateSettings("allowTelemetry"), telemetryPane.top.destination)
        assertEquals(Login, telemetryPane.previous?.destination)
    }

    @Test
    fun deepStackMountsOnlyActiveLayersAtRestAndAtMostOneExtraLayerDuringDragOrTransition() {
        val controller = ZhihuNavController()
        repeat(10) { idx ->
            controller.navigate(Question(questionId = idx.toLong() + 1L))
            controller.navigate(Article(type = ArticleType.Answer, id = idx.toLong() + 100L))
        }
        assertEquals(21, controller.currentBackStack.size)

        // 窄屏：静止态严格只有 1 层；拖拽预测性返回时严格只有 2 层（绝不渲染栈底 19 层）
        val narrowProjected = projectZhihuPanes(controller.currentBackStack, isLargeLandscape = false)
        val narrowUnderneath = projectZhihuPanes(controller.currentBackStack.dropLast(1), isLargeLandscape = false)
        val narrowRest = buildRenderedLayers(narrowProjected, narrowUnderneath, isDraggingBack = false, transition = null)
        val narrowDrag = buildRenderedLayers(narrowProjected, narrowUnderneath, isDraggingBack = true, transition = null)
        assertEquals(1, narrowRest.size)
        assertEquals(2, narrowDrag.size)

        // 宽屏双栏：静止态严格只有 2 层（左栏 + 右栏）；拖拽时只多挂紧贴下方的 1 层（共 3 层）
        val wideProjected = projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true)
        val wideUnderneath = projectZhihuPanes(controller.currentBackStack.dropLast(1), isLargeLandscape = true)
        val wideRest = buildRenderedLayers(wideProjected, wideUnderneath, isDraggingBack = false, transition = null)
        val wideDrag = buildRenderedLayers(wideProjected, wideUnderneath, isDraggingBack = true, transition = null)
        assertEquals(2, wideRest.size)
        assertEquals(3, wideDrag.size)
    }

    @Test
    fun navControllerHandlesCommentHolderVideoOpenFromReplaceTopAndSerializationRoundTrip() {
        val accepted = mutableListOf<NavDestination>()
        var videoCallback: Pair<Video, NavDestination?>? = null
        val controller = ZhihuNavController(
            onRouteAccepted = accepted::add,
            onVideoNavigate = { video, source -> videoCallback = video to source },
        )
        controller.currentMainTabOpenFrom = ContentOpenFrom.HOME_FEED

        val answer1 = Article(type = ArticleType.Answer, id = 42L)
        controller.navigate(CommentHolder("999", answer1))
        assertEquals(answer1, controller.currentDestination)
        assertEquals("999", CommentNavigationHandoff.consumeCommentId(answer1))
        assertEquals(ContentOpenFrom.HOME_FEED, ContentOpenEventSupport.consumePendingOpenFrom(answer1))

        val answer2 = Article(type = ArticleType.Answer, id = 43L)
        controller.replaceTop(answer2, source = answer1)
        assertEquals(listOf(MainTabs, answer2), controller.currentBackStack.map { it.destination })
        assertEquals(ContentOpenFrom.ANSWER_SWITCH, ContentOpenEventSupport.consumePendingOpenFrom(answer2))

        controller.navigate(Video(777L), source = answer2)
        assertEquals(Video(777L) to answer2, videoCallback)
        assertEquals(listOf(answer1, answer2, Video(777L)), accepted)

        val serialized = controller.serializeDestinations()
        assertEquals(listOf(MainTabs, answer2), ZhihuNavController.deserializeDestinations(serialized))

        controller.navigate(MainTabs)
        assertEquals(listOf(MainTabs), controller.currentBackStack.map { it.destination })
        assertEquals(Home, controller.pendingMainTabTarget)
    }
}
