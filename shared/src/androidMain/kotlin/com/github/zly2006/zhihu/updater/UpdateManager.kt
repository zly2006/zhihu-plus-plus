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
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI

object UpdateManager {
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
            store.setState(SystemUpdateState.Downloading)

            val file = withContext(Dispatchers.IO) {
                val apkFile = File(context.cacheDir, "update.apk")
                URI(downloadUrl)
                    .toURL()
                    .openConnection()
                    .getInputStream()
                    .use { input -> apkFile.outputStream().use { output -> input.copyTo(output) } }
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
