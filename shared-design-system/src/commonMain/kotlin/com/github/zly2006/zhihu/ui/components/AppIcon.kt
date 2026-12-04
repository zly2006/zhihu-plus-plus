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

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/** 仅替换已确认的同义图标，品牌与业务图标保留原图。 */
@Composable
fun appIconVector(image: ImageVector): ImageVector =
    if (settingSkinIsMiuix()) miuixAppIconVector(image) else image

@Composable
fun AppIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Icon(
        imageVector = appIconVector(imageVector),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}

@Composable
fun AppVerticalChevron(up: Boolean, contentDescription: String?, tint: Color = LocalContentColor.current) {
    if (settingSkinIsMiuix()) {
        // Miuix 的 Expand 图标表示全屏；旋转方向抵消 RTL 镜像，保持纵向箭头语义。
        val rotation = (if (up) -90f else 90f) * (if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f)
        AppIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription, Modifier.rotate(rotation), tint)
    } else {
        AppIcon(if (up) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription, Modifier.size(AppDimens.IconSizeMedium), tint)
    }
}

@Composable
internal expect fun miuixAppIconVector(image: ImageVector): ImageVector
