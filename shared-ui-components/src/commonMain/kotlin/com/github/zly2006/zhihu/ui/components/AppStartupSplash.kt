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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.theme.currentSystemInDarkTheme
import org.jetbrains.compose.resources.painterResource
import zhihu.uicomponents.generated.resources.Res
import zhihu.uicomponents.generated.resources.splash_accent
import zhihu.uicomponents.generated.resources.splash_cat
import kotlin.math.PI
import kotlin.math.cos

const val APP_STARTUP_SPLASH_TAG = "app_startup_splash"

/** 与 Android 的 splash_launch 矢量共用时间轴和 accelerate_decelerate 曲线。 */
private val StartupMarkMotion = tween<Float>(840, easing = Easing { ((1.0 - cos(PI * it)) / 2.0).toFloat() })
private val StartupMarkSize = 288.dp
private val StartupViewportUnit = StartupMarkSize * (0.85f / 648f)

@Composable
fun AppStartupSplash(enabled: Boolean = true, content: @Composable () -> Unit) {
    var finished by rememberSaveable { mutableStateOf(false) }
    if (!enabled || finished) {
        content()
        return
    }
    val motion = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (coroutineContext[MotionDurationScale]?.scaleFactor != 0f) {
            motion.animateTo(1f, StartupMarkMotion)
        }
        finished = true
    }
    val background = if (currentSystemInDarkTheme()) Color(0xFF121212) else Color(0xFFFAFAFA)
    Box(
        Modifier
            .fillMaxSize()
            .background(background)
            .testTag(APP_STARTUP_SPLASH_TAG)
            .semantics { paneTitle = WidgetsStrings.startupScreen }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(StartupMarkSize)) {
            Image(
                painterResource(Res.drawable.splash_cat),
                contentDescription = null,
                modifier = Modifier.matchParentSize().graphicsLayer {
                    val remaining = 1f - motion.value
                    transformOrigin = TransformOrigin(0.5f, 371.6f / 648f)
                    scaleX = 1f - 0.10f * remaining
                    scaleY = scaleX
                    translationY = StartupViewportUnit.toPx() * (24f * remaining)
                },
            )
            Image(
                painterResource(Res.drawable.splash_accent),
                contentDescription = null,
                modifier = Modifier.matchParentSize().graphicsLayer {
                    val remaining = 1f - motion.value
                    transformOrigin = TransformOrigin(239f / 648f, 239f / 648f)
                    scaleX = 1f - 0.60f * remaining
                    scaleY = scaleX
                    translationX = StartupViewportUnit.toPx() * (76f * remaining)
                    translationY = StartupViewportUnit.toPx() * (52f * remaining)
                },
            )
        }
    }
}
