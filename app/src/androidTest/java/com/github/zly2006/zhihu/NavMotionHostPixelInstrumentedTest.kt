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

package com.github.zly2006.zhihu

import android.util.Log
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.zly2006.zhihu.navigation.NavBackStackEntry
import com.github.zly2006.zhihu.navigation.NavMotionHost
import com.github.zly2006.zhihu.navigation.NavMotionState
import com.github.zly2006.zhihu.navigation.ProjectedPanes
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 基于纯红 / 纯绿 / 纯蓝测试页的像素级逐帧导航回归测试，直接验证 `:shared-navigation` 的
 * [NavMotionHost] 与 [NavMotionState] 在真实 Android `OnBackPressedDispatcher` + `PixelCopy` 渲染管线下的连续性。
 *
 * 使用固定 `MotionDurationScale(1f)` + 手动 16ms 步进时钟，即使在 CI `disable-animations: true`
 * 环境下也逐帧采集完整 180ms~280ms 过渡期间的真实 GPU 像素，杜绝任何松手放大闪屏、方向反转、
 * 退场末帧 0% 闪回与入/退场漏底闪烁回归。
 */
@RunWith(AndroidJUnit4::class)
class NavMotionHostPixelInstrumentedTest {
    private object FixedMotionDurationScale : MotionDurationScale {
        override val scaleFactor: Float = 1f
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>(effectContext = FixedMotionDurationScale)

    private enum class SolidPage(
        val color: Color,
    ) {
        Red(Color(0xFFE53935)),
        Green(Color(0xFF43A047)),
        Blue(Color(0xFF1E88E5)),
    }

    private class SolidStackHost {
        private var seq = 0L
        var onBackStackChanged: ((List<NavBackStackEntry<SolidPage>>, List<NavBackStackEntry<SolidPage>>) -> Unit)? = null
        var backStack: List<NavBackStackEntry<SolidPage>> by mutableStateOf(listOf(newEntry(SolidPage.Red)))
            private set

        private fun newEntry(page: SolidPage) = NavBackStackEntry("solid_${++seq}", page)

        fun push(page: SolidPage) {
            val prev = backStack
            val next = prev + newEntry(page)
            Snapshot.withMutableSnapshot {
                backStack = next
                onBackStackChanged?.invoke(prev, next)
            }
        }

        fun pop(): Boolean {
            val prev = backStack
            if (prev.size <= 1) return false
            val next = prev.dropLast(1)
            Snapshot.withMutableSnapshot {
                backStack = next
                onBackStackChanged?.invoke(prev, next)
            }
            return true
        }
    }

    private data class PixelFrame(
        val phase: String,
        val redRatio: Float,
        val greenRatio: Float,
        val blueRatio: Float,
        val greenLeftPx: Int,
        val greenRightPx: Int,
        val greenWidthPx: Int,
        val blueLeftPx: Int,
        val blueWidthPx: Int,
        val widthPx: Int,
    )

    private fun ImageBitmap.analyze(phase: String): PixelFrame {
        val map = toPixelMap()
        val w = map.width
        val h = map.height
        val stepX = (w / 48).coerceAtLeast(1)
        val stepY = (h / 48).coerceAtLeast(1)
        var total = 0
        var redCount = 0
        var greenCount = 0
        var blueCount = 0
        for (y in 0 until h step stepY) {
            for (x in 0 until w step stepX) {
                val c = map[x, y]
                val r = c.red * 255f
                val g = c.green * 255f
                val b = c.blue * 255f
                total++
                when {
                    g > r + 30f && g > b + 30f -> greenCount++
                    r > g + 30f && r > b + 30f -> redCount++
                    b > r + 30f && b > g + 30f -> blueCount++
                }
            }
        }
        val midY = h / 2
        var greenLeft = -1
        var greenRight = -1
        var blueLeft = -1
        var blueRight = -1
        for (x in 0 until w) {
            val c = map[x, midY]
            val r = c.red * 255f
            val g = c.green * 255f
            val b = c.blue * 255f
            if (g > r + 30f && g > b + 30f) {
                if (greenLeft < 0) greenLeft = x
                greenRight = x
            }
            if (b > r + 30f && b > g + 30f) {
                if (blueLeft < 0) blueLeft = x
                blueRight = x
            }
        }
        return PixelFrame(
            phase = phase,
            redRatio = redCount.toFloat() / total.coerceAtLeast(1),
            greenRatio = greenCount.toFloat() / total.coerceAtLeast(1),
            blueRatio = blueCount.toFloat() / total.coerceAtLeast(1),
            greenLeftPx = greenLeft,
            greenRightPx = greenRight,
            greenWidthPx = if (greenLeft >= 0) greenRight - greenLeft + 1 else 0,
            blueLeftPx = blueLeft,
            blueWidthPx = if (blueLeft >= 0) blueRight - blueLeft + 1 else 0,
            widthPx = w,
        )
    }

