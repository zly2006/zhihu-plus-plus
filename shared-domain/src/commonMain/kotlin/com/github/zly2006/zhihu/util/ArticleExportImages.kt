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

package com.github.zly2006.zhihu.util

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import kotlin.io.encoding.Base64

private const val ARTICLE_EXPORT_IMAGE_FETCH_CONCURRENCY = 6
private const val ARTICLE_EXPORT_IMAGE_MAX_BYTES = 32 * 1024 * 1024
private const val ARTICLE_EXPORT_IMAGE_TIMEOUT_MS = 15_000L
private const val ARTICLE_EXPORT_IMAGE_MAX_REDIRECTS = 5

/** 借用传输引擎，不继承账号的 Cookie、认证、签名或请求插件；重定向逐跳校验。 */
private fun HttpClient.isolatedImageClient() = HttpClient(engine) {
    followRedirects = false
    install(HttpTimeout) { requestTimeoutMillis = ARTICLE_EXPORT_IMAGE_TIMEOUT_MS }
}

/** 相册与分享只交付能按文件头识别的图片，不能把登录页、错误页或脚本保存成图片。 */
suspend fun downloadImageForDelivery(
    httpClient: HttpClient,
    imageUrl: String,
): ArticleExportImageDownload = httpClient.isolatedImageClient().use { imageClient ->
    downloadArticleExportImage(imageClient, imageUrl, requireFileSignature = true)
}

suspend fun inlineArticleExportImagesForOfflineHtml(
    html: String,
    httpClient: HttpClient,
    includeImages: Boolean = true,
    useOriginalOnImageFetchFailure: Boolean = false,
    replaceFailedImagesWithPlaceholder: Boolean = false,
    maxTotalImageBytes: Long = Long.MAX_VALUE,
    validateImage: suspend (bytes: ByteArray, mimeType: String) -> Unit = { _, _ -> },
): String = httpClient.isolatedImageClient().use { imageClient ->
    require(maxTotalImageBytes > 0)
    val budgetLock = Mutex()
    var totalImageBytes = 0L
    inlineArticleExportImagesInHtml(
        html = html,
        includeImages = includeImages,
        useOriginalOnImageFetchFailure = useOriginalOnImageFetchFailure,
        replaceFailedImagesWithPlaceholder = replaceFailedImagesWithPlaceholder,
    ) { imageUrl ->
        val image = downloadArticleExportImage(imageClient, imageUrl)
        budgetLock.withLock {
            totalImageBytes += image.bytes.size
            if (totalImageBytes > maxTotalImageBytes) throw ArticleExportBudgetExceeded()
        }
        validateImage(image.bytes, image.mimeType)
        "data:${image.mimeType};base64,${Base64.Default.encode(image.bytes)}"
    }
}

data class ArticleExportImageDownload(
    val bytes: ByteArray,
    val mimeType: String,
) {
    val fileExtension: String
        get() = when (mimeType) {
            "image/jpeg" -> "jpg"
            "image/png", "image/gif", "image/webp", "image/bmp", "image/avif", "image/heic", "image/heif" -> mimeType.substringAfter('/')
            else -> throw DisplayFailure { DomainStrings.imageTypeUnsupported(mimeType) }
        }
}

/** HTML 内联与平台渲染共同遵守的失败契约：预算不足必须中止，不可降级为坏图占位。 */
class ArticleExportBudgetExceeded : DisplayFailure({ DomainStrings.exportTooLarge })

