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

package com.github.zly2006.zhihu.export

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.DataNode
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.desktop.desktopZhihuDownloadsDir
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.ArticleExportImageWidth
import com.github.zly2006.zhihu.util.buildArticleExportFileName
import com.github.zly2006.zhihu.util.buildArticleExportHtml
import com.github.zly2006.zhihu.util.inlineArticleExportImagesForOfflineHtml
import com.github.zly2006.zhihu.viewmodel.ArticleExportContentEnvironment
import com.github.zly2006.zhihu.viewmodel.ArticleExportPermission
import com.github.zly2006.zhihu.viewmodel.ArticleExportResult
import com.github.zly2006.zhihu.viewmodel.ensureExportAccountActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

@Composable
actual fun rememberArticleExportEnvironment(): ArticleExportContentEnvironment {
    val owner = rememberZhihuAccountStore().client
    return remember(owner) { DesktopArticleExportEnvironment(owner) }
}

private class DesktopArticleExportEnvironment(
    override val accountClient: ZhihuAccountClient,
) : ArticleExportContentEnvironment {
    override suspend fun handleFetchFailure(tag: String?, error: Exception) {
        AppLog.e(tag ?: "ArticleExport", "Failed to fetch export content", error)
    }

    override suspend fun ensureImageExportPermission(): ArticleExportPermission = withContext(Dispatchers.Main) {
        ArticleExportPermission.Granted
    }

    override suspend fun exportHtml(
        content: DataHolder.Content,
        includeAppAttribution: Boolean,
    ): ArticleExportResult = exportDesktopHtml(content, includeAppAttribution)

    override suspend fun exportPdf(
        content: DataHolder.Content,
        includeAppAttribution: Boolean,
    ): ArticleExportResult = exportDesktopPdf(content, includeAppAttribution)

    override suspend fun exportImage(
        content: DataHolder.Content,
        includeAppAttribution: Boolean,
        extraSectionsHtml: String,
        includeComments: Boolean,
        width: ArticleExportImageWidth,
    ): ArticleExportResult = exportDesktopImage(content, includeAppAttribution, extraSectionsHtml, includeComments, width)
}

internal fun readDesktopExportAsset(fileName: String): String =
    checkNotNull(DesktopArticleExportEnvironment::class.java.classLoader?.getResourceAsStream(fileName)) { DomainStrings.missingExportAsset(fileName) }
        .bufferedReader(Charsets.UTF_8)
        .use { it.readText() }

internal data class DesktopExportHtml(
    val html: String,
    val imageMessage: String,
)

internal suspend fun ArticleExportContentEnvironment.exportDesktopHtml(
    content: DataHolder.Content,
    includeAppAttribution: Boolean,
): ArticleExportResult = withContext(Dispatchers.IO) {
    val html = desktopOfflineExportHtml(content, includeAppAttribution, "", placeholders = false)
    val file = writeDesktopExport(buildArticleExportFileName(content, "html")) { temporary ->
        temporary.writeText(html.html, Charsets.UTF_8)
    }
    ArticleExportResult.Completed(DomainStrings.htmlSavedTo(file.absolutePath))
}

internal suspend fun ArticleExportContentEnvironment.desktopOfflineExportHtml(
    content: DataHolder.Content,
    includeAppAttribution: Boolean,
    extraSectionsHtml: String,
    placeholders: Boolean,
    pageWidth: ArticleExportImageWidth = ArticleExportImageWidth.Standard,
): DesktopExportHtml {
    val html = inlineArticleExportImagesForOfflineHtml(
        html = buildArticleExportHtml(::readDesktopExportAsset, content, includeAppAttribution, extraSectionsHtml, pageWidth),
        httpClient = httpClient(),
        replaceFailedImagesWithPlaceholder = placeholders,
        maxTotalImageBytes = 128L * 1024 * 1024,
    )
    val document = Ksoup.parse(html)
    document
        .head()
        .prependElement("meta")
        .attr("http-equiv", "Content-Security-Policy")
        .attr("content", "default-src 'none'; img-src data:; style-src 'unsafe-inline'; font-src data:; script-src 'unsafe-inline'; base-uri 'none'; form-action 'none'")
    document.body().appendElement("script").appendChild(DataNode(readDesktopExportAsset("footnotes.js")))
    val imageMessage = if (placeholders) {
        document.head().appendElement("style").appendChild(
            DataNode(
                """
                .content, .comment-content { overflow-wrap: anywhere; word-break: break-word; }
                .content table, .comment-content table { max-width: 100% !important; table-layout: fixed; }
                .content td, .content th, .comment-content td, .comment-content th { overflow-wrap: anywhere; white-space: normal !important; }
                """.trimIndent(),
            ),
        )
        prepareDesktopExportImages(document)
    } else {
        ""
    }
    return DesktopExportHtml(document.outerHtml(), imageMessage)
}

/** 先提交到唯一临时文件，编码完成后才发布；取消或磁盘失败不留下伪完整文件。 */
internal suspend fun writeDesktopExport(
    displayName: String,
    beforePublish: () -> Unit = {},
    write: suspend (File) -> Unit,
): File {
    val directory = desktopZhihuDownloadsDir().toPath()
    val temporary = Files.createTempFile(directory, ".export-", ".partial")
    try {
        write(temporary.toFile())
        currentCoroutineContext().ensureActive()
        val destination = directory.resolve(displayName)
        // 不覆盖同一秒的另一次导出或用户已有文件。
        val target = if (Files.exists(destination)) {
            directory.resolve("${displayName.substringBeforeLast('.')}_${temporary.fileName.toString().removePrefix(".export-").removeSuffix(".partial")}.${displayName.substringAfterLast('.')}")
        } else {
            destination
        }
        beforePublish()
        ensureExportAccountActive()
        Files.move(temporary, target)
        return target.toFile()
    } finally {
        Files.deleteIfExists(temporary)
    }
}