    private fun captureFrame(phase: String): PixelFrame =
        composeRule.onNodeWithTag("nav_pixel_root").captureToImage().analyze(phase)

    private fun mountSolidNavHost(): SolidStackHost {
        val host = SolidStackHost()
        composeRule.setContent {
            NavMotionHost(
                hostKey = host,
                backStack = host.backStack,
                isLargeLandscape = false,
                listPaneWidth = 360.dp,
                backgroundColor = Color.Black,
                projectPanes = { stack, _ ->
                    ProjectedPanes.SinglePane(
                        top = stack.last(),
                        previous = stack.getOrNull(stack.lastIndex - 1),
                    )
                },
                onPopBack = host::pop,
                registerStackChangeListener = { host.onBackStackChanged = it },
                modifier = Modifier.fillMaxSize().testTag("nav_pixel_root"),
            ) { layer ->
                Box(Modifier.fillMaxSize().background(layer.entry.destination.color))
            }
        }
        return host
    }

    /**
     * 核心红绿回归测试：红页 -> 绿页，重复两轮 × 左/右边缘预测性返回提交，
     * 逐 16ms 采集真实渲染像素，覆盖：
     * 1. 拖拽期间绿页像素宽度单调缩小，红页平滑露出；
     * 2. 松手提交后每一帧绿页宽度与面积绝不回弹变大；
     * 3. 退场方向严格与 swipeEdge 一致（右边缘向左滑出、左边缘向右滑出）；
     * 4. 提交首帧不瞬移消失、退场末帧及卸载后绝不闪现 0% 正常态绿页。
     */
    @Test
    fun predictiveBackCommitPixelContinuityAcrossRepeatedOpens() {
        composeRule.mainClock.autoAdvance = false
        val host = mountSolidNavHost()
        composeRule.mainClock.advanceTimeByFrame()

        val initialRed = captureFrame("initial_red")
        assertTrue("Expected full red initially: $initialRed", initialRed.redRatio > 0.95f && initialRed.greenRatio == 0f)

        for (attempt in 1..2) {
            for (edge in listOf(BackEventCompat.EDGE_RIGHT, BackEventCompat.EDGE_LEFT)) {
                composeRule.runOnUiThread { host.push(SolidPage.Green) }
                composeRule.mainClock.advanceTimeBy(320L)
                composeRule.mainClock.advanceTimeByFrame()

                val fullGreen = captureFrame("full_green_${attempt}_e$edge")
                assertTrue("Expected full green page: $fullGreen", fullGreen.greenRatio > 0.95f && fullGreen.greenWidthPx > 200)

                // 预测返回拖拽至 0.25 -> 0.50
                composeRule.runOnUiThread {
                    composeRule.activity.onBackPressedDispatcher.dispatchOnBackStarted(
                        BackEventCompat(0f, 400f, 0f, edge),
                    )
                    composeRule.activity.onBackPressedDispatcher.dispatchOnBackProgressed(
                        BackEventCompat(80f, 400f, 0.25f, edge),
                    )
                }
                composeRule.mainClock.advanceTimeByFrame()
                val drag25 = captureFrame("drag25_${attempt}_e$edge")

                composeRule.runOnUiThread {
                    composeRule.activity.onBackPressedDispatcher.dispatchOnBackProgressed(
                        BackEventCompat(160f, 400f, 0.50f, edge),
                    )
                }
                composeRule.mainClock.advanceTimeByFrame()
                val drag50 = captureFrame("drag50_${attempt}_e$edge")

                assertTrue(
                    "Attempt $attempt edge=$edge: green width should shrink during drag: full=$fullGreen d25=$drag25 d50=$drag50",
                    drag25.greenWidthPx < fullGreen.greenWidthPx - 4 && drag50.greenWidthPx < drag25.greenWidthPx - 4,
                )
                assertTrue(
                    "Attempt $attempt edge=$edge: red underneath should peek during drag: d50=$drag50",
                    drag50.redRatio > 0.02f,
                )

                // 松手提交，逐 16ms 采集完整 180ms 退场 + finishTransition + 卸载后帧
                composeRule.runOnUiThread {
                    composeRule.activity.onBackPressedDispatcher.onBackPressed()
                }
                val commitFrames = mutableListOf<PixelFrame>()
                repeat(18) { step ->
                    composeRule.mainClock.advanceTimeByFrame()
                    commitFrames += captureFrame("commit_${attempt}_e${edge}_f$step")
                    composeRule.mainClock.advanceTimeBy(16L)
                }
                Log.i(
                    "NavPixelTest",
                    "attempt=$attempt edge=$edge fullW=${fullGreen.greenWidthPx} drag50=($drag50) commit=${
                        commitFrames.map { "${it.phase}:g=${"%.2f".format(it.greenRatio)},w=${it.greenWidthPx},l=${it.greenLeftPx},r=${it.greenRightPx}" }
                    }",
                )

                // 断言 1：提交首帧绿页仍平滑在场，不得一帧瞬移漏出全红底页
                assertTrue(
                    "Attempt $attempt edge=$edge: first commit frame vanished abruptly! drag50=$drag50 first=${commitFrames.first()}",
                    commitFrames.first().greenRatio >= drag50.greenRatio * 0.55f,
                )

                // 断言 2：整个提交退场期间，绿页宽度与覆盖占比绝不回弹变大，且末尾绝不闪回 0% 正常态
                var prevGreenRatio = drag50.greenRatio
                var prevGreenRight = drag50.greenRightPx
                var prevGreenLeft = drag50.greenLeftPx
                for (frame in commitFrames) {
                    assertTrue(
                        "Attempt $attempt edge=$edge: green width snapped UP on ${frame.phase}! drag50=$drag50 frame=$frame",
                        frame.greenWidthPx <= drag50.greenWidthPx + 4,
                    )
                    assertTrue(
                        "Attempt $attempt edge=$edge: green area spiked UP on ${frame.phase}! prev=$prevGreenRatio frame=$frame",
                        frame.greenRatio <= prevGreenRatio + 0.03f,
                    )
                    if (frame.greenWidthPx > 0) {
                        if (edge == BackEventCompat.EDGE_RIGHT) {
                            assertTrue(
                                "Attempt $attempt edge=RIGHT: green moved RIGHT on ${frame.phase}! prevR=$prevGreenRight frame=$frame",
                                frame.greenRightPx <= prevGreenRight + 4,
                            )
                            prevGreenRight = minOf(prevGreenRight, frame.greenRightPx)
                        } else {
                            assertTrue(
                                "Attempt $attempt edge=LEFT: green moved LEFT on ${frame.phase}! prevL=$prevGreenLeft frame=$frame",
                                frame.greenLeftPx >= prevGreenLeft - 4,
                            )
                            prevGreenLeft = maxOf(prevGreenLeft, frame.greenLeftPx)
                        }
                    }
                    prevGreenRatio = minOf(prevGreenRatio, frame.greenRatio)
                }

                // 断言 3：退场彻底完成，恢复纯红页、0% 绿像素
                val finalFrame = commitFrames.last()
                assertTrue(
                    "Attempt $attempt edge=$edge: expected full red after commit finished: $finalFrame",
                    finalFrame.redRatio > 0.95f && finalFrame.greenRatio == 0f,
                )
            }
        }
    }

