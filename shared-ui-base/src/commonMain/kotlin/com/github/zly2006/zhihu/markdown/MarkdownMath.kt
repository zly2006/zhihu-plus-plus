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
import androidx.compose.runtime.Composable
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.hrm.latex.renderer.model.LatexFontFamilies
import com.hrm.markdown.parser.ast.Document
import com.hrm.markdown.runtime.MarkdownDirectivePlugin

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

@Composable
expect fun rememberDefaultMarkdownMath(document: Document): MarkdownMath
