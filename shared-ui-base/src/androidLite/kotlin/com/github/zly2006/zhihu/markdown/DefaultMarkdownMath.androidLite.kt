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

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.hrm.latex.renderer.model.LatexFontFamilies
import com.hrm.markdown.parser.ast.ContainerNode
import com.hrm.markdown.parser.ast.Document
import com.hrm.markdown.parser.ast.InlineMath
import com.hrm.markdown.parser.ast.MathBlock
import com.hrm.markdown.parser.ast.Node
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

// HRM 在公式槽返回 null 时绘制 TeX 原文，正文、图片和选区照常使用。
private val sourceMath = MarkdownMath(plugin = markdownMathPlugin { null })
private val katex = MutableStateFlow<Result<LatexFontFamilies>?>(null)
private val loadMutex = Mutex()

private fun Node.containsFormula(): Boolean = this is InlineMath || this is MathBlock || (this is ContainerNode && children.any { it.containsFormula() })

@Composable
internal actual fun rememberDefaultMarkdownMath(document: Document): MarkdownMath {
    if (!remember(document) { document.containsFormula() }) return sourceMath
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val result by katex.collectAsState()
    LaunchedEffect(context) { loadKatex(context, previous = null) }
    return remember(context, result) {
        val current = result ?: return@remember sourceMath
        current.fold(
            onSuccess = { MarkdownMath(fontFamilies = it) },
            onFailure = { MarkdownMath(plugin = sourceMath.plugin, retry = { scope.launch { loadKatex(context, current) } }) },
        )
    }
}

private suspend fun loadKatex(context: Context, previous: Result<LatexFontFamilies>?) = loadMutex.withLock {
    if (katex.value != previous) return@withLock
    katex.value = null
    katex.value = try {
        val families = withContext(Dispatchers.IO) {
            val directory = loadLiteKatexFontDirectory(File(context.noBackupFilesDir, "formula-fonts"))
            createKatexFontFamilies(directory)
        }
        Result.success(families)
    } catch (cancelled: CancellationException) {
        katex.value = previous
        throw cancelled
    } catch (error: Exception) {
        Result.failure(error)
    }
}

/** 字族与测量字节使用同一版本的 KaTeX 文件，对应 HRM 的默认映射。 */
private fun createKatexFontFamilies(directory: File): LatexFontFamilies {
    fun file(name: String) = File(directory, "katex_$name.ttf")

    fun family(name: String, vararg styles: String) = FontFamily(
        styles.map { style ->
            Font(
                file = file("${name}_$style"),
                weight = if (style.startsWith("bold")) FontWeight.Bold else FontWeight.Normal,
                style = if (style.endsWith("italic")) FontStyle.Italic else FontStyle.Normal,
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
        mainBytes = file("main_regular").readBytes(),
        mathBytes = file("math_italic").readBytes(),
        amsBytes = file("ams_regular").readBytes(),
        size1Bytes = file("size1_regular").readBytes(),
        size2Bytes = file("size2_regular").readBytes(),
        size3Bytes = file("size3_regular").readBytes(),
        size4Bytes = file("size4_regular").readBytes(),
    )
}
