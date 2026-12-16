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

package com.github.zly2006.zhihu.runtime.platform

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.util.ArticleExportImageDownload
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.downloadImageForDelivery
import com.github.zly2006.zhihu.viewmodel.ExportAccountOwner
import com.github.zly2006.zhihu.viewmodel.ensureExportAccountActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.concurrent.TimeUnit

suspend fun saveBitmapToGallery(
    context: Context,
    displayName: String,
    bitmap: Bitmap,
    album: String = "Zhihu++",
    jpegQuality: Int = 80,
) {
    saveImageToMediaStore(
        context = context,
        displayName = displayName,
        mimeType = "image/jpeg",
        relativePath = Environment.DIRECTORY_PICTURES + "/$album",
    ) { outputStream ->
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, outputStream)) {
            throw IllegalStateException(DomainStrings.imageEncodeFailed)
        }
    }
}

private suspend fun ZhihuAccountClient.downloadGalleryImage(imageUrl: String): ArticleExportImageDownload {
    val image = downloadImageForDelivery(httpClient(), imageUrl)
    // 只读尺寸，不分配完整位图或重编码动图。系统编解码器不一定支持 HEIF 和 AVIF。
    if (image.mimeType !in setOf("image/heic", "image/heif", "image/avif")) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(image.bytes, 0, image.bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw DisplayFailure { WidgetsStrings.imageLoadFailed }
    }
    ensureExportAccountActive()
    return image
}

private suspend fun saveImageToMediaStore(
    context: Context,
    displayName: String,
    mimeType: String,
    relativePath: String,
    writeImage: (OutputStream) -> Unit,
) {
    val contentValues = ContentValues().apply {
        put(MediaColumns.DISPLAY_NAME, displayName)
        put(MediaColumns.MIME_TYPE, mimeType)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaColumns.IS_PENDING, 1)
        }
    }

    val resolver = context.contentResolver
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }
    ensureExportAccountActive()
    val imageUri = resolver.insert(collection, contentValues)
        ?: throw DisplayFailure { DomainStrings.mediaCreateFailed }

    try {
        resolver.openOutputStream(imageUri)?.use(writeImage)
            ?: throw DisplayFailure { DomainStrings.mediaWriteFailed }

        ensureExportAccountActive()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            contentValues.clear()
            contentValues.put(MediaColumns.IS_PENDING, 0)
            if (resolver.update(imageUri, contentValues, null, null) != 1) throw DisplayFailure { DomainStrings.mediaWriteFailed }
        }
    } catch (e: Exception) {
        runCatching { resolver.delete(imageUri, null, null) }.onFailure(e::addSuppressed)
        throw e
    }
}

suspend fun saveImageToGallery(
    context: Context,
    accountClient: ZhihuAccountClient,
    imageUrl: String,
) = accountClient.withCurrentOwnerOperation {
    val userMessages = androidUserMessageSink(context)
    try {
        withContext(Dispatchers.IO + ExportAccountOwner { accountClient.isCurrent }) {
            val image = accountClient.downloadGalleryImage(imageUrl)
            val name = imageUrl
                .toUri()
                .lastPathSegment
                .orEmpty()
                .substringBeforeLast('.')
                .filter { it.isLetterOrDigit() || it == '-' || it == '_' }
                .take(72)
                .ifEmpty { "downloaded_image" }
            saveImageToMediaStore(
                context = context,
                displayName = "$name.${image.fileExtension}",
                mimeType = image.mimeType,
                relativePath = Environment.DIRECTORY_PICTURES,
            ) { it.write(image.bytes) }
        }
        userMessages.showShortMessage(DomainStrings.imageSaved)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val reason = if (e is DisplayFailure) e.displayMessage() else DomainStrings.unknownError
        userMessages.showShortMessage(DomainStrings.imageSaveFailed(reason))
    }
}

suspend fun shareImage(
    context: Context,
    accountClient: ZhihuAccountClient,
    imageUrl: String,
) = accountClient.withCurrentOwnerOperation {
    val userMessages = androidUserMessageSink(context)
    var pending: File? = null
    try {
        val shareIntent = withContext(Dispatchers.IO + ExportAccountOwner { accountClient.isCurrent }) {
            val image = accountClient.downloadGalleryImage(imageUrl)
            val cache = context.externalCacheDir ?: context.cacheDir
            val directory = File(cache, "share_images").apply { mkdirs() }
            val file = File.createTempFile("share_", ".${image.fileExtension}", directory)
            pending = file
            file.writeBytes(image.bytes)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
            Intent(Intent.ACTION_SEND).apply {
                putExtra(Intent.EXTRA_STREAM, uri)
                type = image.mimeType
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        currentCoroutineContext().ensureActive()
        if (!accountClient.isCurrent) throw CancellationException(DomainStrings.accountChangedReopen)
        context.startActivity(Intent.createChooser(shareIntent, DomainStrings.shareImage))
        pending = null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val reason = if (e is DisplayFailure) e.displayMessage() else DomainStrings.exportHostUnavailable
        userMessages.showShortMessage(DomainStrings.imageShareFailed(reason))
    } finally {
        pending?.let { file ->
            withContext(NonCancellable + Dispatchers.IO) { runCatching { file.delete() } }
        }
    }
}

/** 分享接收方可能还在读取文件，Activity 重建时只回收超过一天的临时图片。 */
fun clearShareImageCache(context: Context) {
    val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
    for (cache in listOfNotNull(context.externalCacheDir, context.cacheDir)) {
        File(cache, "share_images").listFiles()?.forEach { file ->
            if (file.name.startsWith("share_") && file.isFile && file.lastModified() < cutoff) file.delete()
        }
    }
}
