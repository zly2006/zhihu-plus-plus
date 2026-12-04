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

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

const val DEFAULT_BACKGROUND_COLOR_LIGHT = 0xFFFFFFFF.toInt()
const val DEFAULT_BACKGROUND_COLOR_DARK = 0xFF121212.toInt()

data class ThemeSnapshot(
    val useDynamicColor: Boolean = true,
    val customColor: Int = 0xFF2196F3.toInt(),
    val backgroundColorLight: Int = DEFAULT_BACKGROUND_COLOR_LIGHT,
    val backgroundColorDark: Int = DEFAULT_BACKGROUND_COLOR_DARK,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeStyle: ThemeStyle = ThemeStyle.Default,
    val paletteStyle: ThemePaletteStyle = ThemePaletteStyle.Default,
    val colorSpec: ThemeColorSpec = ThemeColorSpec.Default,
    val amoledTheme: Boolean = false,
    val miuixStyle: MiuixStyle = MiuixStyle.Default,
) {
    fun resolve(
        systemDark: Boolean,
        styleOverride: ThemeStyle? = null,
        dynamicThemeSeedColor: Color? = null,
    ): AppTheme = AppTheme(
        snapshot = this,
        dynamicThemeSeedColor = dynamicThemeSeedColor,
        isDarkTheme = when (themeMode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> systemDark
        },
        style = styleOverride ?: themeStyle,
    )
}

/** 当前根的只读偏好及解析结果；不回写设置，也不缓存上次组合的系统暗色。 */
data class AppTheme(
    val snapshot: ThemeSnapshot,
    val isDarkTheme: Boolean,
    val style: ThemeStyle,
    /** 当前根观察到的系统强调色，用作本应用调色板种子；null 表示无可用色源，不改写用户偏好。 */
    val dynamicThemeSeedColor: Color? = null,
) {
    val customColor: Color get() = Color(snapshot.customColor)
    val backgroundColor: Color
        get() = Color((if (isDarkTheme) snapshot.backgroundColorDark else snapshot.backgroundColorLight) or 0xFF000000.toInt())
}

val LocalAppTheme = staticCompositionLocalOf<AppTheme> { error("ZhihuTheme is not provided") }

/** 调试换肤只覆盖所在主题根；null 恢复持久偏好。 */
val LocalAppThemeOverride = staticCompositionLocalOf<(ThemeStyle?) -> Unit> { error("ZhihuTheme is not provided") }
