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

package com.github.zly2006.zhihu.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FloatSpringSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.PathEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.nav.runtime.NavChange
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavRole
import top.yukonga.miuix.kmp.nav.transition.NavSettle
import top.yukonga.miuix.kmp.nav.transition.NavSettlePhase
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavSwipeEdge
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitionScope
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

// Android 17 QPR2 (android-17.0.0_r2)：普通转场取 Animation.Activity，
// 预测返回取 WM Shell DefaultCrossActivityBackAnimation。AOSP 源码按 Apache-2.0 发布。
private const val WINDOW_TRANSITION_MILLIS = 450
private const val WINDOW_FADE_MILLIS = 83f
private const val CLOSING_SCALE = 0.85f
private const val ENTERING_START_SCALE = 0.95f
private val WindowSlide = 96.dp
private val BackPageCornerRadius = 24.dp
private val BackPageShape = RoundedCornerShape(BackPageCornerRadius)
private val BackGestureEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)
private val BackReleaseSpring = FloatSpringSpec(dampingRatio = 0.75f, stiffness = 200f)

// @interpolator/fast_out_extra_slow_in 和 Shell EMPHASIZED 是同一条路径。
// 不在类加载时创建 Path，离屏宿主到绘制前才注册图形实现。
private val WindowTravelEasing by lazy {
    PathEasing(
        Path().apply {
            moveTo(0f, 0f)
            cubicTo(0.05f, 0f, 0.133333f, 0.06f, 0.166666f, 0.4f)
            cubicTo(0.208333f, 0.82f, 0.25f, 1f, 1f, 1f)
        },
    )
}

private fun GraphicsLayerScope.applyActivityTransition(scope: NavTransitionScope) {
    val depth = scope.relativeDepth
    if (depth == 0f || depth > 1f) return
    val opening = scope.change != NavChange.Pop
    val behind = depth > 0f
    val progress = when {
        opening && behind -> depth
        opening -> 1f + depth
        behind -> 1f - depth
        else -> -depth
    }.coerceIn(0f, 1f)
    val travel = WindowTravelEasing.transform(progress)
    val distance = with(scope.density) { WindowSlide.toPx() }
    val direction = if (scope.layoutDirection == LayoutDirection.Rtl) -1f else 1f
    translationX = direction * distance * when {
        opening && behind -> -travel
        opening -> 1f - travel
        behind -> travel - 1f
        else -> travel
    }
    if (!behind) {
        val delay = if (opening) 50f else 35f
        val fade = ((WINDOW_TRANSITION_MILLIS * progress - delay) / WINDOW_FADE_MILLIS).coerceIn(0f, 1f)
        alpha = if (opening) fade else 1f - fade
    }
}

private fun NavSettle.backCommitFraction(): Float {
    // WM 的 ValueAnimator 默认先加减速，再分别驱动位移、淡出和遮罩。
    val time = (elapsedMillis / WINDOW_TRANSITION_MILLIS).coerceIn(0f, 1f)
    return ((1.0 - cos(PI * time)) * 0.5).toFloat()
}

/** 将 AOSP 普通与预测返回转场投影到当前导航栏位，不接管系统窗口。 */
internal val SystemStyleNavTransition: NavTransition = navGraphicsTransition(
    motion = NavMotion(
        programmatic = NavSettleSpec.Tween(WINDOW_TRANSITION_MILLIS, LinearEasing),
        commit = NavSettleSpec.Tween(WINDOW_TRANSITION_MILLIS, LinearEasing),
        cancel = NavSettleSpec.Spring(stiffness = 1500f, dampingRatio = 1f),
    ),
    scrim = { scope ->
        val settle = scope.settle
        when {
            scope.gesture == null -> 0f
            settle?.phase == NavSettlePhase.Commit -> 1f - settle.backCommitFraction()
            else -> 1f
        }
    },
) { scope ->
    val gesture = scope.gesture
    if (gesture == null) {
        applyActivityTransition(scope)
        return@navGraphicsTransition
    }
    val depth = scope.relativeDepth
    val commit = scope.settle?.takeIf { it.phase == NavSettlePhase.Commit }
    val outgoing = scope.role == NavRole.Outgoing
    if (depth > 1f || (outgoing && commit == null)) {
        alpha = 0f
        return@navGraphicsTransition
    }

    val closing = depth < 0f || outgoing || (commit == null && depth == 0f)
    val progress = commit?.let { gesture.progress } ?: if (closing) -depth else 1f - depth
    val follow = BackGestureEasing.transform(progress.coerceIn(0f, 1f))
    val closingScale = 1f - (1f - CLOSING_SCALE) * follow
    val width = scope.layoutSize.width.toFloat()
    val height = scope.layoutSize.height.toFloat()
    val margin = with(scope.density) { 8.dp.toPx() }
    val minOffset = with(scope.density) { WindowSlide.toPx() }
    val corner = with(scope.density) { BackPageCornerRadius.toPx() }
    val enteringScale = minOf(ENTERING_START_SCALE, 1f - 2f * corner / height.coerceAtLeast(2f * corner))
    val startScale = if (closing) closingScale else enteringScale * closingScale
    val x = when {
        !closing -> -maxOf(width * enteringScale * (1f - CLOSING_SCALE), minOffset)
        gesture.swipeEdge == NavSwipeEdge.Right -> 0f
        else -> (width * (1f - CLOSING_SCALE) * 0.5f - margin) * follow
    }
    val deltaY = gesture.touchY - gesture.initialTouchY
    val halfHeight = height * 0.5f
    val remainingY = if (halfHeight > 0f) 1f - (abs(deltaY) / halfHeight).coerceAtMost(1f) else 1f
    val y = (halfHeight * (1f - closingScale) - margin).coerceAtLeast(0f) *
        (1f - remainingY * remainingY) * if (deltaY < 0f) -1f else 1f

    val fraction = commit?.backCommitFraction() ?: 0f
    val travel = if (commit == null) 0f else WindowTravelEasing.transform(fraction)
    val bounce = if (commit != null && fraction < 1f) {
        // 导航只提供归一化松手速度，不是系统的逐帧速度样本。
        val edgeFactor = if (gesture.swipeEdge == NavSwipeEdge.Left || gesture.swipeEdge == NavSwipeEdge.Right) 2f else 1f
        val kick = commit.releaseVelocity * (1f - CLOSING_SCALE) * edgeFactor
        val velocity = -kick.coerceIn(if (follow < 0.1f) 1.2f else 0f, 10f)
        BackReleaseSpring.getValueFromNanos((commit.elapsedMillis * 1_000_000).toLong(), 1f, 1f, velocity).coerceAtMost(1f)
    } else {
        1f
    }
    scaleX = (startScale + (1f - startScale) * travel) * bounce
    scaleY = scaleX
    translationX = if (closing) x + (minOffset + width * (1f - closingScale) * 0.5f) * travel else x * (1f - travel)
    translationY = y * (1f - travel)
    alpha = if (closing) (1f - 5f * fraction).coerceAtLeast(0f) else 1f
    shape = BackPageShape
    clip = fraction < 1f && (commit != null || !closing || follow > 0f)
}
