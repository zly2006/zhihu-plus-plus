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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.hrm.markdown.renderer.MarkdownMathRenderer
import com.hrm.markdown.renderer.MarkdownMathRequest
import com.hrm.markdown.renderer.MarkdownMeasuredContent
import kotlinx.coroutines.CancellationException
import org.tiqian.math.compose.TiqianMathFormulaCanvas
import org.tiqian.math.compose.createTiqianMathFormulaPreparer
import org.tiqian.math.compose.rememberComposeMathTextRunProvider
import org.tiqian.math.compose.rememberMathFontFace
import org.tiqian.math.core.MathMode

@Composable
actual fun rememberCustomMarkdownMathRenderer(fontBytes: ByteArray?, hostTextStyle: TextStyle): MarkdownMathRenderer? {
    if (fontBytes == null) return null
    val face = rememberMathFontFace(fontBytes)
    val provider = rememberComposeMathTextRunProvider(hostTextStyle, LocalDensity.current)
    val preparer = remember(face, provider) { createTiqianMathFormulaPreparer(face, provider) }
    val textMeasurer = rememberTextMeasurer()
    val errorColor = MaterialTheme.colorScheme.error
    val surfaceColor = MaterialTheme.colorScheme.surface
    val errorLabel = "${ContentStrings.mathFormula} · ${WidgetsStrings.loadFailed}"
    return remember(preparer, textMeasurer, errorColor, surfaceColor, errorLabel) {
        MarkdownMathRenderer { request ->
            try {
                val formula = preparer.prepare(
                    source = request.expression,
                    mode = if (request.displayMode) MathMode.Display else MathMode.Inline,
                    fontSizePx = with(request.density) { request.fontSize.toPx() },
                    density = request.density,
                    fontWeight = request.hostTextStyle.fontWeight?.weight ?: 400,
                    color = request.color,
                    textLocale = request.hostTextStyle.localeList
                        ?.firstOrNull()
                        ?.toLanguageTag(),
                    displayWidthPx = request.maxWidthPx.takeIf { request.displayMode && it.isFinite() && it > 0f },
                    authorColorBackdrop = if (request.backgroundColor.isSpecified) {
                        request.backgroundColor.compositeOver(surfaceColor)
                    } else {
                        surfaceColor
                    },
                )
                val metrics = formula.presentationMetrics()
                if (metrics == null) {
                    customMathErrorContent(
                        request,
                        textMeasurer,
                        errorColor,
                        errorLabel,
                        formula.failure
                            ?.reasons
                            ?.joinToString { it.category.name }
                            .orEmpty(),
                    )
                } else {
                    // 占位尺寸与画布复用同一个公式结果，HRM 负责外层留白与横向滚动。
                    MarkdownMeasuredContent(metrics.widthPx, metrics.heightPx, metrics.baselineFromTopPx) { modifier ->
                        TiqianMathFormulaCanvas(
                            formula,
                            if (request.backgroundColor.isSpecified) modifier.background(request.backgroundColor) else modifier,
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                customMathErrorContent(request, textMeasurer, errorColor, errorLabel, error::class.simpleName.orEmpty())
            }
        }
    }
}

private fun customMathErrorContent(
    request: MarkdownMathRequest,
    textMeasurer: TextMeasurer,
    color: Color,
    label: String,
    detail: String,
): MarkdownMeasuredContent {
    val message = "$label: $detail · ${request.expression}"
    val layout = textMeasurer.measure(
        text = message,
        style = request.hostTextStyle.copy(color = color, fontSize = request.fontSize),
        softWrap = false,
        maxLines = 1,
        density = request.density,
        layoutDirection = request.layoutDirection,
    )
    return MarkdownMeasuredContent(layout.size.width.toFloat(), layout.size.height.toFloat(), layout.firstBaseline) { modifier ->
        Canvas(modifier.semantics { contentDescription = message }) { drawText(layout) }
    }
}
