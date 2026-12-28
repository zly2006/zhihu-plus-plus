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
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.Foundation.NSProcessInfo

@OptIn(ExperimentalForeignApi::class)
actual val isLiquidGlassSupported: Boolean
    get() = NSProcessInfo.processInfo.operatingSystemVersion.useContents {
        majorVersion >= 26L
    }

/**
 * iOS 26+ Liquid Glass 背景契约（零 Metal 着色器）：
 * - 独立交互控件与浮空工具条由系统 `UIVisualEffectView(UIGlassEffect)` / `UISwitch` / `UISlider` / `UITabBar` 直接渲染；
 * - 通用 Compose `Modifier.chromeSurface` 槽位在无法包裹子 `UIViewController` 时提供轻量半透明玻璃底色与高光描边，避免层级冲突。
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
                val resolvedTint = if (tint != Color.Unspecified) tint else tokens.chromeTint
                val rim = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (floating) 0.55f else 0.3f)
                return Modifier
                    .background(resolvedTint, shape)
                    .border(0.75.dp, rim, shape)
            }
        }
    }
}
