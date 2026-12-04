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

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.markdown.CUSTOM_MATH_FONTS_KEY
import com.github.zly2006.zhihu.markdown.ImportedMathFont
import com.github.zly2006.zhihu.markdown.MAX_MATH_FONT_BYTES
import com.github.zly2006.zhihu.markdown.SELECTED_MATH_FONT_KEY
import com.github.zly2006.zhihu.markdown.deleteMathFont
import com.github.zly2006.zhihu.markdown.importMathFont
import com.github.zly2006.zhihu.markdown.importedMathFonts
import com.github.zly2006.zhihu.markdown.selectMathFont
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberFileImporter
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemSelect
import com.github.zly2006.zhihu.ui.rememberObservedSetting
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun MathFontSettings(settings: SettingsStore, enabled: Boolean) {
    val messages = rememberUserMessageSink()
    val scope = rememberCoroutineScope()
    val metadata by rememberObservedSetting(settings, CUSTOM_MATH_FONTS_KEY) { getString(CUSTOM_MATH_FONTS_KEY, "[]") }
    val selectedId by rememberObservedSetting(settings, SELECTED_MATH_FONT_KEY) { getString(SELECTED_MATH_FONT_KEY, "") }
    val fonts = remember(metadata) { runCatching { importedMathFonts(settings) } }
    val entries = fonts.getOrDefault(emptyList())
    val selected = entries.find { it.id == selectedId }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ImportedMathFont?>(null) }

    fun change(action: suspend () -> Unit) {
        scope.launch {
            busy = true
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                messages.showLongMessage(SettingsStrings.mathFontChangeFailed(error.message.orEmpty()))
            } finally {
                busy = false
            }
        }
    }

    val picker = rememberFileImporter(
        title = SettingsStrings.importMathFont,
        extensions = listOf("otf", "ttf"),
        maxBytes = MAX_MATH_FONT_BYTES,
        userMessages = messages,
    ) { name, bytes ->
        busy = true
        try {
            importMathFont(settings, name, bytes)
            messages.showShortMessage(SettingsStrings.mathFontImported)
        } finally {
            busy = false
        }
    }
    SettingItemSelect(
        modifier = Modifier.testTag("mathFont.select"),
        title = { Text(SettingsStrings.mathFont) },
        description = {
            Text(
                when {
                    !enabled -> SettingsStrings.disableWebviewFirst
                    fonts.isFailure -> SettingsStrings.mathFontLoadFailed
                    else -> SettingsStrings.mathFontDescription
                },
            )
        },
        options = listOf(SettingsStrings.defaultMathFont) + entries.map { it.name },
        selectedIndex = if (selectedId.isBlank()) 0 else entries.indexOfFirst { it.id == selectedId }.let { if (it < 0) -1 else it + 1 },
        onSelect = { index -> change { selectMathFont(settings, entries.getOrNull(index - 1)) } },
        enabled = enabled && !busy && fonts.isSuccess,
        settingKey = SELECTED_MATH_FONT_KEY,
    )
    SettingItem(
        modifier = Modifier.testTag("mathFont.import"),
        title = { Text(SettingsStrings.importMathFont) },
        description = { Text(SettingsStrings.mathFontFileRequired) },
        onClick = picker,
        enabled = enabled && !busy && fonts.isSuccess,
        settingKey = CUSTOM_MATH_FONTS_KEY,
    )
    if (selected != null) {
        SettingItem(
            modifier = Modifier.testTag("mathFont.delete"),
            title = { Text(SettingsStrings.deleteMathFont) },
            description = { Text(selected.name) },
            onClick = { deleting = selected },
            enabled = enabled && !busy,
        )
    }
    deleting?.let { font ->
        AppDialog(
            title = SettingsStrings.deleteMathFont,
            summary = SettingsStrings.deleteMathFontConfirmation(font.name),
            confirmText = SettingsStrings.confirm,
            onConfirm = {
                deleting = null
                change { deleteMathFont(settings, font) }
            },
            dismissText = SettingsStrings.cancel,
            onDismissRequest = { deleting = null },
        )
    }
}
