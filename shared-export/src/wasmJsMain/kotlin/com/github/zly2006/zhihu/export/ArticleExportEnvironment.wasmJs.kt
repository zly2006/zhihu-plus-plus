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

@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.github.zly2006.zhihu.export

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.WebFileOperation
import com.github.zly2006.zhihu.runtime.platform.WebFileRuntime
import com.github.zly2006.zhihu.runtime.platform.webFileRuntime
import com.github.zly2006.zhihu.util.ARTICLE_EXPORT_TEMPLATE_ASSET
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.ArticleExportImageWidth
import com.github.zly2006.zhihu.util.buildArticleExportFileName
import com.github.zly2006.zhihu.util.buildArticleExportHtml
import com.github.zly2006.zhihu.util.inlineArticleExportImagesInHtml
import com.github.zly2006.zhihu.viewmodel.ArticleExportContentEnvironment
import com.github.zly2006.zhihu.viewmodel.ArticleExportPermission
import com.github.zly2006.zhihu.viewmodel.ArticleExportResult
import com.github.zly2006.zhihu.viewmodel.ensureExportAccountActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
actual fun rememberArticleExportEnvironment(): ArticleExportContentEnvironment {
    val owner = rememberZhihuAccountStore().client
    return remember(owner) { WebArticleExportEnvironment(owner) }
}

private class WebArticleExportEnvironment(
    override val accountClient: ZhihuAccountClient,
) : ArticleExportContentEnvironment {
    override suspend fun handleFetchFailure(tag: String?, error: Exception) {
        AppLog.e(tag ?: "ArticleExport", "Failed to fetch export content", error)
    }

    override suspend fun ensureImageExportPermission(): ArticleExportPermission = ArticleExportPermission.Granted

    override suspend fun exportPdf(content: DataHolder.Content, includeAppAttribution: Boolean): ArticleExportResult =
        exportWebArticlePdf(content, includeAppAttribution)

    override suspend fun exportImage(
        content: DataHolder.Content,
        includeAppAttribution: Boolean,
        extraSectionsHtml: String,
        includeComments: Boolean,
        width: ArticleExportImageWidth,
    ): ArticleExportResult = exportWebArticleImage(content, includeAppAttribution, extraSectionsHtml, width)

    override suspend fun exportHtml(content: DataHolder.Content, includeAppAttribution: Boolean): ArticleExportResult {
        val (html, linkedImages) = buildWebExportHtml(loadWebExportTemplate(), content, includeAppAttribution, includeImages = true)
        val fileName = buildArticleExportFileName(content, "html")
        ensureExportAccountActive()
        check(downloadHtml(fileName, html)) { DomainStrings.cannotCreateDownloadFile }
        return ArticleExportResult.Completed(
            if (linkedImages == 0) {
                DomainStrings.webHtmlDownloadRequested(fileName)
            } else {
                DomainStrings.webHtmlDownloadWithLinkedImages(fileName, linkedImages)
            },
        )
    }
}

internal suspend fun loadWebExportTemplate(): String = readWebExportResource(webExportAssetUrl(ARTICLE_EXPORT_TEMPLATE_ASSET)).also { template ->
    check("{{bodyHtml}}" in template && "{{title}}" in template) { DomainStrings.missingExportAsset(ARTICLE_EXPORT_TEMPLATE_ASSET) }
}

@JsFun("(path) => new URL(path, window.zhihuAppResourceBase || new URL('./', location.href)).href")
private external fun webExportAssetUrl(path: String): String

/** 单篇和收藏夹共用同一安全模板、匿名图片读取及仍需联网的图片计数。 */
internal suspend fun buildWebExportHtml(
    template: String,
    content: DataHolder.Content,
    includeAppAttribution: Boolean,
    includeImages: Boolean,
): Pair<String, Int> {
    var linkedImages = 0
    var inlinedCharacters = 0L
    val html = inlineArticleExportImagesInHtml(
        html = buildArticleExportHtml({ template }, content, includeAppAttribution),
        includeImages = includeImages,
        useOriginalOnImageFetchFailure = true,
    ) { url ->
        try {
            val data = readWebExportResource(url, image = true)
            // 达到单文档内联预算的图片保留链接，并计入交付警告，不裁切正文或伪称可完全离线查看。
            check(inlinedCharacters + data.length <= 64L * 1024 * 1024)
            inlinedCharacters += data.length
            data
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            linkedImages++
            throw error
        }
    }
    return html to linkedImages
}

@JsFun(
    """(name, html) => {
        let url, link;
        try {
            url = URL.createObjectURL(new Blob([html], {type: 'text/html;charset=utf-8'}));
            link = document.createElement('a');
            link.href = url;
            link.download = name;
            link.hidden = true;
            document.body.appendChild(link);
            link.click();
            return true;
        } catch { return false; }
        finally {
            if (link) link.remove();
            if (url) setTimeout(() => URL.revokeObjectURL(url), 60000);
        }
    }""",
)
private external fun downloadHtml(name: String, html: String): Boolean

internal suspend fun readWebExportResource(source: String, image: Boolean = false): String = suspendCancellableCoroutine { continuation ->
    val operation = readWebExportResource(webFileRuntime, source, image) { success, value ->
        if (continuation.isActive) {
            if (success) continuation.resume(value) else continuation.resumeWithException(IllegalStateException(value))
        }
    }
    continuation.invokeOnCancellation { operation.abort() }
}

@JsFun(
    """(runtime, source, image, done) => {
        const controller = new AbortController();
        (async () => {
            try {
                const blob = await runtime.read(source, image ? 'image' : 'text', controller.signal);
                const value = image ? await runtime.dataUrl(blob, controller.signal) : await blob.text();
                controller.signal.throwIfAborted();
                done(true, value);
            } catch (error) {
                done(false, runtime.errorText(error, document.documentElement.lang));
            }
        })();
        return {abort: () => controller.abort()};
    }""",
)
private external fun readWebExportResource(runtime: WebFileRuntime, source: String, image: Boolean, done: (Boolean, String) -> Unit): WebFileOperation
