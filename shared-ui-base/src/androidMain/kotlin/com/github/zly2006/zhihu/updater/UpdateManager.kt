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
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.platform.androidSettingsStore
import com.github.zly2006.zhihu.platform.isLiteVariant
import com.github.zly2006.zhihu.ui.ReaderDisplayFailure
import com.github.zly2006.zhihu.ui.subscreens.SystemUpdateDownload
import com.github.zly2006.zhihu.ui.subscreens.SystemUpdateState
import com.github.zly2006.zhihu.ui.subscreens.runUpdateCheck
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.security.MessageDigest

object UpdateManager {
    private const val PREF_SKIPPED_VERSION = "skippedVersion"
    private const val PREF_LAST_UPDATE_CHECK = "lastUpdateCheck"

    private val updateState = MutableStateFlow<SystemUpdateState>(SystemUpdateState.NoUpdate)
    val state = updateState.asStateFlow()
    internal val download = SystemUpdateDownload(updateState, Dispatchers.IO)

    private fun getGitHubToken(context: Context): String? = androidSettingsStore(context).getStringOrNull("githubToken")?.takeIf { it.isNotBlank() }

    private fun Context.versionName(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName
    }.getOrNull() ?: "0.0.0"

    private fun Context.updateApkFile() = File(applicationContext.cacheDir, "update.apk")

    fun skipVersion(context: Context, version: String) {
        val before = updateState.value
        if (before !is SystemUpdateState.UpdateAvailable) return
        androidSettingsStore(context).putString(PREF_SKIPPED_VERSION, version)
        updateState.compareAndSet(before, SystemUpdateState.NoUpdate)
    }

    private fun shouldPerformAutoCheck(context: Context): Boolean {
        val settings = androidSettingsStore(context)
        return (System.currentTimeMillis() - settings.getLong(PREF_LAST_UPDATE_CHECK, 0)) >= SYSTEM_UPDATE_AUTO_CHECK_INTERVAL_MILLIS
    }

    suspend fun autoCheckForUpdate(context: Context, engine: HttpClientEngine): Boolean {
        if (!androidSettingsStore(context).getBoolean(AUTO_CHECK_UPDATES_PREFERENCE_KEY, false)) return false
        if (!shouldPerformAutoCheck(context) && getGitHubToken(context) == null) return false
        Log.i("UpdateManager", "Performing auto update check")
        runUpdateCheck(
            context,
            engine,
            auto = true,
        )
        return updateState.value is SystemUpdateState.UpdateAvailable
    }

    suspend fun checkForUpdate(context: Context, engine: HttpClientEngine) = runUpdateCheck(
        context,
        engine,
        auto = false,
    )

    private suspend fun runUpdateCheck(
        context: Context,
        engine: HttpClientEngine,
        auto: Boolean,
    ) {
        updateState.runUpdateCheck(auto) {
            val settings = androidSettingsStore(context)
            val checkNightly = !auto && settings.getBoolean("checkNightlyUpdates", false)
            val skippedVersion = if (auto) settings.getStringOrNull(PREF_SKIPPED_VERSION) else null
            settings.putLong(PREF_LAST_UPDATE_CHECK, System.currentTimeMillis())
            val update = withUpdateHttpClient(engine) { client -> findUpdate(context, client, checkNightly) }
            when {
                update == null -> SystemUpdateState.Latest
                update.version == skippedVersion -> SystemUpdateState.NoUpdate
                else -> update
            }
        }
    }

    private suspend fun findUpdate(context: Context, client: HttpClient, checkNightly: Boolean): SystemUpdateState.UpdateAvailable? {
        val currentVersion = SemanticVersion.fromString(context.versionName())
        val token = getGitHubToken(context)
        var release = fetchLatestZhihuRelease(client, token)
        var version = release.tagName.takeIf { it.isNotBlank() }?.let(SemanticVersion::fromString)
        var isNightly = false
        var downloadInfo: AndroidReleaseDownloadInfo? = null
        if (checkNightly) {
            try {
                val nightly = fetchNightlyZhihuRelease(client, token)
                if (nightly.tagName == "nightly") {
                    downloadInfo = nightly.extractAndroidDownloadInfo(isLiteVariant)
                    release = nightly
                    version = SemanticVersion(allComponents = listOf(999, 0, 0), preRelease = "nightly", build = "")
                    isNightly = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Nightly 查不到或没有安装包时，整体沿用正式版的结果，不把 Nightly 版本号和正式版链接拼在一起。
                Log.e("UpdateManager", "Failed to check nightly release", e)
            }
        }
        if (version == null || version <= currentVersion) return null
        val info = downloadInfo ?: release.extractAndroidDownloadInfo(isLiteVariant)
        return SystemUpdateState.UpdateAvailable(
            version = version.toString(),
            isNightly = isNightly,
            releaseNotes = release.body?.let(::extractGithubReleaseNotes),
            downloadUrl = info.browserDownloadUrl,
            cnDownloadUrl = info.cnDownloadUrl,
            opensExternally = info.opensExternally,
            asset = info.asset,
        )
    }

    fun downloadUpdate(context: Context, engine: HttpClientEngine, openDownloadPage: (String) -> Unit) {
        download.start(openDownloadPage) { update ->
            val apkFile = context.updateApkFile()
            val tempFile = File(apkFile.parentFile, "${apkFile.name}.tmp")
            try {
                val asset = checkNotNull(update.asset) { SettingsStrings.updateFileInvalid }
                check(
                    asset.name == "zhihu++-${if (isLiteVariant) "lite" else "full"}.apk" &&
                        asset.browserDownloadUrl == update.downloadUrl,
                ) { SettingsStrings.updateFileInvalid }
                val hash = MessageDigest.getInstance("SHA-256")
                withUpdateHttpClient(engine) { client ->
                    tempFile.outputStream().use { output ->
                        downloadReleaseAsset(client, asset) { bytes, count ->
                            output.write(bytes, 0, count)
                            hash.update(bytes, 0, count)
                        }
                    }
                }
                asset.verifySha256(hash.digest().toHexString())
                currentCoroutineContext().ensureActive()
                check(context.packageManager.getPackageArchiveInfo(tempFile.absolutePath, 0)?.packageName == context.packageName) {
                    SettingsStrings.updateFileInvalid
                }
                currentCoroutineContext().ensureActive()
                if (!tempFile.renameTo(apkFile)) throw ReaderDisplayFailure("无法保存安装包") { ReaderStrings.apkSaveFailed }
                null
            } finally {
                tempFile.delete()
            }
        }
    }

    fun installUpdate(context: Context) {
        val update = when (val state = updateState.value) {
            is SystemUpdateState.Downloaded -> state.update
            is SystemUpdateState.Error if (state.retryStep == UpdateStep.Install) -> state.update
            else -> null
        } ?: return
        val apkFile = context.updateApkFile()
        if (!apkFile.isFile) {
            updateState.value = SystemUpdateState.Error({ ReaderStrings.apkMissing }, UpdateStep.Download, update)
            return
        }
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", apkFile)
            context.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                },
            )
            updateState.value = SystemUpdateState.Downloaded(update)
        } catch (e: Exception) {
            Log.e("UpdateManager", "Failed to start installer", e)
            updateState.value = SystemUpdateState.Error({ describeUpdateFailure(e) }, UpdateStep.Install, update)
        }
    }
}