    /**
     * 三页（红 -> 绿 -> 蓝）普通 Push/Pop 像素级连续性回归：
     * 覆盖入场无白屏闪烁、Pop 首帧不瞬移漏底页、单调右滑退场且末帧不闪回 0% 蓝/绿页。
     */
    @Test
    fun pushAndPopPixelContinuityAcrossRedGreenBluePages() {
        composeRule.mainClock.autoAdvance = false
        val host = mountSolidNavHost()
        composeRule.mainClock.advanceTimeByFrame()

        // Push Red -> Green
        composeRule.runOnUiThread { host.push(SolidPage.Green) }
        composeRule.mainClock.advanceTimeBy(320L)
        composeRule.mainClock.advanceTimeByFrame()
        assertTrue(captureFrame("steady_green").greenRatio > 0.95f)

        // Push Green -> Blue：逐帧验证蓝页从右向左单调覆盖绿页
        composeRule.runOnUiThread { host.push(SolidPage.Blue) }
        val pushBlueFrames = mutableListOf<PixelFrame>()
        repeat(20) { step ->
            composeRule.mainClock.advanceTimeByFrame()
            pushBlueFrames += captureFrame("push_blue_$step")
            composeRule.mainClock.advanceTimeBy(16L)
        }
        assertTrue(
            "Expected blue to grow monotonically during push: $pushBlueFrames",
            pushBlueFrames.last().blueRatio > 0.95f && pushBlueFrames.first().greenRatio > 0.50f,
        )
        for (i in 1 until pushBlueFrames.size) {
            assertTrue(
                "Blue push regressed at frame $i: prev=${pushBlueFrames[i - 1]} curr=${pushBlueFrames[i]}",
                pushBlueFrames[i].blueRatio >= pushBlueFrames[i - 1].blueRatio - 0.03f,
            )
        }

        // Pop Blue -> Green：逐帧验证蓝页首帧不瞬移、单调向右滑出至完全消失、末帧绝不闪回 0% 蓝页
        composeRule.runOnUiThread { host.pop() }
        val popBlueFrames = mutableListOf<PixelFrame>()
        repeat(20) { step ->
            composeRule.mainClock.advanceTimeByFrame()
            popBlueFrames += captureFrame("pop_blue_$step")
            composeRule.mainClock.advanceTimeBy(16L)
        }
        assertTrue(
            "Pop first frame vanished abruptly: ${popBlueFrames.first()}",
            popBlueFrames.first().blueRatio > 0.50f,
        )
        for (i in 1 until popBlueFrames.size) {
            assertTrue(
                "Blue pop spiked back UP at frame $i! prev=${popBlueFrames[i - 1]} curr=${popBlueFrames[i]}",
                popBlueFrames[i].blueRatio <= popBlueFrames[i - 1].blueRatio + 0.03f,
            )
        }
        assertTrue("Expected steady green after popping blue: ${popBlueFrames.last()}", popBlueFrames.last().greenRatio > 0.95f)
    }

