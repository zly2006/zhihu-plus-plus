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

import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.buildCollectionExportZipFileName
import com.github.zly2006.zhihu.viewmodel.CollectionHtmlExportProgress
import com.github.zly2006.zhihu.viewmodel.CollectionHtmlExportResult
import com.github.zly2006.zhihu.viewmodel.ensureExportAccountActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal data class ResolvedCollectionHtmlExportItem(
    val htmlFileName: String,
    val htmlContent: String,
)

/** 条目解析失败允许继续。写入或收尾失败则整个 ZIP 无效，不交付半成品。 */
internal suspend fun <T> exportCollectionItemsToZip(
    collectionTitle: String,
    items: List<T>,
    outputDir: File,
    timestampMillis: Long = System.currentTimeMillis(),
    displayTitle: (T) -> String,
    resolveItem: suspend (T) -> ResolvedCollectionHtmlExportItem?,
    onItemFailure: (T, Exception) -> Unit = { _, _ -> },
    onProgress: suspend (CollectionHtmlExportProgress) -> Unit,
): CollectionHtmlExportResult {
    var success = 0
    var skipped = 0
    var failed = 0

    suspend fun progress(title: String) {
        onProgress(CollectionHtmlExportProgress(items.size, success + skipped + failed, success, skipped, failed, title))
    }

    ensureExportAccountActive()
    progress("")
    if (!outputDir.isDirectory && !outputDir.mkdirs() && !outputDir.isDirectory) {
        error(DomainStrings.exportZipDirectoryFailed)
    }
    val temporary = Files.createTempFile(outputDir.toPath(), ".export-", ".partial")
    try {
        val names = mutableSetOf<String>()
        ZipOutputStream(temporary.toFile().outputStream().buffered()).use { zip ->
            for ((index, item) in items.withIndex()) {
                ensureExportAccountActive()
                val title = displayTitle(item)
                val resolved = try {
                    resolveItem(item).also { if (it == null) skipped++ }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    failed++
                    onItemFailure(item, error)
                    null
                }

                if (resolved != null) {
                    ensureExportAccountActive()
                    // 正常条目沿用原文件名。重复条目用列表位置区分，避免覆盖却计为多次成功。
                    val name = resolved.htmlFileName
                    zip.writeHtml(if (names.add(name)) name else "${index + 1}_$name", resolved.htmlContent)
                    success++
                }
                progress(title)
            }
        }
        ensureExportAccountActive()
        val zipFile = if (success > 0) {
            publishCollectionZip(temporary, buildCollectionExportZipFileName(collectionTitle, timestampMillis))
        } else {
            null
        }
        return CollectionHtmlExportResult(items.size, success, skipped, failed, zipFile?.absolutePath)
    } finally {
        Files.deleteIfExists(temporary)
    }
}

private suspend fun ZipOutputStream.writeHtml(name: String, html: String) {
    putNextEntry(ZipEntry(name))
    // 不再落盘未压缩正文，也不为整篇含内嵌图片的 HTML 分配第二份字节数组。
    val writer = bufferedWriter()
    var offset = 0
    while (offset < html.length) {
        currentCoroutineContext().ensureActive()
        val length = minOf(DEFAULT_BUFFER_SIZE, html.length - offset)
        writer.write(html, offset, length)
        offset += length
    }
    writer.flush()
    closeEntry()
}

private val publicationLock = Any()

/** 同名收藏夹可能同时导出。只串行化最终选名和移动，已有文件始终保留。 */
private fun publishCollectionZip(temporary: Path, fileName: String): File = synchronized(publicationLock) {
    var target = temporary.resolveSibling(fileName)
    var suffix = 2
    while (Files.exists(target)) {
        target = temporary.resolveSibling("${fileName.removeSuffix(".zip")} ($suffix).zip")
        suffix++
    }
    Files.move(temporary, target).toFile()
}
