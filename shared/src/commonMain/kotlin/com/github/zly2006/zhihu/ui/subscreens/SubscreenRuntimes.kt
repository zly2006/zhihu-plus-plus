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

package com.github.zly2006.zhihu.ui.subscreens

import androidx.compose.runtime.Composable
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.ui.TtsState
import com.github.zly2006.zhihu.updater.SemanticVersion
import com.github.zly2006.zhihu.updater.extractGithubReleaseNotes
import com.github.zly2006.zhihu.updater.fetchLatestZhihuRelease
import com.github.zly2006.zhihu.updater.fetchNightlyZhihuRelease
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

expect val isWebViewCustomFontSupported: Boolean

@Composable
expect fun WebViewCustomFontSettings(
    customFontName: String?,
    onCustomFontNameChange: (String?) -> Unit,
)

sealed interface SystemUpdateState {
    data object NoUpdate : SystemUpdateState

    data object Checking : SystemUpdateState

    data object Latest : SystemUpdateState

    data class UpdateAvailable(
        val version: String,
        val isNightly: Boolean,
        val releaseNotes: String?,
        val downloadUrl: String,
        val cnDownloadUrl: String?,
    ) : SystemUpdateState

    data object Downloading : SystemUpdateState

    data object Downloaded : SystemUpdateState

    data class Error(
        val message: String,
    ) : SystemUpdateState
}

interface SystemUpdateController {
    val state: StateFlow<SystemUpdateState>
    val isApkInstallSupported: Boolean

    suspend fun checkForUpdate()

    fun skipVersion(version: String)

    suspend fun downloadUpdate(url: String)

    suspend fun installDownloadedUpdate()

    fun resetState()

    fun setError(message: String)
}

@Composable
expect fun rememberSystemUpdateController(): SystemUpdateController

internal class ExternalSystemUpdateController(
    override val state: MutableStateFlow<SystemUpdateState>,
    private val settings: SettingsStore,
    private val currentVersionProvider: () -> String,
    private val httpClientProvider: () -> HttpClient,
    private val openExternalUrl: (String) -> Unit,
) : SystemUpdateController {
    override val isApkInstallSupported: Boolean = false

    override suspend fun checkForUpdate() {
        val githubToken = settings.getStringOrNull("githubToken")?.takeIf { it.isNotBlank() }
        val checkNightly = settings.getBoolean("checkNightlyUpdates", false)
        val skippedVersion = settings.getStringOrNull(PREF_SKIPPED_VERSION)
        val client = httpClientProvider()
        try {
            state.value = SystemUpdateState.Checking
            val currentVersion = SemanticVersion.fromString(currentVersionProvider())
            var latestResponse = fetchLatestZhihuRelease(client, githubToken)
            var latestVersion = latestResponse.tagName.takeIf { it.isNotBlank() }?.let(SemanticVersion::fromString)
            var isNightly = false
            var releaseNotes = latestResponse.body?.let(::extractGithubReleaseNotes)

            if (checkNightly) {
                try {
                    val nightlyResponse = fetchNightlyZhihuRelease(client, githubToken)
                    if (nightlyResponse.tagName == "nightly") {
                        latestResponse = nightlyResponse
                        latestVersion = SemanticVersion(
                            allComponents = listOf(999, 0, 0),
                            preRelease = "nightly",
                            build = "",
                        )
                        isNightly = true
                        releaseNotes = nightlyResponse.body?.let(::extractGithubReleaseNotes)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // Stable release metadata remains usable when the optional nightly lookup fails.
                }
            }

            val version = latestVersion
            if (version != null && version > currentVersion) {
                val versionString = version.toString()
                if (skippedVersion != versionString) {
                    state.value = SystemUpdateState.UpdateAvailable(
                        version = versionString,
                        isNightly = isNightly,
                        releaseNotes = releaseNotes,
                        downloadUrl = latestResponse.htmlUrl ?: latestResponse.assets
                            .firstOrNull()
                            ?.browserDownloadUrl
                            .orEmpty(),
                        cnDownloadUrl = latestResponse.assets.firstOrNull()?.cnDownloadUrl,
                    )
                } else {
                    state.value = SystemUpdateState.Latest
                }
            } else {
                state.value = SystemUpdateState.Latest
            }
        } catch (error: CancellationException) {
            state.value = SystemUpdateState.NoUpdate
            throw error
        } catch (error: Exception) {
            state.value = SystemUpdateState.Error(error.message ?: "Unknown error")
        }
    }

    override fun skipVersion(version: String) {
        settings.putString(PREF_SKIPPED_VERSION, version)
        state.value = SystemUpdateState.Latest
    }

    override suspend fun downloadUpdate(url: String) {
        try {
            require(url.isNotBlank()) { "下载链接为空" }
            openExternalUrl(url)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            state.value = SystemUpdateState.Error(error.message ?: "无法打开浏览器")
        }
    }

    override suspend fun installDownloadedUpdate() {
        state.value = SystemUpdateState.Error("$platformName 暂不支持 APK 更新安装")
    }

    override fun resetState() {
        state.value = SystemUpdateState.NoUpdate
    }

    override fun setError(message: String) {
        state.value = SystemUpdateState.Error(message)
    }

    private companion object {
        const val PREF_SKIPPED_VERSION = "skippedVersion"
    }
}

data class DeveloperInfoSnapshot(
    val networkStatus: String = "网络状态：未知",
    val powerSaveModeText: String? = null,
    val continuousUsageDurationMs: Long = 0L,
    val ttsState: TtsState = TtsState.Uninitialized,
    val currentTtsEngineLabel: String = "未初始化",
    val availableTtsEngineLabels: List<String> = emptyList(),
)

@Composable
expect fun rememberDeveloperInfo(): DeveloperInfoSnapshot
