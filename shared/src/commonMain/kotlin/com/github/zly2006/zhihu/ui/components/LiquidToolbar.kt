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

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens

/**
 * 浮空玻璃工具条（仅用于 AppScaffold 的操作槽，采样不含操作层自身的正文）。
 * Android 走 `UiBackdrop` 折射层，iOS 26+ 走系统原生 `UIVisualEffectView(UIGlassEffect)`。
 */
@Composable
fun LiquidToolbar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val tokens = liquidGlassSemanticTokens()
    val shape = RoundedCornerShape(tokens.floatingCornerRadius)
    LiquidGlassSurface(
        shape = shape,
        tint = tokens.chromeTint,
        interactive = false,
        floating = true,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = tokens.floatingControlMinHeight)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}
