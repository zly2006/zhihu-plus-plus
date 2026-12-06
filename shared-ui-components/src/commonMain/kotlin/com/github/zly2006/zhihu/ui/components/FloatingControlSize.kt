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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.rememberObservedSetting
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_FAB_SIZE
import com.github.zly2006.zhihu.ui.subscreens.PREF_FAB_SIZE

@Composable
fun rememberFloatingControlScale(): Float {
    val settings = rememberSettingsStore()
    val scale by rememberObservedSetting(settings, PREF_FAB_SIZE) {
        getInt(PREF_FAB_SIZE, DEFAULT_FAB_SIZE).coerceIn(70, 150) / 100f
    }
    return scale
}

fun floatingControlTouchSize(scale: Float): Dp = (AppDimens.TouchTarget * scale).coerceAtLeast(AppDimens.TouchTarget)

/** 单个操作按原生尺寸缩放；拖动坐标与最小热区保留宿主密度，多操作浮控逐个应用以免热区重叠。 */
@Composable
fun ScaledFloatingControl(
    modifier: Modifier = Modifier,
    scale: Float = rememberFloatingControlScale(),
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current
    val scaledDensity = remember(density, scale) { Density(density.density * scale, density.fontScale) }
    val scaledViewConfiguration = remember(viewConfiguration, scale) {
        object : ViewConfiguration by viewConfiguration {
            override val minimumTouchTargetSize = DpSize(
                viewConfiguration.minimumTouchTargetSize.width.coerceAtLeast(AppDimens.TouchTarget) / scale,
                viewConfiguration.minimumTouchTargetSize.height.coerceAtLeast(AppDimens.TouchTarget) / scale,
            )
        }
    }
    Box(
        modifier = modifier.sizeIn(
            minWidth = viewConfiguration.minimumTouchTargetSize.width.coerceAtLeast(AppDimens.TouchTarget),
            minHeight = viewConfiguration.minimumTouchTargetSize.height.coerceAtLeast(AppDimens.TouchTarget),
        ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalDensity provides scaledDensity,
            LocalViewConfiguration provides scaledViewConfiguration,
            content = content,
        )
    }
}
