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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import platform.AppKit.NSAutoPagination
import platform.AppKit.NSFitPagination
import platform.AppKit.NSPrintAllPages
import platform.AppKit.NSPrintInfo
import platform.AppKit.NSPrintJobDisposition
import platform.AppKit.NSPrintJobSavingURL
import platform.AppKit.NSPrintSaveJob
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.WebKit.WKWebView

/** Save disposition 只写入任务私有文件；真正的用户保存选择仍归 NativeFileDelivery。 */
internal actual suspend fun renderNativePaginatedPdf(webView: WKWebView, filePath: String) {
    val settings = NSPrintInfo(
        dictionary = mapOf(
            NSPrintJobDisposition to NSPrintSaveJob,
            NSPrintJobSavingURL to NSURL.fileURLWithPath(filePath),
            NSPrintAllPages to NSNumber(bool = true),
        ),
    ).apply {
        paperSize = CGSizeMake(NATIVE_PDF_PAGE_WIDTH, NATIVE_PDF_PAGE_HEIGHT)
        leftMargin = NATIVE_PDF_MARGIN
        rightMargin = NATIVE_PDF_MARGIN
        topMargin = NATIVE_PDF_MARGIN
        bottomMargin = NATIVE_PDF_MARGIN
        horizontallyCentered = false
        verticallyCentered = false
        horizontalPagination = NSFitPagination
        verticalPagination = NSAutoPagination
        jobDisposition = NSPrintSaveJob
    }
    val operation = webView.printOperationWithPrintInfo(settings).apply {
        showsPrintPanel = false
        showsProgressPanel = false
        canSpawnSeparateThread = false
    }
    currentCoroutineContext().ensureActive()
    ensureExportAccountActive()
    check(operation.runOperation()) { DomainStrings.exportRenderFailed }
    currentCoroutineContext().ensureActive()
    ensureExportAccountActive()
}
