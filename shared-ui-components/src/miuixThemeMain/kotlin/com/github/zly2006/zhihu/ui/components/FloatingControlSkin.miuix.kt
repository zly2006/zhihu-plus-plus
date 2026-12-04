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

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Surface as MiuixSurface

@Composable
internal actual fun MiuixPageTurnSurface(
    modifier: Modifier,
    opacityFraction: Float,
    content: @Composable () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val foreground = colors.onSurfaceContainer.copy(alpha = opacityFraction)
    MiuixSurface(
        modifier = modifier,
        shape = CircleShape,
        color = colors.surfaceContainer.copy(alpha = opacityFraction),
        contentColor = foreground,
        shadowElevation = AppDimens.ElevationNone,
    ) {
        CompositionLocalProvider(LocalContentColor provides foreground, content = content)
    }
}

@Composable
internal actual fun MiuixDraggableRefreshButton(
    onClick: () -> Unit,
    modifier: Modifier,
    opacityFraction: Float,
    compact: Boolean,
    shape: Shape?,
    content: @Composable () -> Unit,
) {
    top.yukonga.miuix.kmp.basic.FloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        shape = shape ?: if (compact) RoundedCornerShape(16.dp) else androidx.compose.foundation.shape.CircleShape,
        containerColor = MiuixTheme.colorScheme.primary.copy(alpha = opacityFraction),
        minWidth = if (compact) 48.dp else top.yukonga.miuix.kmp.basic.FloatingActionButtonDefaults.MinWidth,
        minHeight = if (compact) 48.dp else top.yukonga.miuix.kmp.basic.FloatingActionButtonDefaults.MinHeight,
    ) {
        val foreground = MiuixTheme.colorScheme.onPrimary.copy(alpha = opacityFraction)
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides foreground,
            top.yukonga.miuix.kmp.theme.LocalContentColor provides foreground,
        ) {
            content()
        }
    }
}
