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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.github.zly2006.zhihu.theme.AppThemeContent
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.theme.LocalAppTheme
import com.github.zly2006.zhihu.theme.ThemeMode
import com.github.zly2006.zhihu.theme.ThemeStyle
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

@Composable
fun ImagePreviewTheme(content: @Composable () -> Unit) {
    val theme = LocalAppTheme.current
    AppThemeContent(
        theme = if (theme.style == ThemeStyle.MIUIX) {
            theme.copy(snapshot = theme.snapshot.copy(themeMode = ThemeMode.DARK), isDarkTheme = true)
        } else {
            theme
        },
    ) {
        val backdrop = if (useMiuixGlassStyle()) {
            rememberLayerBackdrop {
                drawRect(Color.Black)
                drawContent()
            }
        } else {
            null
        }
        CompositionLocalProvider(LocalAppBackdrop provides backdrop, content = content)
    }
}

@Composable
fun ImagePreviewToolbar(
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    // 预览可铺满整屏（含刘海与主屏指示条区域），按钮仍留在安全区内。
    val safeModifier = modifier.windowInsetsPadding(WindowInsets.safeDrawing)
    if (settingSkinIsMiuix()) {
        AppFloatingToolbar(modifier = safeModifier.padding(AppDimens.Space12)) {
            /** 材质由整组容器绘制，内部按钮只提供点击反馈。 */
            CompositionLocalProvider(LocalAppGlassEnabled provides false) { content() }
        }
    } else {
        Row(
            modifier = safeModifier.background(Color.Black.copy(alpha = 0.6f)),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
fun ImagePreviewIconButton(
    imageVector: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val isMiuix = settingSkinIsMiuix()
    val colors = if (isMiuix) {
        IconButtonDefaults.iconButtonColors(
            contentColor = LocalContentColor.current,
            disabledContentColor = LocalAppSkinTokens.current.disabledOnSurface,
        )
    } else {
        IconButtonDefaults.iconButtonColors()
    }
    AppIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = if (isMiuix) Modifier.size(AppDimens.TouchTarget) else Modifier,
        colors = colors,
    ) {
        AppIcon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = if (isMiuix) LocalContentColor.current else Color.White,
        )
    }
}
