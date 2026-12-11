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

import androidx.compose.ui.text.font.Font
import com.github.zly2006.zhihu.data.currentAndroidApplicationContext
import com.hrm.latex.renderer.model.LatexFontFamilies
import java.io.File

internal actual suspend fun loadMarkdownMathFonts(): LatexFontFamilies {
    val context = currentAndroidApplicationContext()
    val directory = loadLiteKatexFontDirectory(File(context.noBackupFilesDir, "formula-fonts"))
    return createMarkdownMathFonts(
        readBytes = { name -> File(directory, name).readBytes() },
        createFont = { name, _, weight, style -> Font(file = File(directory, name), weight = weight, style = style) },
    )
}
