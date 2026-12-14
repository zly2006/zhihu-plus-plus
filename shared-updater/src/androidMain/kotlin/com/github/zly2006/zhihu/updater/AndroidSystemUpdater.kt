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
import androidx.compose.ui.platform.LocalContext
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import kotlinx.coroutines.flow.StateFlow

@Composable
actual fun rememberSystemUpdateState(): StateFlow<SystemUpdateState> = UpdateManager.state

@Composable
actual fun rememberSystemUpdateChecker(auto: Boolean): suspend () -> Unit {
    val context = LocalContext.current
    val accountStore = rememberZhihuAccountStore()
    return {
        if (auto) UpdateManager.autoCheckForUpdate(context, accountStore.engine) else UpdateManager.checkForUpdate(context, accountStore.engine)
    }
}

@Composable
actual fun rememberSystemUpdateVersionSkipper(): (String) -> Unit {
    val context = LocalContext.current
    return { version -> UpdateManager.skipVersion(context, version) }
}

@Composable
actual fun rememberSystemUpdateDownloader(openDownloadPage: (String) -> Unit): suspend () -> Unit {
    val context = LocalContext.current
    val accountStore = rememberZhihuAccountStore()
    return { UpdateManager.downloadUpdate(context, accountStore.engine, openDownloadPage) }
}

@Composable
actual fun rememberDownloadedSystemUpdateInstaller(): suspend () -> Unit {
    val context = LocalContext.current
    return { UpdateManager.installUpdate(context) }
}

actual fun resetSystemUpdateState() = UpdateManager.download.reset()

@Composable
actual fun rememberSystemUpdateCanceller(): () -> Unit = UpdateManager.download::cancel

@Composable
actual fun rememberWebAppCacheAction(): suspend (WebAppCacheAction) -> Unit = { error("Web cache is unavailable on Android") }

actual fun setSystemUpdateError(message: String, step: UpdateStep) = UpdateManager.download.reportFailure(message, step)

actual val isApkUpdateInstallSupported: Boolean = true