    /**
     * 预测性返回取消回归：拖拽到 0.45 露出红页后取消手势，绿页像素必须平滑单调恢复满屏且无闪烁。
     */
    @Test
    fun predictiveBackCancelRestoresFullGreenPixelsSmoothly() {
        composeRule.mainClock.autoAdvance = false
        val host = mountSolidNavHost()
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.runOnUiThread { host.push(SolidPage.Green) }
        composeRule.mainClock.advanceTimeBy(320L)
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.dispatchOnBackStarted(
                BackEventCompat(0f, 400f, 0f, BackEventCompat.EDGE_RIGHT),
            )
            composeRule.activity.onBackPressedDispatcher.dispatchOnBackProgressed(
                BackEventCompat(150f, 400f, 0.45f, BackEventCompat.EDGE_RIGHT),
            )
        }
        composeRule.mainClock.advanceTimeByFrame()
        val dragged = captureFrame("cancel_dragged")
        assertTrue("Expected red peek before cancel: $dragged", dragged.redRatio > 0.02f && dragged.greenRatio < 0.96f)

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.dispatchOnBackCancelled()
        }
        val cancelFrames = mutableListOf<PixelFrame>()
        repeat(16) { step ->
            composeRule.mainClock.advanceTimeByFrame()
            cancelFrames += captureFrame("cancel_$step")
            composeRule.mainClock.advanceTimeBy(16L)
        }
        for (i in 1 until cancelFrames.size) {
            assertTrue(
                "Green shrank during cancel rebound at frame $i: prev=${cancelFrames[i - 1]} curr=${cancelFrames[i]}",
                cancelFrames[i].greenRatio >= cancelFrames[i - 1].greenRatio - 0.03f,
            )
        }
        assertTrue("Expected full green after cancel: ${cancelFrames.last()}", cancelFrames.last().greenRatio > 0.95f)
    }

    /**
     * 专项锁定 `finishTransition` 末帧 0% 正常态闪回 Bug（绘制早于重组卸载的帧间窗口）：
     * 模拟退场动画结束并调用 `finishTransition` 将 `activeTransition` 置空后，离开的绿页 Box
     * 在下一帧重组卸载前仍留在树上并被重绘；真实 GPU 像素必须保持 0% 绿像素、>95% 红像素。
     */
    @Test
    fun finishedLeavingEntryNeverFlashesOpaqueGreenBeforeUnmount() {
        val red = NavBackStackEntry("r1", SolidPage.Red)
        val green = NavBackStackEntry("g1", SolidPage.Green)
        val motion = NavMotionState(
            initialStack = listOf(red),
            initialIsLargeLandscape = false,
            projectPanes = { stack, _ -> ProjectedPanes.SinglePane(stack.last(), stack.getOrNull(stack.lastIndex - 1)) },
        )
        motion.onStackChanged(listOf(red), listOf(red, green))
        motion.finishTransition(motion.activeTransition!!.id)
        motion.onSwipeEdge(BackEventCompat.EDGE_RIGHT)
        motion.updatePredictiveDrag(listOf(red, green), isLargeLandscape = false, progress = 0.50f)
        motion.onStackChanged(listOf(red, green), listOf(red))
        val popId = motion.activeTransition!!.id

        composeRule.setContent {
            Box(Modifier.fillMaxSize().testTag("nav_pixel_root").background(Color.Black)) {
                Box(Modifier.fillMaxSize().background(SolidPage.Red.color))
                // 刻意保留绿页在树上，精确复现 finishTransition 后、下一帧重组卸载前的绘制窗口
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val t = motion.computeTransformForEntry(green, size.width, size.height)
                            translationX = t.translationX
                            translationY = t.translationY
                            scaleX = t.scale
                            scaleY = t.scale
                            alpha = t.alpha
                        }.background(SolidPage.Green.color),
                )
            }
        }
        composeRule.waitForIdle()
        // finishTransition 前（p=0）：绿页处于松手缩小的半退状态，能看到绿像素
        val beforeFinish = captureFrame("before_finish")
        assertTrue("Expected visible shrunk green before finishTransition: $beforeFinish", beforeFinish.greenRatio > 0.50f)

        // 调用 finishTransition 置空 activeTransition（绿页 Box 仍在树上未被卸载）
        composeRule.runOnUiThread {
            motion.finishTransition(popId)
        }
        composeRule.waitForIdle()
        val afterFinish = captureFrame("after_finish_still_mounted")
        assertTrue(
            "Popped green page flashed visible after finishTransition before unmount! frame=$afterFinish",
            afterFinish.greenRatio == 0f && afterFinish.redRatio > 0.95f,
        )
    }
}
