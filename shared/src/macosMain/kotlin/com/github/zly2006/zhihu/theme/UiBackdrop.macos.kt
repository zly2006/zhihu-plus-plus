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

package com.github.zly2006.zhihu.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSProcessInfo

@OptIn(ExperimentalForeignApi::class)
actual val isLiquidGlassSupported: Boolean
    get() = NSProcessInfo.processInfo.operatingSystemVersion.useContents {
        majorVersion >= 26L
    }

/**
 * macOS 26+ (Tahoe) Liquid Glass 背景契约（零 Metal 着色器）：
 * 独立交互控件与浮空侧边栏由原生 `NSGlassEffectView` / `NSSwitch` / `NSSlider` / `NSSegmentedControl` / `NSPopUpButton` 渲染；
 * 其余 Compose 槽位保持干净无硬描边的半透明填充，与 iOS 26 保持统一视觉语言。
 */
@Composable
internal actual fun rememberLiquidGlassBackdrop(): UiBackdrop {
    val tokens = liquidGlassSemanticTokens()
    return remember(tokens) {
        object : UiBackdrop {
            override val isActive: Boolean = true
            override val source: Modifier = Modifier

            @Composable
            override fun chromeSurface(
                shape: Shape,
                tint: Color,
                floating: Boolean,
            ): Modifier {
                val resolvedTint = if (tint != Color.Unspecified) {
                    tint
                } else {
                    tokens.contentSurface.copy(alpha = if (floating) 0.88f else 0.72f)
                }
                return Modifier.background(resolvedTint, shape)
            }
        }
    }
}