/** 调用方提供无凭据且禁用自动重定向的客户端，共用图片导出协议与整链期限。 */
suspend fun downloadArticleExportImage(
    httpClient: HttpClient,
    imageUrl: String,
    maxBytes: Int = ARTICLE_EXPORT_IMAGE_MAX_BYTES,
    requireFileSignature: Boolean = false,
): ArticleExportImageDownload {
    require(maxBytes in 1..ARTICLE_EXPORT_IMAGE_MAX_BYTES)
    var currentUrl = safeArticleExportUrl(imageUrl, image = true) ?: throw DisplayFailure { DomainStrings.exportImageUrlUnsupported }
    if (currentUrl.startsWith("data:", ignoreCase = true)) throw DisplayFailure { DomainStrings.exportImageInlineDownload }
    // 整条重定向链共用期限，不能每跳重新获得完整下载预算。
    return withTimeoutOrNull(ARTICLE_EXPORT_IMAGE_TIMEOUT_MS) {
        val visitedUrls = mutableSetOf<String>()
        var downloaded: ArticleExportImageDownload? = null
        while (downloaded == null) {
            if (!visitedUrls.add(currentUrl.substringBefore('#'))) throw DisplayFailure { DomainStrings.exportImageRedirectLoop }
            downloaded = httpClient.prepareGet(currentUrl).execute { response ->
                if (response.status.value in setOf(301, 302, 303, 307, 308)) {
                    if (visitedUrls.size > ARTICLE_EXPORT_IMAGE_MAX_REDIRECTS) throw DisplayFailure { DomainStrings.exportImageRedirectLimit }
                    currentUrl = safeArticleExportUrl(response.headers[HttpHeaders.Location].orEmpty(), image = true, baseUrl = currentUrl)
                        ?: throw DisplayFailure { DomainStrings.exportImageRedirectUnsupported }
                    if (currentUrl.startsWith("data:", ignoreCase = true)) throw DisplayFailure { DomainStrings.exportImageRedirectUnsupported }
                    null
                } else {
                    if (!response.status.isSuccess() || response.status == HttpStatusCode.PartialContent) {
                        throw DisplayFailure { DomainStrings.downloadImageStatus(response.status.value) }
                    }
                    val declaredBytes = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                    if (declaredBytes != null && declaredBytes > maxBytes) throw DisplayFailure { DomainStrings.exportImageTooLarge }
                    val bytes = response.bodyAsChannel().readBuffer(maxBytes.toLong() + 1).readByteArray()
                    if (bytes.size > maxBytes) throw DisplayFailure { DomainStrings.exportImageTooLarge }
                    if (bytes.isEmpty()) {
                        throw DisplayFailure { DomainStrings.emptyImage }
                    }
                    if (declaredBytes != null && declaredBytes != bytes.size.toLong() && response.headers[HttpHeaders.ContentEncoding] == null) {
                        throw DisplayFailure { WidgetsStrings.imageLoadFailed }
                    }
                    val mimeType = if (requireFileSignature) {
                        guessArticleExportImageMimeTypeFromBytes(bytes) ?: throw DisplayFailure { WidgetsStrings.imageLoadFailed }
                    } else {
                        resolveArticleExportImageMimeType(
                            contentTypeHeader = response.headers[HttpHeaders.ContentType],
                            imageUrl = currentUrl,
                            imageBytes = bytes,
                        )
                    }
                    if (mimeType !in setOf("image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp", "image/svg+xml", "image/avif", "image/heic", "image/heif")) {
                        throw DisplayFailure { DomainStrings.imageTypeUnsupported(mimeType) }
                    }
                    // SVG 仍只能作为 img 的 data 资源使用，不插入 DOM，也不以 iframe/object 打开。
                    ArticleExportImageDownload(bytes, mimeType)
                }
            }
        }
        downloaded
    } ?: throw DisplayFailure { DomainStrings.renderTimedOut }
}

fun resolveArticleExportImageMimeType(
    contentTypeHeader: String?,
    imageUrl: String,
    imageBytes: ByteArray,
): String {
    contentTypeHeader
        ?.substringBefore(';')
        ?.trim()
        ?.takeIf { it.startsWith("image/") }
        ?.let { return it }

    guessArticleExportImageMimeTypeFromName(imageUrl)?.let { return it }
    guessArticleExportImageMimeTypeFromBytes(imageBytes)?.let { return it }
    return "image/jpeg"
}

private fun guessArticleExportImageMimeTypeFromName(imageUrl: String): String? =
    imageUrl
        .substringBefore('?')
        .substringBefore('#')
        .substringAfterLast('.', missingDelimiterValue = "")
        .lowercase()
        .let { extension ->
            when (extension) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "gif" -> "image/gif"
                "webp" -> "image/webp"
                "bmp" -> "image/bmp"
                "svg", "svgz" -> "image/svg+xml"
                "avif" -> "image/avif"
                "heic" -> "image/heic"
                "heif" -> "image/heif"
                else -> null
            }
        }

