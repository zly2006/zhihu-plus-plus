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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.hrm.latex.renderer.model.LatexFontFamilies

internal const val KATEX_FONT_RESOURCE_DIRECTORY = "composeResources/com.hrm.latex.fonts.katex.resources/font/"

/** 按 HRM 的字体角色装配 KaTeX，并提供测量所需的配套字节。 */
internal fun createMarkdownMathFonts(
    readBytes: (String) -> ByteArray,
    createFont: (String, ByteArray, FontWeight, FontStyle) -> Font,
): LatexFontFamilies {
    val bytes = mutableMapOf<String, ByteArray>()

    fun data(name: String) = bytes.getValue("katex_$name.ttf")

    fun family(name: String, vararg styles: String) = FontFamily(
        styles.map { style ->
            val path = "katex_${name}_$style.ttf"
            val snapshot = readBytes(path)
            bytes[path] = snapshot
            createFont(
                path,
                snapshot,
                if (style.startsWith("bold")) FontWeight.Bold else FontWeight.Normal,
                if (style.endsWith("italic")) FontStyle.Italic else FontStyle.Normal,
            )
        },
    )
    return LatexFontFamilies(
        main = family("main", "regular", "bold", "italic", "bolditalic"),
        math = family("math", "italic", "bolditalic"),
        ams = family("ams", "regular"),
        sansSerif = family("sansserif", "regular", "bold", "italic"),
        monospace = family("typewriter", "regular"),
        caligraphic = family("caligraphic", "regular", "bold"),
        fraktur = family("fraktur", "regular", "bold"),
        script = family("script", "regular"),
        size1 = family("size1", "regular"),
        size2 = family("size2", "regular"),
        size3 = family("size3", "regular"),
        size4 = family("size4", "regular"),
        mainBytes = data("main_regular"),
        mathBytes = data("math_italic"),
        amsBytes = data("ams_regular"),
        size1Bytes = data("size1_regular"),
        size2Bytes = data("size2_regular"),
        size3Bytes = data("size3_regular"),
        size4Bytes = data("size4_regular"),
    )
}
