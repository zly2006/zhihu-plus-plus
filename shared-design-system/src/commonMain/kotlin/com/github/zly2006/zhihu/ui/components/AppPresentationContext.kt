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

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/** 在实际弹层组合位置查询所属页面；独立控件树没有导航遮挡。 */
val LocalAppOverlayVisibility = staticCompositionLocalOf<@Composable () -> Boolean> { { true } }

/** 标题手势在当前栏位解析，设计层不持有页面、翻页设置或调度器。 */
val LocalAppTitleDoubleClickAction = staticCompositionLocalOf<@Composable () -> (() -> Unit)?> { { null } }

/** Scaffold 提供的内容遮挡范围；滚动与悬浮控件复用同一个布局值。 */
val LocalAppContentPadding = compositionLocalOf { PaddingValues() }

/** 由应用宿主提供测试语义等窗口级修饰；独立控件沿用 Compose 默认窗口。 */
val LocalAppWindowModifier = staticCompositionLocalOf<Modifier> { Modifier }

/** Material 面板的宿主窗口边界；Miuix 已自行提供窗口，不经过此插槽。 */
typealias AppSheetWindow = @Composable (onDismissRequest: () -> Unit, properties: ModalBottomSheetProperties, content: @Composable () -> Unit) -> Unit

val LocalAppSheetWindow = staticCompositionLocalOf<AppSheetWindow> { { _, _, content -> content() } }
