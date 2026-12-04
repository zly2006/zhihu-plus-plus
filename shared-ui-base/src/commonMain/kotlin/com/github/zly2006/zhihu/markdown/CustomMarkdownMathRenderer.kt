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
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.hrm.latex.renderer.model.LatexFontFamilies
import com.hrm.markdown.parser.ast.Document
import com.hrm.markdown.renderer.MarkdownMathRenderer
import com.hrm.markdown.renderer.MarkdownRenderKeys
import com.hrm.markdown.runtime.MarkdownDirectivePlugin
import com.hrm.markdown.runtime.MarkdownPluginRegistrar

/** 已验证的不可变字体快照；null 保留 HRM 默认公式，字体替换会更新 renderer 身份。 */
@Composable
expect fun rememberCustomMarkdownMathRenderer(
    fontBytes: ByteArray?,
    hostTextStyle: TextStyle = LocalTextStyle.current,
): MarkdownMathRenderer?

class MarkdownMath internal constructor(
    val fontFamilies: LatexFontFamilies? = null,
    val plugin: MarkdownDirectivePlugin? = null,
    private val retry: (() -> Unit)? = null,
) {
    fun header(content: (@Composable () -> Unit)? = null): (@Composable () -> Unit)? {
        val retryDownload = retry ?: return content
        return {
            Column {
                content?.invoke()
                AppTextButton(text = SettingsStrings.retryMathFontDownload, onClick = retryDownload)
            }
        }
    }
}

internal val bundledMarkdownMath = MarkdownMath()

@Composable
internal expect fun rememberDefaultMarkdownMath(document: Document): MarkdownMath

internal fun markdownMathPlugin(renderer: MarkdownMathRenderer): MarkdownDirectivePlugin = object : MarkdownDirectivePlugin {
    override val id = "zhihu-math"

    override fun registerReplacements(registrar: MarkdownPluginRegistrar) {
        registrar.replace(MarkdownRenderKeys.Math, renderer)
    }
}

/** 导入的字体优先。插件或字体族就绪后，HRM 重新测量行内与块级公式。 */
@Composable
fun rememberMarkdownMath(
    document: Document,
    fontBytes: ByteArray? = null,
    hostTextStyle: TextStyle = LocalTextStyle.current,
): MarkdownMath {
    if (fontBytes != null) {
        val renderer = rememberCustomMarkdownMathRenderer(fontBytes, hostTextStyle)
        if (renderer != null) return remember(renderer) { MarkdownMath(plugin = markdownMathPlugin(renderer)) }
    }
    return rememberDefaultMarkdownMath(document)
}
