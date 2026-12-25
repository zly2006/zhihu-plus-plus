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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.zly2006.zhihu.filter.ContentOpenFrom
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.CollectionContent
import com.github.zly2006.zhihu.navigation.Collections
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.History
import com.github.zly2006.zhihu.navigation.Home
import com.github.zly2006.zhihu.navigation.LayerRole
import com.github.zly2006.zhihu.navigation.Login
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.NavBackStackViewModelStore
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.NavMotionState
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.navigation.PaneSlot
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.ProjectedPanes
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.SavedZhihuNavEntry
import com.github.zly2006.zhihu.navigation.SavedZhihuNavState
import com.github.zly2006.zhihu.navigation.Search
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.navigation.SentenceSimilarityTest
import com.github.zly2006.zhihu.navigation.StackTransitionKind
import com.github.zly2006.zhihu.navigation.StackTransitionState
import com.github.zly2006.zhihu.navigation.Topic
import com.github.zly2006.zhihu.navigation.Video
import com.github.zly2006.zhihu.navigation.WriteAnswer
import com.github.zly2006.zhihu.navigation.WritePin
import com.github.zly2006.zhihu.navigation.ZhihuNavController
import com.github.zly2006.zhihu.navigation.ZhihuNavEntry
import com.github.zly2006.zhihu.navigation.buildRenderedLayers
import com.github.zly2006.zhihu.navigation.isDetailPaneDestination
import com.github.zly2006.zhihu.navigation.projectZhihuPanes
import com.github.zly2006.zhihu.reading.ReadingContentType
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AdaptiveListDetailTest {
    @Test
    fun defaultRatioMatchesReferenceAndRespectsMinimumWidths() {
        assertEquals(((1280.dp - LIST_DETAIL_DIVIDER_WIDTH).value / 3f).dp, normalizedListPaneWidth(1280.dp, DEFAULT_LIST_PANE_RATIO))
        assertEquals(MIN_LIST_PANE_WIDTH, normalizedListPaneWidth(840.dp, 0f))
        assertEquals(359.dp, normalizedListPaneWidth(840.dp, 1f))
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

        val single = assertIs<ProjectedPanes.SinglePane<ZhihuNavEntry>>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = false))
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
        val rootPane = assertIs<ProjectedPanes.DualPane<ZhihuNavEntry>>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true))
        assertEquals(MainTabs, rootPane.left.destination)
        assertNull(rootPane.right)
        assertNull(rootPane.backTargetPane)

        // [MainTabs, A] -> DualPane(MainTabs | A), back peels Right -> null
        controller.navigate(answerA)
        val withA = assertIs<ProjectedPanes.DualPane<ZhihuNavEntry>>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true))
        assertEquals(MainTabs, withA.left.destination)
        assertEquals(answerA, withA.right?.destination)
        assertEquals(PaneSlot.Right, withA.backTargetPane)
        assertNull(withA.backRevealedEntry)

        // [MainTabs, A, Q] -> DualPane(Q | A), back peels Left -> MainTabs while keeping A
        controller.navigate(questionQ)
        val qEntry = controller.currentEntry
        val withQ = assertIs<ProjectedPanes.DualPane<ZhihuNavEntry>>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true))
        assertEquals(questionQ, withQ.left.destination)
        assertEquals(answerA, withQ.right?.destination)
        assertEquals(PaneSlot.Left, withQ.backTargetPane)
        assertEquals(MainTabs, withQ.backRevealedEntry?.destination)

        // [MainTabs, A, Q, B] -> DualPane(Q | B), back peels Right -> A
        controller.navigate(answerB, source = questionQ, replaceDetailTailFromEntryId = qEntry.id)
        val withB = assertIs<ProjectedPanes.DualPane<ZhihuNavEntry>>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true))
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
        val writePane = assertIs<ProjectedPanes.SinglePane<ZhihuNavEntry>>(projectZhihuPanes(controller.currentBackStack, isLargeLandscape = true))
        assertEquals(WriteAnswer(questionId = 2L), writePane.top.destination)

        controller.popBackStack()
        controller.navigate(Login)
        controller.navigate(Account.SystemAndUpdateSettings("allowTelemetry"), source = Login)
        val telemetryPane = assertIs<ProjectedPanes.SinglePane<ZhihuNavEntry>>(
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
        assertEquals("999", controller.currentEntry.consumeInitialCommentId())
        assertNull(controller.currentEntry.consumeInitialCommentId())
        assertEquals(ContentOpenFrom.HOME_FEED, controller.currentEntry.openFrom)

        val answer2 = Article(type = ArticleType.Answer, id = 43L)
        controller.replaceTop(answer2, source = answer1)
        assertEquals(listOf(MainTabs, answer2), controller.currentBackStack.map { it.destination })
        assertNull(controller.currentEntry.consumeInitialCommentId())
        assertEquals(ContentOpenFrom.ANSWER_SWITCH, controller.currentEntry.openFrom)

        controller.navigate(Video(777L), source = answer2)
        assertEquals(Video(777L) to answer2, videoCallback)
        assertEquals(listOf(answer1, answer2, Video(777L)), accepted)

        val serialized = controller.serializeState()
        val restored = ZhihuNavController.restore(serialized)
        assertEquals(listOf(MainTabs, answer2), restored.currentBackStack.map { it.destination })
        assertEquals(controller.currentBackStack.map { it.id }, restored.currentBackStack.map { it.id })
        assertEquals(ContentOpenFrom.ANSWER_SWITCH, restored.currentEntry.openFrom)

        controller.navigate(MainTabs)
        assertEquals(listOf(MainTabs), controller.currentBackStack.map { it.destination })
        assertEquals(Home, controller.pendingMainTabTarget)
    }

    @Test
    fun predictiveBackCommitIsContinuousMonotonicAndNeverRescalesUp() {
        val article = Article(type = ArticleType.Answer, id = 10L)
        val width = 1080f
        val height = 2400f
        val eps = 1e-4f

        for (edge in listOf(0, 1)) {
            val expectedDir = if (edge == 1) -1f else 1f
            for (d0 in listOf(0.15f, 0.50f, 0.85f)) {
                val dragTransform = computeLayerTransform(
                    role = LayerRole.PeelingDrag,
                    destination = article,
                    widthPx = width,
                    heightPx = height,
                    dragProgress = d0,
                    swipeEdge = edge,
                    transition = null,
                    transitionProgress = 1f,
                )
                val commitTransition = StackTransitionState<ZhihuNavEntry>(
                    id = 1L,
                    kind = StackTransitionKind.Pop,
                    predictiveStartProgress = d0,
                    predictiveCommitEdge = edge,
                )
                val commitStart = computeLayerTransform(
                    role = LayerRole.LeavingTransition,
                    destination = article,
                    widthPx = width,
                    heightPx = height,
                    dragProgress = 0f,
                    swipeEdge = edge,
                    transition = commitTransition,
                    transitionProgress = 0f,
                )

                // 松手首帧必须与拖拽末帧完全连续（零跳变）
                assertEquals(dragTransform.translationX, commitStart.translationX, eps)
                assertEquals(dragTransform.scale, commitStart.scale, eps)
                assertEquals(dragTransform.alpha, commitStart.alpha, eps)
                assertEquals(dragTransform.cornerRadiusDp, commitStart.cornerRadiusDp, eps)
                assertEquals(dragTransform.shadowElevationDp, commitStart.shadowElevationDp, eps)

                // 整个正式返回阶段：缩放锁定不再回弹变大，位移严格沿同一 swipeEdge 方向单调外移，透明度单调下降
                var prevAbsX = kotlin.math.abs(commitStart.translationX)
                var prevAlpha = commitStart.alpha
                for (step in 1..10) {
                    val p = step / 10f
                    val t = computeLayerTransform(
                        role = LayerRole.LeavingTransition,
                        destination = article,
                        widthPx = width,
                        heightPx = height,
                        dragProgress = 0f,
                        swipeEdge = edge,
                        transition = commitTransition,
                        transitionProgress = p,
                    )
                    assertEquals(dragTransform.scale, t.scale, eps)
                    assertTrue(t.translationX * expectedDir >= 0f)
                    assertTrue(kotlin.math.abs(t.translationX) >= prevAbsX - eps)
                    assertTrue(t.alpha <= prevAlpha + eps)
                    prevAbsX = kotlin.math.abs(t.translationX)
                    prevAlpha = t.alpha
                }

                // 底层露出页同样严格连续且全程不缩放
                val underDrag = computeLayerTransform(
                    role = LayerRole.UnderneathDrag,
                    destination = MainTabs,
                    widthPx = width,
                    heightPx = height,
                    dragProgress = d0,
                    swipeEdge = edge,
                    transition = null,
                    transitionProgress = 1f,
                )
                val underCommitStart = computeLayerTransform(
                    role = LayerRole.SettlingAfterDrag,
                    destination = MainTabs,
                    widthPx = width,
                    heightPx = height,
                    dragProgress = 0f,
                    swipeEdge = edge,
                    transition = commitTransition,
                    transitionProgress = 0f,
                )
                val underCommitEnd = computeLayerTransform(
                    role = LayerRole.SettlingAfterDrag,
                    destination = MainTabs,
                    widthPx = width,
                    heightPx = height,
                    dragProgress = 0f,
                    swipeEdge = edge,
                    transition = commitTransition,
                    transitionProgress = 1f,
                )
                assertEquals(1f, underDrag.scale, eps)
                assertEquals(underDrag.translationX, underCommitStart.translationX, eps)
                assertEquals(1f, underCommitStart.scale, eps)
                assertEquals(0f, underCommitEnd.translationX, eps)
                assertEquals(1f, underCommitEnd.scale, eps)
            }
        }

        // 非预测返回（普通返回按钮）：全程保持原始比例不缩放
        val normalPop = StackTransitionState<ZhihuNavEntry>(id = 2L, kind = StackTransitionKind.Pop)
        for (p in listOf(0f, 0.5f, 1f)) {
            val t = computeLayerTransform(
                role = LayerRole.LeavingTransition,
                destination = article,
                widthPx = width,
                heightPx = height,
                dragProgress = 0f,
                swipeEdge = 0,
                transition = normalPop,
                transitionProgress = p,
            )
            assertEquals(1f, t.scale, eps)
            assertEquals(width * p, t.translationX, eps)
        }
    }

    @Test
    fun navMotionStateCommitPopAndFinishTransitionNeverFlashFullScaleOrAlpha() {
        val controller = ZhihuNavController()
        val motion = NavMotionState(
            initialStack = controller.currentBackStack,
            initialIsLargeLandscape = false,
            projectPanes = ::projectZhihuPanes,
            computeTransform = { role, entry, widthPx, heightPx, dragProgress, swipeEdge, transition, transitionProgress ->
                computeLayerTransform(
                    role = role,
                    destination = entry.destination,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    dragProgress = dragProgress,
                    swipeEdge = swipeEdge,
                    transition = transition,
                    transitionProgress = transitionProgress,
                )
            },
        )
        controller.onBackStackChanged = { prev, curr ->
            motion.onStackChanged(prev, curr, isLargeLandscape = false)
        }
        val answerA = Article(type = ArticleType.Answer, id = 318L)
        val width = 1080f
        val height = 2400f
        val eps = 1e-4f

        for (attempt in 1..2) {
            for (edge in listOf(1, 0)) {
                controller.navigate(answerA)
                val pushId = assertNotNull(motion.activeTransition?.id)
                motion.finishTransition(pushId)

                val mainEntry = controller.currentBackStack.first()
                val articleEntry = controller.currentBackStack.last()

                // 模拟预测性返回拖到 0.45f
                motion.onSwipeEdge(edge)
                motion.updatePredictiveDrag(
                    backStack = controller.currentBackStack,
                    isLargeLandscape = false,
                    progress = 0.45f,
                )
                val dragArticle = motion.computeTransformForEntry(articleEntry, width, height)
                val dragMain = motion.computeTransformForEntry(mainEntry, width, height)
                val dragScrim = motion.computeScrimAlphaForEntry(mainEntry.id)
                assertEquals(1f - 0.10f * 0.45f, dragArticle.scale, eps)

                // 松手原子提交：popBackStack 通过 onBackStackChanged 在同一 Snapshot 内原子切换状态
                assertTrue(controller.popBackStack())

                val beforeRecomposeArticle = motion.computeTransformForEntry(articleEntry, width, height)
                val beforeRecomposeMain = motion.computeTransformForEntry(mainEntry, width, height)
                val beforeRecomposeScrim = motion.computeScrimAlphaForEntry(mainEntry.id)

                assertEquals(dragArticle.scale, beforeRecomposeArticle.scale, eps)
                assertEquals(dragArticle.translationX, beforeRecomposeArticle.translationX, eps)
                assertEquals(dragArticle.alpha, beforeRecomposeArticle.alpha, eps)
                assertEquals(dragArticle.cornerRadiusDp, beforeRecomposeArticle.cornerRadiusDp, eps)
                assertEquals(dragMain.translationX, beforeRecomposeMain.translationX, eps)
                assertEquals(1f, beforeRecomposeMain.scale, eps)
                assertEquals(dragScrim, beforeRecomposeScrim, eps)

                // 退场动画结束：finishTransition 置空 activeTransition 后、下一帧卸载前，
                // 已出栈的 articleEntry 必须保持 alpha = 0f（绝不闪现 0% 正常态）
                val commitTransitionId = assertNotNull(motion.activeTransition?.id)
                motion.finishTransition(commitTransitionId)
                assertNull(motion.activeTransition)

                val afterFinishBeforeUnmount = motion.computeTransformForEntry(articleEntry, width, height)
                assertEquals(0f, afterFinishBeforeUnmount.alpha, eps)

                // 仍在栈内的首页保持正常可见
                val afterFinishMain = motion.computeTransformForEntry(mainEntry, width, height)
                assertEquals(1f, afterFinishMain.alpha, eps)
                assertEquals(1f, afterFinishMain.scale, eps)
                assertEquals(0f, afterFinishMain.translationX, eps)
            }
        }
    }

    @Test
    fun allNavDestinationSubtypesRoundTripSerializeAndInvalidJsonFallsBack() {
        val allDestinations: List<NavDestination> = listOf(
            MainTabs,
            Login,
            History,
            Account.AppearanceSettings("theme"),
            Account.ReadingSettings,
            Account.RecommendSettings("filter"),
            Account.RecommendSettings.Blocklist,
            Account.RecommendSettings.BlockedFeedHistory,
            Account.IdentityManagement,
            Account.SystemAndUpdateSettings("allowTelemetry"),
            Account.SettingsSearch,
            Account.OpenSourceLicenses,
            Account.DeveloperSettings,
            Account.DeveloperSettings.ColorScheme,
            Notification,
            Notification.NotificationSettings("push"),
            Notification.Entry("like", "赞同"),
            Notification.Invitations,
            Notification.Message("peer1", "测试用户", "https://example.com/a.png"),
            SentenceSimilarityTest,
            Search("kotlin", "hash123", "作者"),
            Collections("user-token"),
            CollectionContent("col-1"),
            Article(
                title = "回答标题",
                type = ArticleType.Answer,
                id = 101L,
                authorName = "作者A",
                authorBio = "简介",
                avatarSrc = "https://example.com/avatar.png",
                excerpt = "摘要",
                readingQueueSourceId = "home:recommend",
                authorId = "a1",
                authorUrlToken = "author-a",
                questionId = 202L,
                contentPreviewKey = "preview-1",
            ),
            Article(type = ArticleType.Article, id = 102L, title = "专栏标题"),
            CommentHolder("c1", Article(type = ArticleType.Answer, id = 103L)),
            SegmentCommentHolder("103", "answer", "s1", "正文片段", "p1", 0, 4),
            Question(202L, "问题标题", readingQueueSourceId = "home:recommend"),
            WriteAnswer(202L, "问题标题", "问题详情"),
            WritePin("话题", "topic-1"),
            Person("0123456789abcdef0123456789abcdef", "tester", "测试者", "answers"),
            Video(303L),
            Pin(404L, "想法作者", readingQueueSourceId = "follow:dynamic"),
            Topic("t1", "Kotlin", "hot"),
        )
        val saved = SavedZhihuNavState(
            controllerId = "ctrl-all",
            nextEntryNumber = allDestinations.size.toLong(),
            entries = allDestinations.mapIndexed { idx, dest ->
                SavedZhihuNavEntry(
                    id = "ctrl-all:${idx + 1}",
                    destination = dest,
                    openFrom = ContentOpenFrom.HOME_FEED,
                    pendingCommentId = if (dest is Article) "cm-${dest.id}" else null,
                )
            },
        )
        val controller = ZhihuNavController(savedState = saved)
        val raw = controller.serializeState()
        val restored = ZhihuNavController.restore(raw)

        assertEquals(allDestinations, restored.currentBackStack.map { it.destination })
        assertEquals(saved.entries.map { it.id }, restored.currentBackStack.map { it.id })
        assertEquals(
            allDestinations.map { ContentOpenFrom.HOME_FEED },
            restored.currentBackStack.map { it.openFrom },
        )

        val fallback = ZhihuNavController.restore("not-valid-json", fallbackStart = MainTabs)
        assertEquals(listOf(MainTabs), fallback.currentBackStack.map { it.destination })
    }

    @Test
    fun stateRestorePreservesNonSequentialEntryIdsContextAndPreventsIdCollision() {
        val controller = ZhihuNavController()
        controller.currentMainTabOpenFrom = ContentOpenFrom.HOME_FEED
        val answerA = Article(type = ArticleType.Answer, id = 10L)
        val answerB = Article(type = ArticleType.Answer, id = 20L)
        val answerC = Article(type = ArticleType.Answer, id = 30L)
        val answerD = Article(type = ArticleType.Answer, id = 40L)

        controller.navigate(answerA)
        val poppedId = controller.currentEntry.id
        assertTrue(controller.popBackStack())

        controller.navigate(CommentHolder("comment-b", answerB))
        val entryBId = controller.currentEntry.id
        controller.navigate(CommentHolder("comment-c", answerC))
        val entryCId = controller.currentEntry.id
        assertEquals("comment-c", controller.currentEntry.consumeInitialCommentId())

        val serialized = controller.serializeState()
        val restored = ZhihuNavController.restore(serialized)

        assertEquals(listOf(MainTabs, answerB, answerC), restored.currentBackStack.map { it.destination })
        assertEquals(entryBId, restored.currentBackStack[1].id)
        assertEquals(entryCId, restored.currentBackStack[2].id)
        assertNotEquals(poppedId, restored.currentBackStack[1].id)
        assertEquals(ContentOpenFrom.HOME_FEED, restored.currentBackStack[1].openFrom)
        assertEquals("comment-b", restored.currentBackStack[1].consumeInitialCommentId())
        assertNull(restored.currentBackStack[2].consumeInitialCommentId())

        restored.navigate(answerD)
        val newEntryDId = restored.currentEntry.id
        assertTrue(newEntryDId !in setOf(restored.currentBackStack[0].id, poppedId, entryBId, entryCId))
    }

    private class TrackingViewModel : ViewModel() {
        var cleared = false
            private set

        override fun onCleared() {
            cleared = true
        }
    }

    @Test
    fun hostedViewModelStoreSurvivesConfigChangeAndClearsOnPopAndHostFinish() {
        val activityStore = ViewModelStore()
        val hostFactory = viewModelFactory { initializer { NavBackStackViewModelStore() } }
        val hostStore = ViewModelProvider.create(activityStore, hostFactory)[NavBackStackViewModelStore::class]
        val trackingFactory = viewModelFactory { initializer { TrackingViewModel() } }

        val controller = ZhihuNavController(
            savedState = ZhihuNavController.createFreshState(listOf(MainTabs)),
            viewModelStoreHost = hostStore,
        )
        val answerA = Article(type = ArticleType.Answer, id = 11L)
        val answerB = Article(type = ArticleType.Answer, id = 22L)
        controller.navigate(answerA)
        val oldEntryA = controller.currentEntry
        val vmA = ViewModelProvider.create(oldEntryA.viewModelStore, trackingFactory)[TrackingViewModel::class]

        controller.navigate(answerB)
        val oldEntryB = controller.currentEntry
        val vmB = ViewModelProvider.create(oldEntryB.viewModelStore, trackingFactory)[TrackingViewModel::class]

        // 模拟 Android 配置变更（旋屏）：保存状态并退出旧组合，宿主 Activity ViewModelStore 存活
        val saved = controller.serializeState()
        controller.disposeComposition()
        assertEquals(Lifecycle.State.DESTROYED, oldEntryA.lifecycle.currentState)
        assertEquals(Lifecycle.State.DESTROYED, oldEntryB.lifecycle.currentState)
        assertFalse(vmA.cleared)
        assertFalse(vmB.cleared)

        // 重建的新 Activity 使用同一宿主 NavBackStackViewModelStore 恢复控制器
        val restoredHostStore = ViewModelProvider.create(activityStore, hostFactory)[NavBackStackViewModelStore::class]
        assertSame(hostStore, restoredHostStore)
        val restored = ZhihuNavController.restore(saved, viewModelStoreHost = restoredHostStore)
        val newEntryA = restored.currentBackStack[1]
        val newEntryB = restored.currentBackStack[2]
        assertEquals(oldEntryA.id, newEntryA.id)
        assertEquals(oldEntryB.id, newEntryB.id)
        assertSame(vmA, ViewModelProvider.create(newEntryA.viewModelStore, trackingFactory)[TrackingViewModel::class])
        assertSame(vmB, ViewModelProvider.create(newEntryB.viewModelStore, trackingFactory)[TrackingViewModel::class])

        // 真正 pop 出栈 B 时立刻释放 B 的 ViewModel，保留 A
        assertTrue(restored.popBackStack())
        assertTrue(vmB.cleared)
        assertFalse(vmA.cleared)

        // 模拟宿主 Activity 永久销毁：清掉剩余所有条目 ViewModel
        activityStore.clear()
        assertTrue(vmA.cleared)
    }

    @Test
    fun openReadingDestinationAndDualPaneReplaceKeepSingleStackClean() {
        val a1 = Article(type = ArticleType.Answer, id = 1L)
        val q1 = Question(questionId = 10L)
        val a2 = Article(type = ArticleType.Answer, id = 2L)
        val q2 = Question(questionId = 20L)
        val a3 = Article(type = ArticleType.Answer, id = 3L)
        val unrelatedB = Article(type = ArticleType.Article, id = 999L)

        val itemA1 = ReadingQueueItem(ReadingContentType.Answer, id = 1L)
        val itemQ1 = ReadingQueueItem(ReadingContentType.Question, id = 10L)
        val itemA2 = ReadingQueueItem(ReadingContentType.Answer, id = 2L)
        val itemQ2 = ReadingQueueItem(ReadingContentType.Question, id = 20L)

        // 1. 窄屏跟读混合队列连续切换：始终原地替换，绝不把 Question 泄漏在栈里
        val narrow = ZhihuNavController()
        narrow.navigate(a1)
        narrow.openReadingDestination(q1, isLargeLandscape = false, previousPlayingItem = itemA1, autoFollowOnly = true)
        assertEquals(listOf(MainTabs, q1), narrow.currentBackStack.map { it.destination })
        narrow.openReadingDestination(a2, isLargeLandscape = false, previousPlayingItem = itemQ1, autoFollowOnly = true)
        assertEquals(listOf(MainTabs, a2), narrow.currentBackStack.map { it.destination })
        narrow.openReadingDestination(q2, isLargeLandscape = false, previousPlayingItem = itemA2, autoFollowOnly = true)
        assertEquals(listOf(MainTabs, q2), narrow.currentBackStack.map { it.destination })
        narrow.openReadingDestination(a3, isLargeLandscape = false, previousPlayingItem = itemQ2, autoFollowOnly = true)
        assertEquals(listOf(MainTabs, a3), narrow.currentBackStack.map { it.destination })

        // 1b. 后台听 A1、用户在看无关文章 B 或同 ID 不同类型内容：自动跟读绝不劫持；手动点跳转则压栈到 A2 且返回回 B
        val sameIdArticle = Article(type = ArticleType.Article, id = 1L)
        val background = ZhihuNavController()
        background.navigate(unrelatedB)
        background.openReadingDestination(a2, isLargeLandscape = false, previousPlayingItem = itemA1, autoFollowOnly = true)
        assertEquals(listOf(MainTabs, unrelatedB), background.currentBackStack.map { it.destination })
        background.replaceTop(sameIdArticle)
        background.openReadingDestination(a2, isLargeLandscape = false, previousPlayingItem = itemA1, autoFollowOnly = true)
        assertEquals(listOf(MainTabs, sameIdArticle), background.currentBackStack.map { it.destination })
        background.replaceTop(unrelatedB)
        background.openReadingDestination(a2, isLargeLandscape = false, previousPlayingItem = itemA1, autoFollowOnly = false)
        assertEquals(listOf(MainTabs, unrelatedB, a2), background.currentBackStack.map { it.destination })
        assertTrue(background.popBackStack())
        assertEquals(listOf(MainTabs, unrelatedB), background.currentBackStack.map { it.destination })

        // 2. 窄屏 [MainTabs, a1, q1] 时手动点跳转到栈下 a1：直接退栈揭开，不重复压栈
        val narrowCover = ZhihuNavController()
        narrowCover.navigate(a1)
        val origA1Id = narrowCover.currentEntry.id
        narrowCover.navigate(q1)
        narrowCover.openReadingDestination(a1, isLargeLandscape = false, previousPlayingItem = itemA1, autoFollowOnly = false)
        assertEquals(listOf(MainTabs, a1), narrowCover.currentBackStack.map { it.destination })
        assertEquals(origA1Id, narrowCover.currentEntry.id)

        // 3. 宽屏 [MainTabs, a1, q1]（左 q1 右 a1）：
        val wide = ZhihuNavController()
        wide.navigate(a1)
        val wideA1Id = wide.currentEntry.id
        wide.navigate(q1)
        val wideQ1Id = wide.currentEntry.id

        // 3a. 朗读切到已在左栏可见的 q1：不重建 q1
        wide.openReadingDestination(q1, isLargeLandscape = true, previousPlayingItem = itemA1, autoFollowOnly = true)
        assertEquals(listOf(MainTabs, a1, q1), wide.currentBackStack.map { it.destination })
        assertEquals(wideQ1Id, wide.currentEntry.id)

        // 3b. 左栏 q1 再次点击右栏已显示的同一回答 a1：不重复压栈
        wide.navigate(a1, source = q1, replaceDetailTailFromEntryId = wideQ1Id)
        assertEquals(listOf(MainTabs, a1, q1), wide.currentBackStack.map { it.destination })
        assertEquals(wideA1Id, wide.currentBackStack[1].id)

        // 3c. 朗读从 a1 切到 a2：原地替换右栏 a1，保留左栏 q1
        wide.openReadingDestination(a2, isLargeLandscape = true, previousPlayingItem = itemA1, autoFollowOnly = true)
        assertEquals(listOf(MainTabs, a2, q1), wide.currentBackStack.map { it.destination })
        assertEquals(wideQ1Id, wide.currentEntry.id)

        // 4. 宽屏 [MainTabs, q1] 切到 a1（对应 readingQueueCanSwitchFromDetailToQuestion）：保留左栏 q1 并打开右栏 a1
        val wideFromQ = ZhihuNavController()
        wideFromQ.navigate(q1)
        wideFromQ.openReadingDestination(a1, isLargeLandscape = true, previousPlayingItem = itemQ1, autoFollowOnly = true)
        assertEquals(listOf(MainTabs, q1, a1), wideFromQ.currentBackStack.map { it.destination })
        // 宽屏下 q1 已在左栏可见，切回 q1 保持双栏不弹空右栏；窄屏下 q1 被遮住，切回 q1 时 pop 回原 q1
        wideFromQ.openReadingDestination(q1, isLargeLandscape = true, previousPlayingItem = itemA1, autoFollowOnly = true)
        assertEquals(listOf(MainTabs, q1, a1), wideFromQ.currentBackStack.map { it.destination })
        wideFromQ.openReadingDestination(q1, isLargeLandscape = false, previousPlayingItem = itemA1, autoFollowOnly = true)
        assertEquals(listOf(MainTabs, q1), wideFromQ.currentBackStack.map { it.destination })

        // 5. 弹层阻塞计数器
        val blocker = ReadingAutoFollowBlocker()
        assertFalse(blocker.isBlocked)
        blocker.acquire()
        blocker.acquire()
        assertTrue(blocker.isBlocked)
        blocker.release()
        assertTrue(blocker.isBlocked)
        blocker.release()
        assertFalse(blocker.isBlocked)
    }
}
