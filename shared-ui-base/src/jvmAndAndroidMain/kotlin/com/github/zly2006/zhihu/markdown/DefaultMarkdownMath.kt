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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.hrm.latex.renderer.model.LatexFontFamilies
import com.hrm.markdown.parser.ast.ContainerNode
import com.hrm.markdown.parser.ast.Document
import com.hrm.markdown.parser.ast.InlineMath
import com.hrm.markdown.parser.ast.MathBlock
import com.hrm.markdown.parser.ast.Node
import com.hrm.markdown.renderer.MarkdownMathRenderer
import com.hrm.markdown.renderer.MarkdownRenderKeys
import com.hrm.markdown.runtime.MarkdownDirectivePlugin
import com.hrm.markdown.runtime.MarkdownPluginRegistrar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// 默认字体未就绪时显示 TeX 原文；正文、图片与选择继续使用 HRM。
private val sourceMath = MarkdownMath(
    plugin = object : MarkdownDirectivePlugin {
        override val id = "zhihu-math"

        override fun registerReplacements(registrar: MarkdownPluginRegistrar) {
            val renderer: MarkdownMathRenderer = { null }
            registrar.replace(MarkdownRenderKeys.Math, renderer)
        }
    },
)
private val katex = MutableStateFlow<Result<LatexFontFamilies>?>(null)
private val loadMutex = Mutex()

private fun Node.containsFormula(): Boolean = this is InlineMath || this is MathBlock || (this is ContainerNode && children.any { it.containsFormula() })

@Composable
actual fun rememberDefaultMarkdownMath(document: Document): MarkdownMath {
    if (!remember(document) { document.containsFormula() }) return sourceMath
    val scope = rememberCoroutineScope()
    val result by katex.collectAsState()
    LaunchedEffect(Unit) { loadKatex(previous = null) }
    return remember(result) {
        val current = result ?: return@remember sourceMath
        current.fold(
            onSuccess = { MarkdownMath(fontFamilies = it) },
            onFailure = { MarkdownMath(plugin = sourceMath.plugin, retry = { scope.launch { loadKatex(current) } }) },
        )
    }
}

private suspend fun loadKatex(previous: Result<LatexFontFamilies>?) = loadMutex.withLock {
    if (katex.value != previous) return@withLock
    katex.value = null
    katex.value = try {
        Result.success(withContext(Dispatchers.IO) { loadMarkdownMathFonts() })
    } catch (cancelled: CancellationException) {
        katex.value = previous
        throw cancelled
    } catch (error: Exception) {
        Result.failure(error)
    }
}

internal expect suspend fun loadMarkdownMathFonts(): LatexFontFamilies
