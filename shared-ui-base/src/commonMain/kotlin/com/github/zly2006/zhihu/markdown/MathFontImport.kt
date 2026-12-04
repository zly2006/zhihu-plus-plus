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

package com.github.zly2006.zhihu.markdown

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.rememberObservedSetting
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val CUSTOM_MATH_FONTS_KEY = "customMathFonts"
const val SELECTED_MATH_FONT_KEY = "selectedMathFont"
const val MAX_MATH_FONT_BYTES = 16 * 1024 * 1024

/** 新副本以内容摘要命名；同时保留旧版导入的 UUID 文件引用。 */
@Serializable
data class ImportedMathFont(
    val id: String,
    val name: String,
) {
    init {
        require(id.matches(Regex("[a-f0-9]{64}|[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}")))
    }
}

fun importedMathFonts(settings: SettingsStore): List<ImportedMathFont> =
    Json.decodeFromString<List<ImportedMathFont>>(settings.getString(CUSTOM_MATH_FONTS_KEY, "[]"))

sealed interface CustomMathFontState {
    data object Default : CustomMathFontState

    data object Loading : CustomMathFontState

    /** 不修改 bytes；同一快照同时作为数学测量和绘制的来源。 */
    class Loaded(
        val bytes: ByteArray,
    ) : CustomMathFontState

    class Failed(
        val retry: () -> Unit,
    ) : CustomMathFontState
}

/** 两种正文引擎与预览共享选中项；平台缓存避免重组或多正文重复磁盘读取。 */
@Composable
fun rememberCustomMathFont(settings: SettingsStore): CustomMathFontState {
    if (!isCustomMathFontSupported) return CustomMathFontState.Default
    val selectedId by rememberObservedSetting(settings, SELECTED_MATH_FONT_KEY) {
        getString(SELECTED_MATH_FONT_KEY, "")
    }
    var attempt by remember(selectedId) { mutableIntStateOf(0) }
    var font by remember(selectedId, attempt) {
        mutableStateOf<CustomMathFontState>(if (selectedId.isBlank()) CustomMathFontState.Default else CustomMathFontState.Loading)
    }
    LaunchedEffect(selectedId, attempt) {
        if (selectedId.isNotBlank()) {
            font = try {
                val selected = importedMathFonts(settings).single { it.id == selectedId }
                CustomMathFontState.Loaded(loadCustomMathFont(selected))
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                CustomMathFontState.Failed { attempt++ }
            }
        }
    }
    return font
}

/** 返回 true 时尚不可绘制正文，不能把默认字体当成已选自定义字体。 */
@Composable
fun MathFontStatus(font: CustomMathFontState): Boolean {
    when (font) {
        CustomMathFontState.Loading -> Text(WidgetsStrings.loading)
        is CustomMathFontState.Failed -> Column {
            Text(SettingsStrings.mathFontLoadFailed)
            AppTextButton(onClick = font.retry) { Text(SettingsStrings.retry) }
        }
        else -> return false
    }
    return true
}

expect val isCustomMathFontSupported: Boolean

internal expect suspend fun loadCustomMathFont(font: ImportedMathFont): ByteArray

/** 在发布导入文件或字节快照前，按实际绘制后端创建并关闭字体。 */
internal expect fun validateDisplayFont(bytes: ByteArray)

expect suspend fun importMathFont(settings: SettingsStore, name: String, bytes: ByteArray)

expect suspend fun selectMathFont(settings: SettingsStore, font: ImportedMathFont?)

expect suspend fun deleteMathFont(settings: SettingsStore, font: ImportedMathFont)
