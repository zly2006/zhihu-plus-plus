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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.platform.SettingsStore

private const val THEME_MODE_PREFERENCE_KEY = "themeMode"
private const val USE_DYNAMIC_COLOR_PREFERENCE_KEY = "useDynamicColor"
private const val CUSTOM_THEME_COLOR_PREFERENCE_KEY = "customThemeColor"
private const val BACKGROUND_COLOR_LIGHT_PREFERENCE_KEY = "backgroundColorLight"
private const val BACKGROUND_COLOR_DARK_PREFERENCE_KEY = "backgroundColorDark"
private val themePreferenceKeys = setOf(
    THEME_MODE_PREFERENCE_KEY,
    USE_DYNAMIC_COLOR_PREFERENCE_KEY,
    CUSTOM_THEME_COLOR_PREFERENCE_KEY,
    BACKGROUND_COLOR_LIGHT_PREFERENCE_KEY,
    BACKGROUND_COLOR_DARK_PREFERENCE_KEY,
    THEME_STYLE_PREFERENCE_KEY,
    THEME_PALETTE_STYLE_PREFERENCE_KEY,
    THEME_COLOR_SPEC_PREFERENCE_KEY,
    AMOLED_THEME_PREFERENCE_KEY,
    MIUIX_STYLE_PREFERENCE_KEY,
)

fun readThemeSnapshot(settings: SettingsStore): ThemeSnapshot = settings.readBatch {
    val mode = getStringOrNull(THEME_MODE_PREFERENCE_KEY)
    ThemeSnapshot(
        useDynamicColor = getBoolean(USE_DYNAMIC_COLOR_PREFERENCE_KEY, true),
        customColor = getInt(CUSTOM_THEME_COLOR_PREFERENCE_KEY, 0xFF2196F3.toInt()),
        backgroundColorLight = getInt(BACKGROUND_COLOR_LIGHT_PREFERENCE_KEY, DEFAULT_BACKGROUND_COLOR_LIGHT),
        backgroundColorDark = getInt(BACKGROUND_COLOR_DARK_PREFERENCE_KEY, DEFAULT_BACKGROUND_COLOR_DARK),
        themeMode = ThemeMode.entries.firstOrNull { it.name == mode } ?: ThemeMode.SYSTEM,
        themeStyle = ThemeStyle.fromName(getStringOrNull(THEME_STYLE_PREFERENCE_KEY)),
        paletteStyle = ThemePaletteStyle.fromName(getStringOrNull(THEME_PALETTE_STYLE_PREFERENCE_KEY)),
        colorSpec = ThemeColorSpec.fromName(getStringOrNull(THEME_COLOR_SPEC_PREFERENCE_KEY)),
        amoledTheme = getBoolean(AMOLED_THEME_PREFERENCE_KEY, false),
        miuixStyle = MiuixStyle.fromName(getStringOrNull(MIUIX_STYLE_PREFERENCE_KEY)),
    )
}

/** 每个主题根观察自己的设置；注册后立即重读，覆盖首次组合期间的变动。 */
@Composable
fun rememberThemeSnapshot(settings: SettingsStore): State<ThemeSnapshot> {
    val snapshot = remember(settings) { mutableStateOf(readThemeSnapshot(settings)) }
    DisposableEffect(settings) {
        val subscription = settings.observeKeyChanges { key ->
            if (key in themePreferenceKeys) snapshot.value = readThemeSnapshot(settings)
        }
        snapshot.value = readThemeSnapshot(settings)
        onDispose(subscription::close)
    }
    return snapshot
}

fun resetPaletteAndBackground(settings: SettingsStore) {
    settings.remove(THEME_PALETTE_STYLE_PREFERENCE_KEY)
    settings.remove(THEME_COLOR_SPEC_PREFERENCE_KEY)
    settings.remove(BACKGROUND_COLOR_LIGHT_PREFERENCE_KEY)
    settings.remove(BACKGROUND_COLOR_DARK_PREFERENCE_KEY)
}

const val THEME_STYLE_PREFERENCE_KEY: String = "uiThemeStyle"
const val MIUIX_STYLE_PREFERENCE_KEY: String = "miuixStyle"
const val THEME_PALETTE_STYLE_PREFERENCE_KEY: String = "themePaletteStyle"
const val THEME_COLOR_SPEC_PREFERENCE_KEY: String = "themeColorSpec"
const val AMOLED_THEME_PREFERENCE_KEY: String = "amoledTheme"
const val NEW_UI_NOTICE_PREFERENCE_KEY: String = "newUiNoticeShown"
