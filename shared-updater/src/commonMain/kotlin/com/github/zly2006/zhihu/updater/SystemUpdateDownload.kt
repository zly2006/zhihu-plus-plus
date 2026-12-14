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

import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.platform.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

/** 一次下载由进程持有。宿主负责校验和交付文件，清理临时文件后才允许下一次下载。 */
internal class SystemUpdateDownload(
    private val state: MutableStateFlow<SystemUpdateState>,
    dispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var job: Job? = null

    fun start(
        openPage: (String) -> Unit,
        save: suspend (SystemUpdateState.UpdateAvailable) -> String?,
    ) {
        val before = state.value
        if (before !is SystemUpdateState.UpdateAvailable && before !is SystemUpdateState.Error) return
        val update = before.pendingUpdate ?: return
        if (update.opensExternally) {
            try {
                openPage(update.downloadUrl)
                state.compareAndSet(before, update)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                state.compareAndSet(before, SystemUpdateState.Error({ describeUpdateFailure(error) }, UpdateStep.Download, update))
            }
            return
        }
        val downloading = SystemUpdateState.Downloading(update)
        if (!state.compareAndSet(before, downloading)) return
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                yield()
                val file = save(update)
                state.compareAndSet(downloading, SystemUpdateState.Downloaded(update, file))
            } catch (error: CancellationException) {
                state.compareAndSet(downloading, update)
                throw error
            } catch (error: Exception) {
                state.compareAndSet(downloading, SystemUpdateState.Error({ describeUpdateFailure(error) }, UpdateStep.Download, update))
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    fun reset() {
        val before = state.value
        if (before !is SystemUpdateState.Downloading && before != SystemUpdateState.Checking) {
            state.compareAndSet(before, SystemUpdateState.NoUpdate)
        }
    }

    fun skipAvailableVersion(settings: SettingsStore, version: String) {
        if (state.value is SystemUpdateState.UpdateAvailable) {
            settings.putString("skippedVersion", version)
            reset()
        }
    }

    suspend fun <T : Any> deliverDownloaded(
        file: T?,
        deliver: suspend (T, SystemUpdateState.UpdateAvailable) -> SystemUpdateState.Downloaded?,
    ) {
        val before = state.value
        if (before !is SystemUpdateState.Downloaded && !(before is SystemUpdateState.Error && before.retryStep == UpdateStep.Install)) return
        val update = before.pendingUpdate ?: return
        if (file == null) {
            state.compareAndSet(before, SystemUpdateState.Error({ SettingsStrings.updateFileMissing }, UpdateStep.Download, update))
            return
        }
        try {
            deliver(file, update)?.let { delivered -> state.compareAndSet(before, delivered) }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            state.compareAndSet(before, SystemUpdateState.Error({ describeUpdateFailure(error) }, UpdateStep.Install, update))
        }
    }

    fun reportFailure(message: String, step: UpdateStep) {
        val before = state.value
        if (before !is SystemUpdateState.Downloading) {
            state.compareAndSet(before, SystemUpdateState.Error(message, step, before.pendingUpdate))
        }
    }
}
