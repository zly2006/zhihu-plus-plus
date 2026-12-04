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
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.resolveArticleExportImageMimeType
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.OutputStream

fun saveBitmapToGallery(
    context: Context,
    displayName: String,
    bitmap: Bitmap,
) {
    saveImageToMediaStore(
        context = context,
        displayName = displayName,
        mimeType = "image/jpeg",
        relativePath = Environment.DIRECTORY_PICTURES + "/Zhihu++",
    ) { outputStream ->
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)) {
            throw IllegalStateException(DomainStrings.imageEncodeFailed)
        }
    }
}

private fun saveDownloadedImageToGallery(
    context: Context,
    imageUrl: String,
    contentTypeHeader: String?,
    displayName: String,
    bytes: ByteArray,
) {
    saveImageToMediaStore(
        context = context,
        displayName = displayName,
        mimeType = resolveArticleExportImageMimeType(
            contentTypeHeader = contentTypeHeader,
            imageUrl = imageUrl,
            imageBytes = bytes,
        ),
        relativePath = Environment.DIRECTORY_PICTURES,
    ) { outputStream ->
        outputStream.write(bytes)
    }
}

private fun saveImageToMediaStore(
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
    val imageUri = resolver.insert(collection, contentValues)
        ?: throw IllegalStateException(DomainStrings.mediaCreateFailed)

    try {
        resolver.openOutputStream(imageUri)?.use(writeImage)
            ?: throw IllegalStateException(DomainStrings.mediaWriteFailed)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            contentValues.clear()
            contentValues.put(MediaColumns.IS_PENDING, 0)
            resolver.update(imageUri, contentValues, null, null)
        }
    } catch (e: Exception) {
        resolver.delete(imageUri, null, null)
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
        val response = accountClient.httpClient().get(imageUrl)
        val bytes = response.readRawBytes()
        currentCoroutineContext().ensureActive()
        if (!accountClient.isCurrent) throw CancellationException(DomainStrings.accountChangedReopen)
        val fileName = imageUrl.toUri().lastPathSegment ?: "downloaded_image.jpg"
        currentCoroutineContext().ensureActive()
        if (!accountClient.isCurrent) throw CancellationException(DomainStrings.accountChangedReopen)
        saveDownloadedImageToGallery(
            context = context,
            imageUrl = imageUrl,
            contentTypeHeader = response.headers[HttpHeaders.ContentType],
            displayName = fileName,
            bytes = bytes,
        )
        userMessages.showShortMessage(DomainStrings.imageSaved)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        userMessages.showShortMessage(DomainStrings.imageSaveFailed(e.message.orEmpty()))
    }
}

/**
 * 分享图片
 * 图片临时保存到 externalCacheDir/share_images/，应用启动时自动清空
 */
suspend fun shareImage(
    context: Context,
    accountClient: ZhihuAccountClient,
    imageUrl: String,
) = accountClient.withCurrentOwnerOperation {
    val userMessages = androidUserMessageSink(context)
    try {
        val response = accountClient.httpClient().get(imageUrl)
        val bytes = response.readRawBytes()
        currentCoroutineContext().ensureActive()
        if (!accountClient.isCurrent) throw CancellationException(DomainStrings.accountChangedReopen)
        val shareDir = File(context.externalCacheDir, "share_images").apply { mkdirs() }
        val file = File(shareDir, "share_${System.currentTimeMillis()}.jpg")
        file.writeBytes(bytes)
        val imageUri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_STREAM, imageUri)
            type = "image/jpeg"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        currentCoroutineContext().ensureActive()
        if (!accountClient.isCurrent) throw CancellationException(DomainStrings.accountChangedReopen)
        context.startActivity(Intent.createChooser(shareIntent, DomainStrings.shareImage))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        userMessages.showShortMessage(DomainStrings.imageShareFailed(e.message.orEmpty()))
    }
}

/**
 * 清空分享图片缓存目录
 */
fun clearShareImageCache(context: Context) {
    File(context.externalCacheDir, "share_images").deleteRecursively()
}
