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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.theme.LocalAppTheme
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

/** 原生 WebView 宿主可关闭内容采样，避免在同一帧离屏重绘。 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun AppScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    containerColor: Color = Color.Unspecified,
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    sampleContent: Boolean = true,
    content: @Composable (PaddingValues) -> Unit,
) {
    val surface = when {
        containerColor != Color.Unspecified -> containerColor
        settingSkinIsMiuix() -> LocalAppSkinTokens.current.surface
        else -> MaterialTheme.colorScheme.background
    }
    val backdrop = if (sampleContent && LocalAppGlassEnabled.current && appGlassRenderingSupported()) {
        if (surface.alpha == 1f) {
            rememberLayerBackdrop(backgroundColor = surface)
        } else {
            val backdropSurface = if (surface.alpha == 0f) MaterialTheme.colorScheme.background else surface.copy(alpha = 1f)
            // 采样仍需要不透明底色，但不能盖住透明窗口后面的页面。
            rememberLayerBackdrop(onDrawUnderlay = { drawRect(backdropSurface) })
        }
    } else {
        null
    }
    val menuLayer = if (LocalAppMenuLayer.current == AppMenuLayer.Root) AppMenuLayer.Root else AppMenuLayer.WindowScaffold
    CompositionLocalProvider(LocalAppMenuLayer provides menuLayer, LocalAppBackdrop provides backdrop, LocalAppPopupBackdrop provides backdrop) {
        AppScaffoldSkinHost(
            modifier = modifier,
            topBar = topBar,
            bottomBar = bottomBar,
            floatingActionButton = floatingActionButton,
            snackbarHost = snackbarHost,
            containerColor = surface,
            contentWindowInsets = contentWindowInsets,
            content = { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (backdrop == null) Modifier else Modifier.layerBackdrop(backdrop)),
                ) {
                    // 正文里的控件不能读取正在录制自身的图层。
                    CompositionLocalProvider(
                        LocalAppBackdrop provides null,
                        LocalAppPopupBackdrop provides backdrop,
                        LocalAppContentPadding provides padding,
                    ) {
                        content(padding)
                    }
                }
            },
        )
    }
}

/** 分组页底色；纯黑模式与 [appGroupedCardColor] 保持明度层级。 */
@Composable
fun appGroupedPageBackground(): Color {
    val dark = LocalAppTheme.current.isDarkTheme
    return when {
        settingSkinIsMiuix() -> LocalAppSkinTokens.current.surface
        dark && LocalAppTheme.current.snapshot.amoledTheme -> MaterialTheme.colorScheme.background
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun appGroupedCardColor(): Color = if (!settingSkinIsMiuix() && LocalAppTheme.current.isDarkTheme && LocalAppTheme.current.snapshot.amoledTheme) {
    MaterialTheme.colorScheme.surfaceContainerHighest
} else {
    ListItemDefaults.segmentedColors().containerColor
}

/** 纯黑底上近黑的控件填色和常规分隔线都偏暗，沿用皮肤前景色描出边界。 */
@Composable
internal fun amoledControlBorder(enabled: Boolean = true): BorderStroke? {
    val theme = LocalAppTheme.current
    if (!enabled || !theme.isDarkTheme || !theme.snapshot.amoledTheme) return null
    val skin = LocalAppSkinTokens.current
    return BorderStroke(AppDimens.Hairline, skin.onSurface.copy(alpha = 0.42f).compositeOver(skin.surfaceContainerHigh))
}

@Composable
internal fun Modifier.amoledControlOutline(shape: Shape, enabled: Boolean = true): Modifier {
    val stroke = amoledControlBorder(enabled) ?: return this
    return border(stroke, shape)
}

/** 顶栏和同级普通动作共用各皮肤的前景色，不用于禁用或强调状态。 */
@Composable
fun appPageActionColor(): Color {
    val skin = LocalAppSkinTokens.current
    return if (settingSkinIsMiuix()) skin.onSurface else skin.onSurfaceVariantActions
}

@Composable
fun AppBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    contentDescription: String = WidgetsStrings.goBack,
    colors: IconButtonColors? = null,
) {
    val image = icon ?: Icons.AutoMirrored.Filled.ArrowBack
    Box(modifier.size(AppDimens.TouchTarget), contentAlignment = Alignment.Center) {
        val buttonModifier = Modifier.size(AppDimens.IconButtonMinSize)
        if (settingSkinIsMiuix() && colors == null) {
            MiuixBackButton(onClick, buttonModifier, image, contentDescription)
        } else {
            AppIconButton(
                onClick = onClick,
                modifier = buttonModifier,
                colors = colors ?: IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                        .copy(alpha = 0.5f)
                        .compositeOver(MaterialTheme.colorScheme.surface),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                AppIcon(imageVector = image, contentDescription = contentDescription)
            }
        }
    }
}
