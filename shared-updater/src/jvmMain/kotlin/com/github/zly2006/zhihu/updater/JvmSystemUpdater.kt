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

import androidx.compose.runtime.Composable
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.desktopVersionName
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

internal val desktopSystemUpdateState = MutableStateFlow<SystemUpdateState>(SystemUpdateState.NoUpdate)
private val desktopDownload = SystemUpdateDownload(desktopSystemUpdateState, Dispatchers.IO)
private var desktopDownloadedFile: File? = null

@Composable
actual fun rememberSystemUpdateState(): StateFlow<SystemUpdateState> = desktopSystemUpdateState

@Composable
actual fun rememberSystemUpdateChecker(auto: Boolean): suspend () -> Unit {
    val settings = rememberSettingsStore()
    val accountStore = rememberZhihuAccountStore()
    return {
        checkSystemReleaseUpdate(
            engine = accountStore.engine,
            state = desktopSystemUpdateState,
            currentVersionName = desktopVersionName(),
            settings = settings,
            auto = auto,
            selectAsset = { release ->
                val os = System.getProperty("os.name").let {
                    when {
                        it.startsWith("Windows", ignoreCase = true) -> "Windows"
                        it.startsWith("Mac", ignoreCase = true) -> "macOS"
                        it.startsWith("Linux", ignoreCase = true) -> "Linux"
                        else -> it
                    }
                }
                release.assetFor(os, System.getProperty("os.arch"), nativeHost = false)
            },
        )
    }
}

@Composable
actual fun rememberSystemUpdateVersionSkipper(): (String) -> Unit {
    val settings = rememberSettingsStore()
    return { version -> desktopDownload.skipAvailableVersion(settings, version) }
}

@Composable
actual fun rememberSystemUpdateDownloader(openDownloadPage: (String) -> Unit): suspend () -> Unit {
    val engine = rememberZhihuAccountStore().engine
    return {
        desktopDownload.start(openDownloadPage) { update ->
            val asset = checkNotNull(update.asset) { SettingsStrings.updateFileInvalid }
            var temporary: File? = null
            try {
                val directory = Files.createTempDirectory("zhihu-update-").toFile()
                val output = File(directory, asset.name)
                val partial = File(directory, "download.part")
                temporary = partial
                val hash = MessageDigest.getInstance("SHA-256")
                withUpdateHttpClient(engine) { client ->
                    partial.outputStream().use { stream ->
                        downloadReleaseAsset(client, asset) { bytes, count ->
                            stream.write(bytes, 0, count)
                            hash.update(bytes, 0, count)
                        }
                    }
                }
                asset.verifySha256(hash.digest().toHexString())
                currentCoroutineContext().ensureActive()
                Files.move(partial.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE)
                desktopDownloadedFile = output
                output.absolutePath
            } finally {
                temporary?.delete()
                temporary?.parentFile?.delete()
            }
        }
    }
}

@Composable
actual fun rememberDownloadedSystemUpdateInstaller(): suspend () -> Unit = {
    desktopDownload.deliverDownloaded(desktopDownloadedFile?.takeIf { it.isFile }) { file, update ->
        // 只展示真实下载位置，安装、替换和执行交给用户及系统，不自动运行下载的程序。
        withContext(Dispatchers.IO) { Desktop.getDesktop().open(file.parentFile) }
        SystemUpdateState.Downloaded(update, file.absolutePath)
    }
}

@Composable
actual fun rememberSystemUpdateCanceller(): () -> Unit = desktopDownload::cancel

@Composable
actual fun rememberWebAppCacheAction(): suspend (WebAppCacheAction) -> Unit = { error("Web cache is unavailable on $platformName") }

actual fun resetSystemUpdateState() = desktopDownload.reset()

actual fun setSystemUpdateError(message: String, step: UpdateStep) = desktopDownload.reportFailure(message, step)

actual val isApkUpdateInstallSupported: Boolean = false
