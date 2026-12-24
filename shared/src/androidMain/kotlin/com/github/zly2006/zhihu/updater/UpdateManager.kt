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

package com.github.zly2006.zhihu.updater

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.github.zly2006.zhihu.account.androidZhihuAccountStore
import com.github.zly2006.zhihu.platform.androidSettingsStore
import com.github.zly2006.zhihu.platform.isLiteVariant
import com.github.zly2006.zhihu.ui.subscreens.SharedSystemUpdateStore
import com.github.zly2006.zhihu.ui.subscreens.SystemUpdateController
import com.github.zly2006.zhihu.ui.subscreens.SystemUpdateState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.URI

object UpdateManager {
    private const val DOWNLOAD_BUFFER_SIZE = 16 * 1024
    private const val PROGRESS_INTERVAL_MS = 100L
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    private val store = SharedSystemUpdateStore()
    private var downloadedApkFile: File? = null

    private val androidReleaseTarget: ReleaseDownloadTarget
        get() = if (isLiteVariant) ReleaseDownloadTarget.AndroidLite else ReleaseDownloadTarget.AndroidFull

    private fun Context.versionName(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName
    }.getOrNull() ?: "0.0.0"

    fun resetState() = store.resetState()

    internal fun controller(context: Context): SystemUpdateController = store.controller(
        settings = androidSettingsStore(context),
        target = androidReleaseTarget,
        currentVersionProvider = { context.versionName() },
        httpClientProvider = { androidZhihuAccountStore(context).client.httpClient() },
        isApkInstallSupported = true,
        onDownload = { url -> downloadUpdate(context, url) },
        onInstall = { installUpdate(context) },
    )

    /**
     * 自动检查更新（在应用启动时调用）
     */
    suspend fun autoCheckForUpdate(context: Context): Boolean {
        val foundUpdate = store.autoCheckForUpdate(
            settings = androidSettingsStore(context),
            client = androidZhihuAccountStore(context).client.httpClient(),
            currentVersionName = context.versionName(),
            target = androidReleaseTarget,
        )
        (store.state.value as? SystemUpdateState.Error)?.let { error ->
            Log.e("UpdateManager", "Error checking for updates: ${error.message}")
        }
        return foundUpdate
    }

    private suspend fun downloadUpdate(context: Context, downloadUrl: String) {
        val state = store.state.value as? SystemUpdateState.UpdateAvailable ?: return
        try {
            if (state.opensExternally) {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, downloadUrl.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                return
            }
            store.setState(SystemUpdateState.Downloading())

            val file = withContext(Dispatchers.IO) {
                val apkFile = File(context.cacheDir, "update.apk")
                val connection = URI(downloadUrl).toURL().openConnection().apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                }
                val totalBytes = connection.contentLengthLong.takeIf { it > 0L }
                store.setState(SystemUpdateState.Downloading(downloadedBytes = 0L, totalBytes = totalBytes))
                connection.getInputStream().use { input ->
                    apkFile.outputStream().use { output ->
                        copyStreamWithProgress(
                            input = input,
                            output = output,
                            totalBytes = totalBytes,
                            onProgress = { downloaded, total ->
                                store.setState(
                                    SystemUpdateState.Downloading(
                                        downloadedBytes = downloaded,
                                        totalBytes = total,
                                    ),
                                )
                            },
                            checkActive = { currentCoroutineContext().ensureActive() },
                        )
                    }
                }
                apkFile
            }
            downloadedApkFile = file
            store.setState(SystemUpdateState.Downloaded)
        } catch (e: CancellationException) {
            store.setState(state)
            throw e
        } catch (e: Exception) {
            store.setError(e.message ?: "Unknown error")
        }
    }

    internal inline fun copyStreamWithProgress(
        input: InputStream,
        output: OutputStream,
        totalBytes: Long?,
        bufferSize: Int = DOWNLOAD_BUFFER_SIZE,
        minIntervalMs: Long = PROGRESS_INTERVAL_MS,
        nowMillis: () -> Long = System::currentTimeMillis,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
        checkActive: () -> Unit = {},
    ): Long {
        val buffer = ByteArray(bufferSize)
        var downloaded = 0L
        var lastReportAt = nowMillis()
        var lastReportedPercent = -1
        while (true) {
            checkActive()
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            downloaded += read
            val now = nowMillis()
            val percent = totalBytes?.takeIf { it > 0L }?.let { ((downloaded * 100L) / it).toInt().coerceIn(0, 100) }
            val shouldReport = (percent != null && percent != lastReportedPercent) ||
                now - lastReportAt >= minIntervalMs
            if (shouldReport) {
                onProgress(downloaded, totalBytes)
                lastReportAt = now
                if (percent != null) lastReportedPercent = percent
            }
        }
        onProgress(downloaded, totalBytes)
        return downloaded
    }

    private fun installUpdate(context: Context) {
        if (store.state.value !is SystemUpdateState.Downloaded) return
        val file = downloadedApkFile?.takeIf { it.isFile } ?: return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        context.startActivity(intent)
    }
}
