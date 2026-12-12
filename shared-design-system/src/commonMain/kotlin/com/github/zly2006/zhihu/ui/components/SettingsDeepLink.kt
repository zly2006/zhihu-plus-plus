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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.delay

/** 本次进入的目标由已布局的设置行领取；行移除或页面被覆盖都不重新发起定位。 */
class SettingsDeepLink(
    private val pendingKey: MutableState<String>,
    private val titleBar: AppPageTitleBarScrollState,
) {
    val highlightedKey = pendingKey.value

    /** 程序化滚动不经过 nestedScroll，须在定位前收起顶栏。 */
    internal fun consume(): Boolean {
        if (pendingKey.value.isEmpty()) return false
        pendingKey.value = ""
        titleBar.collapse()
        return true
    }
}

val LocalSettingsDeepLink = staticCompositionLocalOf<SettingsDeepLink?> { null }

/** 注册深链定位并绘制短暂高亮；无骨架宿主时自行滚动到目标。 */
@Composable
fun Modifier.highlightSetting(
    settingKey: String?,
    highlightedKey: String,
    onPositioned: ((Int) -> Unit)? = null,
    bringIntoViewRequester: BringIntoViewRequester? = null,
    shape: Shape = RectangleShape,
    color: Color? = null,
): Modifier {
    val deepLink = LocalSettingsDeepLink.current?.takeIf { highlightedKey.isEmpty() || highlightedKey == it.highlightedKey }
    val targetKey = highlightedKey.ifEmpty { deepLink?.highlightedKey.orEmpty() }
    var modifier = this
    if (onPositioned != null) {
        modifier = modifier.onGloballyPositioned { coords -> onPositioned(coords.positionInRoot().y.toInt()) }
    }
    if (targetKey.isEmpty() || settingKey != targetKey) {
        return if (bringIntoViewRequester != null) modifier.bringIntoViewRequester(bringIntoViewRequester) else modifier
    }

    val requester = bringIntoViewRequester ?: remember { BringIntoViewRequester() }
    var placed by remember { mutableStateOf(false) }
    val highlightAlpha = remember(targetKey, deepLink) { Animatable(0f) }
    val highlightColor = color ?: MaterialTheme.colorScheme.primaryContainer
    val ready = placed
    LaunchedEffect(ready, targetKey, deepLink) {
        if (!ready || deepLink?.consume() == false) return@LaunchedEffect
        // 收起顶栏后的实际布局才是定位依据，不能沿用展开时的行坐标。
        withFrameNanos { }
        requester.bringIntoView()
        repeat(2) {
            highlightAlpha.animateTo(0.4f, tween(200, easing = LinearEasing))
            highlightAlpha.animateTo(0.1f, tween(200, easing = LinearEasing))
        }
        highlightAlpha.animateTo(0.4f, tween(200))
        delay(2000)
        highlightAlpha.animateTo(0f, tween(1000, easing = FastOutSlowInEasing))
    }

    return modifier.bringIntoViewRequester(requester).onGloballyPositioned { placed = true }.drawWithContent {
        drawContent()
        if (highlightAlpha.value > 0f) {
            drawOutline(
                outline = shape.createOutline(size, layoutDirection, this),
                color = highlightColor.copy(alpha = highlightAlpha.value),
            )
        }
    }
}
