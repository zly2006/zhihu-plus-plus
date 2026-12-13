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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarArrangement
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.theme.LocalAppTheme

/** 导航项只携带展示与当前动作，目的地映射由调用方决定。 */
class BottomBarItem(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/** 紧凑固定底部操作栏，贴底且不遮挡正文阅读空间。 */
@Composable
fun AppBottomActionBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    if (settingSkinIsMiuix()) {
        MiuixBottomActionBar(modifier = modifier, content = content)
    } else {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .appGlassBlur(
                    shape = RectangleShape,
                    tint = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.30f),
                ),
            color = appGlassContainerColor(MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(Modifier.fillMaxWidth()) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                        .heightIn(min = 52.dp)
                        .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space4),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

@Composable
fun AppBottomBar(
    items: List<BottomBarItem>,
    modifier: Modifier = Modifier,
    floating: Boolean = false,
    bottomPadding: Dp = 0.dp,
    floatingStyle: String = "default",
) {
    if (items.isEmpty()) return
    val isMiuix = settingSkinIsMiuix()
    val navigation: @Composable (Modifier) -> Unit = { barModifier ->
        if (isMiuix) {
            MiuixBottomBar(items = items, modifier = barModifier, floating = floating)
        } else {
            MaterialBottomBar(items, barModifier, floating)
        }
    }
    if (floating) {
        val shape = RoundedCornerShape(50)
        val surface = if (isMiuix) LocalAppSkinTokens.current.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHigh
        val outline = if (isMiuix) LocalAppSkinTokens.current.outline else MaterialTheme.colorScheme.outlineVariant
        Box(
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(bottom = bottomPadding + 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                val horizontalPadding = if (useMiuixHyperOS4Style()) AppDimens.Space12 else AppDimens.Space4
                val width = minOf(76.dp * items.size + horizontalPadding * 2, maxWidth)
                if (floatingStyle == "apple") {
                    AppleBottomBar(items, Modifier.align(Alignment.Center).width(width))
                } else {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .width(width)
                            .appFloatingGlassSurface(
                                shape = shape,
                                fallbackContainer = surface,
                                tint = surface.copy(alpha = 0.35f),
                                borderColor = outline.copy(alpha = 0.2f),
                                isDark = LocalAppTheme.current.isDarkTheme,
                            ).clip(shape),
                    ) {
                        navigation(Modifier)
                    }
                }
            }
        }
    } else {
        navigation(modifier)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MaterialBottomBar(items: List<BottomBarItem>, modifier: Modifier, floating: Boolean) {
    val container = if (floating) Color.Transparent else ShortNavigationBarDefaults.containerColor
    val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    BottomBarDragStrip(items, if (floating) modifier else modifier.background(container).windowInsetsPadding(insets)) { _, preview ->
        ShortNavigationBar(
            modifier = Modifier.wrapContentWidth(),
            containerColor = container,
            arrangement = ShortNavigationBarArrangement.EqualWeight,
            windowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            val colors = ShortNavigationBarItemDefaults.colors()
            items.forEachIndexed { index, item ->
                key(item.testTag) {
                    val weight = preview?.tabWeight(index)
                    ShortNavigationBarItem(
                        selected = weight?.let { it > 0f } ?: item.selected,
                        onClick = item.onClick,
                        label = { Text(item.label) },
                        icon = { AppIcon(item.icon, contentDescription = null) },
                        modifier = Modifier.bottomBarTab(item),
                        colors = if (weight == null) {
                            colors
                        } else {
                            colors.copy(
                                selectedIconColor = lerp(colors.unselectedIconColor, colors.selectedIconColor, weight),
                                selectedTextColorTopIconPosition = lerp(colors.unselectedTextColor, colors.selectedTextColorTopIconPosition, weight),
                                selectedIndicatorColor = colors.selectedIndicatorColor.copy(alpha = colors.selectedIndicatorColor.alpha * weight),
                            )
                        },
                    )
                }
            }
        }
    }
}
