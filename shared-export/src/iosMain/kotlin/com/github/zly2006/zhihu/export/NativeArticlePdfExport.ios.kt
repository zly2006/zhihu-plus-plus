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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.zly2006.zhihu.export

import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.viewmodel.ensureExportAccountActive
import kotlinx.cinterop.CValue
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSMakeRange
import platform.UIKit.UIGraphicsBeginPDFContextToFile
import platform.UIKit.UIGraphicsBeginPDFPageWithInfo
import platform.UIKit.UIGraphicsEndPDFContext
import platform.UIKit.UIPrintPageRenderer
import platform.UIKit.viewPrintFormatter
import platform.WebKit.WKWebView

private class ArticlePrintPageRenderer : UIPrintPageRenderer() {
    override fun paperRect(): CValue<CGRect> = CGRectMake(0.0, 0.0, NATIVE_PDF_PAGE_WIDTH, NATIVE_PDF_PAGE_HEIGHT)

    override fun printableRect(): CValue<CGRect> = CGRectMake(
        NATIVE_PDF_MARGIN,
        NATIVE_PDF_MARGIN,
        NATIVE_PDF_PAGE_WIDTH - 2 * NATIVE_PDF_MARGIN,
        NATIVE_PDF_PAGE_HEIGHT - 2 * NATIVE_PDF_MARGIN,
    )
}

/** UIPrintPageRenderer 在 PDF graphics context 逐页绘制，保留 WebKit 的文字与分页。 */
internal actual suspend fun renderNativePaginatedPdf(webView: WKWebView, filePath: String) {
    val renderer = ArticlePrintPageRenderer()
    renderer.addPrintFormatter(webView.viewPrintFormatter(), startingAtPageAtIndex = 0)
    val paper = renderer.paperRect()
    ensureExportAccountActive()
    check(UIGraphicsBeginPDFContextToFile(filePath, paper, null)) { DomainStrings.fileWriteFailed(filePath) }
    try {
        val pages = renderer.numberOfPages()
        check(pages in 1..NATIVE_PDF_MAX_PAGES) { DomainStrings.exportTooLarge }
        renderer.prepareForDrawingPages(NSMakeRange(0u, pages.toULong()))
        for (index in 0 until pages) {
            currentCoroutineContext().ensureActive()
            ensureExportAccountActive()
            UIGraphicsBeginPDFPageWithInfo(paper, null)
            renderer.drawPageAtIndex(index, inRect = renderer.printableRect())
        }
    } finally {
        UIGraphicsEndPDFContext()
    }
    currentCoroutineContext().ensureActive()
}
