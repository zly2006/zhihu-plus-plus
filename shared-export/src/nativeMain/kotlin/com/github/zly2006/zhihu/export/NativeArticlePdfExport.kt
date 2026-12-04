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

import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.runtime.platform.NativeFileDelivery
import com.github.zly2006.zhihu.runtime.platform.withNativeExportDirectory
import com.github.zly2006.zhihu.util.buildArticleExportFileName
import com.github.zly2006.zhihu.viewmodel.ArticleExportResult
import com.github.zly2006.zhihu.viewmodel.ensureExportAccountActive
import io.ktor.client.HttpClient
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSURL
import platform.PDFKit.PDFDocument
import platform.PDFKit.kPDFDisplayBoxMediaBox
import platform.WebKit.WKWebView
import kotlin.math.abs

internal const val NATIVE_PDF_PAGE_WIDTH = 595.28
internal const val NATIVE_PDF_PAGE_HEIGHT = 841.89
internal const val NATIVE_PDF_MARGIN = 36.0
internal const val NATIVE_PDF_MAX_PAGES = 1_000L

/** 只接受清洗、图片解码完成后的正文；标题、作者、失败占位说明不能充当正文。 */
private val nativePdfBodyContentScript =
    """
    (function() {
      var body = document.querySelector('.content');
      if (!body) return JSON.stringify({text: '', images: 0});
      function visible(element) {
        if (!element || element.closest('script,style,.export-image-placeholder,[hidden]')) return false;
        var style = getComputedStyle(element);
        return element.getClientRects().length > 0 && style.display !== 'none' && style.visibility !== 'hidden';
      }
      var text = '', node, walker = document.createTreeWalker(body, NodeFilter.SHOW_TEXT);
      while ((node = walker.nextNode())) {
        if (visible(node.parentElement)) text += node.textContent;
      }
      var images = Array.from(body.querySelectorAll('img')).filter(function(image) {
        return visible(image) && image.complete && image.naturalWidth > 0 && image.naturalHeight > 0 &&
          (image.getAttribute('src') || '').startsWith('data:image/');
      }).length;
      return JSON.stringify({text: text.replace(/[\s\u200B-\u200D\u2060\uFEFF]/g, ''), images: images});
    })()
    """.trimIndent()

/** 各宿主使用 WebKit 的正式打印排版器生成文字 PDF，不截长图，也不打开打印对话框。 */
internal expect suspend fun renderNativePaginatedPdf(webView: WKWebView, filePath: String)

internal suspend fun exportNativeArticlePdf(
    content: DataHolder.Content,
    includeAppAttribution: Boolean,
    httpClient: HttpClient,
    delivery: NativeFileDelivery,
): ArticleExportResult = withNativeExportDirectory { directory ->
    val html = prepareNativeArticleForRendering(content, includeAppAttribution, "", false, httpClient, directory)
    val printHtml = html.replaceFirst(
        "</head>",
        """
        <style>
        @media print {
          html, body { background: white !important; padding: 0 !important; }
          .page { max-width: none; padding: 0; border-radius: 0; box-shadow: none; overflow-wrap: anywhere; hyphens: none; }
          .content { overflow-wrap: anywhere; }
          .content p, .content li { orphans: 2; widows: 2; }
          h1, h2, h3, h4 { break-after: avoid; page-break-after: avoid; }
          img, figure, .author-card { break-inside: avoid; page-break-inside: avoid; }
          .content img { max-height: 700pt; object-fit: contain; }
          table { width: 100%; table-layout: fixed; }
          td, th { overflow-wrap: anywhere; }
        }
        </style></head>
        """.trimIndent(),
    )
    val path = "$directory/${buildArticleExportFileName(content, "pdf")}"
    val bodyText = withNativeArticleExportView(printHtml, delivery) { view, _ ->
        withContext(Dispatchers.Main) {
            ensureExportAccountActive()
            val body = Json.parseToJsonElement(checkNotNull(view.evaluateExportScript(nativePdfBodyContentScript) as? String)).jsonObject
            val text = body.getValue("text").jsonPrimitive.content
            val imageCount = body.getValue("images").jsonPrimitive.intOrNull ?: 0
            check(text.isNotEmpty() || imageCount > 0) { DomainStrings.renderEmpty }
            renderNativePaginatedPdf(view, path)
            text
        }
    }
    withContext(Dispatchers.Default) {
        currentCoroutineContext().ensureActive()
        val fileSize = NSFileManager.defaultManager.attributesOfItemAtPath(path, null)?.get(NSFileSize) as? Number
        check(fileSize != null && fileSize.toLong() in 1..256L * 1024 * 1024) { DomainStrings.exportTooLarge }
        val document = PDFDocument(NSURL.fileURLWithPath(path))
        check(document.pageCount in 1uL..NATIVE_PDF_MAX_PAGES.toULong()) { DomainStrings.exportRenderFailed }
        for (index in 0uL until document.pageCount) {
            currentCoroutineContext().ensureActive()
            val page = checkNotNull(document.pageAtIndex(index)) { DomainStrings.exportRenderFailed }
            val validPage = page.boundsForBox(kPDFDisplayBoxMediaBox).useContents {
                abs(size.width - NATIVE_PDF_PAGE_WIDTH) <= 2.0 && abs(size.height - NATIVE_PDF_PAGE_HEIGHT) <= 2.0
            }
            check(validPage) { DomainStrings.exportRenderFailed }
        }
        if (bodyText.isNotEmpty()) {
            // PDFKit 的提取顺序可能受公式和分页影响；只确认文字层存在，不逐字比较排版结果。
            check(!document.string.isNullOrBlank()) { DomainStrings.exportRenderFailed }
        }
    }
    ensureExportAccountActive()
    delivery.saveFile(path, image = false)
}
