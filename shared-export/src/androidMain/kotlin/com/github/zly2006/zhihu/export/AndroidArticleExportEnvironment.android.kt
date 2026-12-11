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

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.account.ZhihuLoginRequiredException
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.androidUserMessageSink
import com.github.zly2006.zhihu.runtime.platform.saveBitmapToGallery
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.ArticleExportImageWidth
import com.github.zly2006.zhihu.util.HttpStatusException
import com.github.zly2006.zhihu.util.buildArticleExportFileName
import com.github.zly2006.zhihu.util.buildArticleExportHtml
import com.github.zly2006.zhihu.util.buildOfflineArticleExportHtml
import com.github.zly2006.zhihu.viewmodel.ArticleExportContentEnvironment
import com.github.zly2006.zhihu.viewmodel.ArticleExportPermission
import com.github.zly2006.zhihu.viewmodel.ArticleExportResult
import com.github.zly2006.zhihu.viewmodel.ensureExportAccountActive
import com.github.zly2006.zhihu.viewmodel.zhihuFetchFailureMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File

@Composable
actual fun rememberArticleExportEnvironment(): ArticleExportContentEnvironment {
    val context = LocalContext.current
    val owner = rememberZhihuAccountStore().client
    return remember(owner, context) { AndroidArticleExportEnvironment(context, owner) }
}

private class AndroidArticleExportEnvironment(
    private val context: Context,
    override val accountClient: ZhihuAccountClient,
) : ArticleExportContentEnvironment {
    private val userMessageSink by lazy { androidUserMessageSink(context) }

    override suspend fun handleFetchFailure(tag: String?, error: Exception) {
        Log.e(tag ?: "ArticleExport", "Failed to fetch export content", error)
        if (error is ZhihuLoginRequiredException || (error is HttpStatusException && error.status.value in setOf(401, 403))) return
        userMessageSink.showShortMessage(DomainStrings.loadFailed(zhihuFetchFailureMessage(error)))
    }

    override suspend fun exportHtml(content: DataHolder.Content, includeAppAttribution: Boolean): ArticleExportResult {
        val html = buildOfflineArticleExportHtml(
            loadAssetText = context::readAndroidExportAsset,
            content = content,
            includeAppAttribution = includeAppAttribution,
            httpClient = httpClient(),
        )
        ensureExportAccountActive()
        val location = saveHtmlToDownloads(buildArticleExportFileName(content, "html"), html)
        return ArticleExportResult.Completed(DomainStrings.htmlSavedTo(location))
    }

    private fun saveHtmlToDownloads(
        displayName: String,
        htmlContent: String,
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/html")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Zhihu++")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                ?: throw IllegalStateException(DomainStrings.cannotCreateDownloadFile)

            return try {
                resolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                    writer.write(htmlContent)
                } ?: throw IllegalStateException(DomainStrings.cannotOpenDownloadFile)

                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
                "Zhihu++/$displayName"
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        }

        @Suppress("DEPRECATION")
        val downloadsDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "Zhihu++",
        )
        if (!downloadsDir.exists() && !downloadsDir.mkdirs()) {
            throw IllegalStateException(DomainStrings.cannotCreateDownloadDirectory)
        }
        val file = File(downloadsDir, displayName)
        file.writeText(htmlContent)
        return file.absolutePath
    }

    override suspend fun exportPdf(content: DataHolder.Content, includeAppAttribution: Boolean): ArticleExportResult {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext?.takeUnless { base -> base === it } }
            .filterIsInstance<Activity>()
            .firstOrNull()
            ?: error(DomainStrings.exportHostUnavailable)
        return exportAndroidArticlePdf(activity, content, includeAppAttribution, httpClient(), AndroidArticleExportRenderer(activity, accountClient))
    }

    override suspend fun exportImage(
        content: DataHolder.Content,
        includeAppAttribution: Boolean,
        extraSectionsHtml: String,
        includeComments: Boolean,
        width: ArticleExportImageWidth,
    ): ArticleExportResult {
        val renderer = AndroidArticleExportRenderer(context, accountClient)
        var prepared: AndroidPreparedExportWebView? = null
        var bitmap: Bitmap? = null
        var primaryError: Throwable? = null
        var cleanupWarning = false
        try {
            prepared = renderer.prepareExportWebView(
                htmlContent = buildArticleExportHtml(
                    loadAssetText = context::readAndroidExportAsset,
                    content = content,
                    includeAppAttribution = includeAppAttribution,
                    extraSectionsHtml = extraSectionsHtml,
                    pageWidth = width,
                ),
                viewportWidthCss = width.viewportWidthCss,
                timeoutMs = if (includeComments) 18_000L else 15_000L,
            )
            val captured = renderer.captureExportBitmap(prepared)
            bitmap = captured
            withContext(Dispatchers.Default) {
                ensureExportAccountActive()
                saveBitmapToGallery(context, buildArticleExportFileName(content, "jpg"), captured)
            }
        } catch (error: Throwable) {
            primaryError = error
            throw error
        } finally {
            withContext(NonCancellable) {
                val recycleError = runCatching { bitmap?.recycle() }.exceptionOrNull()
                val destroyError = runCatching { prepared?.let { renderer.destroyExportWebView(it.webView) } }.exceptionOrNull()
                val primary = primaryError ?: recycleError ?: destroyError
                for (error in arrayOf(recycleError, destroyError)) {
                    if (primary != null && error != null && error !== primary && primary.suppressedExceptions.none { it === error }) {
                        primary.addSuppressed(error)
                    }
                }
                if (primaryError == null && primary != null) {
                    AppLog.e("ArticleExport", "Image delivered but renderer cleanup failed", primary)
                    cleanupWarning = true
                }
            }
        }
        val saved = if (includeComments) DomainStrings.imageCommentsSaved else DomainStrings.imageSaved
        return ArticleExportResult.Completed(if (cleanupWarning) "$saved\n${DomainStrings.exportCleanupFailed}" else saved)
    }

    override fun requiresHtmlExportPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    override suspend fun ensureImageExportPermission(): ArticleExportPermission = withContext(Dispatchers.Main) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        ) {
            ArticleExportPermission.Granted
        } else {
            ActivityCompat.requestPermissions(
                context as Activity,
                arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                1001,
            )
            ArticleExportPermission.RequestStarted
        }
    }
}

internal fun Context.readAndroidExportAsset(fileName: String): String =
    assets.open(fileName).use { inputStream ->
        inputStream.bufferedReader().use { reader ->
            reader.readText()
        }
    }