private fun guessArticleExportImageMimeTypeFromBytes(imageBytes: ByteArray): String? {
    fun matches(vararg values: Int): Boolean =
        imageBytes.size >= values.size &&
            values.indices.all { index -> imageBytes[index].toInt() and 0xff == values[index] }

    return when {
        matches(0xff, 0xd8, 0xff) -> "image/jpeg"

        matches(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a) -> "image/png"

        matches(0x47, 0x49, 0x46, 0x38) && imageBytes.size >= 6 -> "image/gif"

        matches(0x42, 0x4d) -> "image/bmp"

        imageBytes.size >= 12 &&
            matches(0x52, 0x49, 0x46, 0x46) &&
            imageBytes[8].toInt().toChar() == 'W' &&
            imageBytes[9].toInt().toChar() == 'E' &&
            imageBytes[10].toInt().toChar() == 'B' &&
            imageBytes[11].toInt().toChar() == 'P' -> "image/webp"

        else -> guessIsoImageMimeType(imageBytes)
    }
}

private fun guessIsoImageMimeType(bytes: ByteArray): String? {
    if (bytes.size < 16 || bytes.decodeToString(4, 8) != "ftyp") return null
    return when (bytes.decodeToString(8, 12)) {
        "avif", "avis" -> "image/avif"
        "heic", "heix", "hevc", "hevx" -> "image/heic"
        "mif1", "msf1" -> "image/heif"
        else -> null
    }
}

suspend fun inlineArticleExportImagesInHtml(
    html: String,
    includeImages: Boolean = true,
    useOriginalOnImageFetchFailure: Boolean = false,
    replaceFailedImagesWithPlaceholder: Boolean = false,
    resolveDataUrl: suspend (String) -> String,
): String {
    if (!includeImages) {
        return html
    }
    val document = Ksoup.parse(html)
    inlineArticleExportImages(
        imageNodes = document.select("img"),
        useOriginalOnImageFetchFailure = useOriginalOnImageFetchFailure,
        replaceFailedImagesWithPlaceholder = replaceFailedImagesWithPlaceholder,
        resolveDataUrl = resolveDataUrl,
    )
    return document.outerHtml()
}

suspend fun inlineArticleExportImages(
    imageNodes: Iterable<Element>,
    useOriginalOnImageFetchFailure: Boolean = false,
    replaceFailedImagesWithPlaceholder: Boolean = false,
    resolveDataUrl: suspend (String) -> String,
) {
    val imagesByUrl = linkedMapOf<String, MutableList<Element>>()
    imageNodes.forEach { image ->
        val source = extractImageUrl(image::attr) ?: return@forEach
        if (source.startsWith("data:", ignoreCase = true)) return@forEach
        val imageUrl = safeArticleExportUrl(source, image = true)
        if (imageUrl == null) {
            image.removeAttr("src")
            image.removeAttr("srcset")
            return@forEach
        }
        imagesByUrl.getOrPut(imageUrl) { mutableListOf() }.add(image)
    }
    if (imagesByUrl.isEmpty()) {
        return
    }

    val dataUrlsByUrl = coroutineScope {
        val semaphore = Semaphore(ARTICLE_EXPORT_IMAGE_FETCH_CONCURRENCY)
        imagesByUrl.keys
            .map { imageUrl ->
                async {
                    imageUrl to try {
                        semaphore.withPermit { resolveDataUrl(imageUrl) }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        if (error is ArticleExportBudgetExceeded) throw error
                        when {
                            replaceFailedImagesWithPlaceholder -> null
                            useOriginalOnImageFetchFailure -> imageUrl
                            else -> throw error
                        }
                    }
                }
            }.awaitAll()
            .toMap()
    }

    imagesByUrl.forEach { (imageUrl, images) ->
        val dataUrl = dataUrlsByUrl.getValue(imageUrl)
        images.forEach { image ->
            if (dataUrl == null) {
                image.replaceWith(
                    Element("span").addClass("export-image-placeholder").text(
                        "[${WidgetsStrings.imageLoadFailed}]" + image
                            .attr("alt")
                            .takeIf { it.isNotBlank() }
                            ?.let { " $it" }
                            .orEmpty(),
                    ),
                )
            } else {
                image.attr("src", dataUrl)
                image.removeClass("lazy")
                image.removeAttr("srcset")
                image.removeAttr("sizes")
                image.attr("loading", "eager")
            }
        }
    }
}
