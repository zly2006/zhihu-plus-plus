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

package com.github.zly2006.zhihu.ui.subscreens

import androidx.compose.runtime.Composable
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.rememberObservedSettings

const val PREF_FONT_SIZE = "contentFontSize"
const val PREF_LINE_HEIGHT = "contentLineHeight"
const val PREF_FAB_OPACITY = "fabOpacity"
const val DEFAULT_FAB_OPACITY = 100
const val PREF_FAB_SIZE = "fabSize"
const val DEFAULT_FAB_SIZE = 100
const val PREF_PAGE_TURN_PERCENT = "pageTurnPercent"
const val DEFAULT_PAGE_TURN_PERCENT = 90
const val PREF_SHOW_PAGE_TURN_FAB = "showPageTurnFab"
const val PREF_SHOW_PAGE_TURN_GUIDE = "showPageTurnGuide"
const val DEFAULT_SHOW_PAGE_TURN_GUIDE = false
const val PREF_SHOW_CONTENT_END_MARKER = "showContentEndMarker"
const val DEFAULT_SHOW_CONTENT_END_MARKER = false
const val PREF_PAGE_TURN_SWITCH_ANSWER = "pageTurnSwitchAnswer"
const val DEFAULT_PAGE_TURN_SWITCH_ANSWER = true

data class ReadingTextPreferences(
    val fontSizePercent: Int,
    val lineHeightPercent: Int,
    val blockSpacingPercent: Int,
)

private val textKeys = setOf(PREF_FONT_SIZE, PREF_LINE_HEIGHT)
private val documentKeys = textKeys + PREF_BLOCK_SPACING

@Composable
fun rememberReadingTextPreferences(includeBlockSpacing: Boolean = false): ReadingTextPreferences = rememberObservedSettings(
    settings = rememberSettingsStore(),
    keys = if (includeBlockSpacing) documentKeys else textKeys,
) {
    ReadingTextPreferences(
        fontSizePercent = getInt(PREF_FONT_SIZE, 100),
        lineHeightPercent = getInt(PREF_LINE_HEIGHT, 160),
        blockSpacingPercent = if (includeBlockSpacing) getInt(PREF_BLOCK_SPACING, 100) else 100,
    )
}.value
