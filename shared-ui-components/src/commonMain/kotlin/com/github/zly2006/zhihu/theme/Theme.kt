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

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.components.LocalAppOverlayVisibility
import com.github.zly2006.zhihu.ui.components.LocalAppSheetWindow
import com.github.zly2006.zhihu.ui.components.LocalAppTitleDoubleClickAction
import com.github.zly2006.zhihu.ui.components.LocalAppWindowModifier
import com.github.zly2006.zhihu.ui.components.MacosModalBottomSheetDialog
import com.github.zly2006.zhihu.ui.components.rememberNavEntryOnTop
import com.github.zly2006.zhihu.ui.components.rememberPageTurnToStart
import com.github.zly2006.zhihu.ui.platform.exportTestTagsForUiAutomation

/** 固定换肤组合根；显式快照用于独立渲染，生产根观察自己的持久设置。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZhihuTheme(
    snapshot: ThemeSnapshot? = null,
    settings: SettingsStore? = if (snapshot == null) rememberSettingsStore() else null,
    content: @Composable () -> Unit,
) = AppLanguageHost(settings) {
    val preferences = snapshot ?: rememberThemeSnapshot(requireNotNull(settings)).value
    var styleOverride by remember(preferences) { mutableStateOf<ThemeStyle?>(null) }
    val theme = preferences.resolve(currentSystemInDarkTheme(), styleOverride, platformDynamicThemeSeedColor())
    PlatformSystemBarEffect(theme.isDarkTheme)
    CompositionLocalProvider(
        LocalAppThemeOverride provides { styleOverride = it },
        LocalAppOverlayVisibility provides { rememberNavEntryOnTop() },
        LocalAppTitleDoubleClickAction provides { rememberPageTurnToStart() },
        LocalAppWindowModifier provides Modifier.exportTestTagsForUiAutomation(),
        LocalAppSheetWindow provides { onDismissRequest, properties, sheet ->
            if (platformName == "macOS") {
                MacosModalBottomSheetDialog(onDismissRequest, properties, sheet)
            } else {
                sheet()
            }
        },
    ) {
        AppThemeContent(theme, content)
    }
}

@Composable
expect fun currentSystemInDarkTheme(): Boolean

/** 仅主题根订阅公开系统色源；返回强调色而非原始壁纸种子，无可用色源时返回 null。 */
@Composable
expect fun platformDynamicThemeSeedColor(): Color?

@Composable
expect fun PlatformSystemBarEffect(darkTheme: Boolean)
