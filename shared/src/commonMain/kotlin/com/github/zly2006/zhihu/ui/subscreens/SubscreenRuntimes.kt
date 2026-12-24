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
import com.github.zly2006.zhihu.updater.ReleaseDownloadTarget
import com.github.zly2006.zhihu.updater.SemanticVersion
import com.github.zly2006.zhihu.updater.extractDownloadInfo
import com.github.zly2006.zhihu.updater.extractGithubReleaseNotes
import com.github.zly2006.zhihu.updater.fetchLatestZhihuRelease
import com.github.zly2006.zhihu.updater.fetchNightlyZhihuRelease
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Clock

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
        val opensExternally: Boolean = false,
    ) : SystemUpdateState

    data class Downloading(
        val downloadedBytes: Long = 0L,
        val totalBytes: Long? = null,
    ) : SystemUpdateState {
        val progress: Float?
            get() = totalBytes?.takeIf { it > 0L }?.let { (downloadedBytes.toFloat() / it).coerceIn(0f, 1f) }
    }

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

internal class SharedSystemUpdateStore(
    private val nowMillisProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val _state = MutableStateFlow<SystemUpdateState>(SystemUpdateState.NoUpdate)
    val state: StateFlow<SystemUpdateState> = _state.asStateFlow()

    fun setState(newState: SystemUpdateState) {
        _state.value = newState
    }

    fun resetState() {
        _state.value = SystemUpdateState.NoUpdate
    }

    fun setError(message: String) {
        _state.value = SystemUpdateState.Error(message)
    }

    fun skipVersion(
        settings: SettingsStore,
        version: String,
    ) {
        settings.putString(PREF_SKIPPED_VERSION, version)
        _state.value = SystemUpdateState.Latest
    }

    fun controller(
        settings: SettingsStore,
        target: ReleaseDownloadTarget,
        currentVersionProvider: () -> String,
        httpClientProvider: () -> HttpClient,
        isApkInstallSupported: Boolean = false,
        onDownload: suspend (url: String) -> Unit,
        onInstall: suspend () -> Unit = { setError("$platformName 暂不支持 APK 更新安装") },
    ): SystemUpdateController = object : SystemUpdateController {
        override val state: StateFlow<SystemUpdateState> = this@SharedSystemUpdateStore.state
        override val isApkInstallSupported: Boolean = isApkInstallSupported

        override suspend fun checkForUpdate() {
            this@SharedSystemUpdateStore.checkForUpdate(
                settings = settings,
                client = httpClientProvider(),
                currentVersionName = currentVersionProvider(),
                target = target,
            )
        }

        override fun skipVersion(version: String) = this@SharedSystemUpdateStore.skipVersion(settings, version)

        override suspend fun downloadUpdate(url: String) = onDownload(url)

        override suspend fun installDownloadedUpdate() = onInstall()

        override fun resetState() = this@SharedSystemUpdateStore.resetState()

        override fun setError(message: String) = this@SharedSystemUpdateStore.setError(message)
    }

    fun externalController(
        settings: SettingsStore,
        target: ReleaseDownloadTarget,
        currentVersionProvider: () -> String,
        httpClientProvider: () -> HttpClient,
        openExternalUrl: (String) -> Unit,
    ): SystemUpdateController = controller(
        settings = settings,
        target = target,
        currentVersionProvider = currentVersionProvider,
        httpClientProvider = httpClientProvider,
        onDownload = { url ->
            try {
                require(url.isNotBlank()) { "下载链接为空" }
                openExternalUrl(url)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                setError(error.message ?: "无法打开浏览器")
            }
        },
    )

    suspend fun autoCheckForUpdate(
        settings: SettingsStore,
        client: HttpClient,
        currentVersionName: String,
        target: ReleaseDownloadTarget,
    ): Boolean {
        val githubToken = settings.githubTokenOrNull()
        val lastCheckMillis = settings.getLong(PREF_LAST_UPDATE_CHECK, 0L)
        if (lastCheckMillis > 0L && nowMillisProvider() - lastCheckMillis < AUTO_CHECK_INTERVAL_MILLIS && githubToken == null) {
            return false
        }
        return checkForUpdate(
            settings = settings,
            client = client,
            currentVersionName = currentVersionName,
            target = target,
            checkNightly = false,
            respectSkippedVersion = true,
        )
    }

    suspend fun checkForUpdate(
        settings: SettingsStore,
        client: HttpClient,
        currentVersionName: String,
        target: ReleaseDownloadTarget,
        checkNightly: Boolean = settings.getBoolean(PREF_CHECK_NIGHTLY, false),
        respectSkippedVersion: Boolean = false,
    ): Boolean {
        val githubToken = settings.githubTokenOrNull()
        val skippedVersion = if (respectSkippedVersion) settings.getStringOrNull(PREF_SKIPPED_VERSION) else null
        try {
            _state.value = SystemUpdateState.Checking
            settings.putLong(PREF_LAST_UPDATE_CHECK, nowMillisProvider())

            val currentVersion = SemanticVersion.fromString(currentVersionName)
            var activeResponse = fetchLatestZhihuRelease(client, githubToken)
            var latestVersion = activeResponse.tagName.takeIf { it.isNotBlank() }?.let(SemanticVersion::fromString)
            var isNightly = false
            var releaseNotes = activeResponse.body?.let(::extractGithubReleaseNotes)

            if (checkNightly) {
                try {
                    val nightlyResponse = fetchNightlyZhihuRelease(client, githubToken)
                    if (nightlyResponse.tagName == "nightly") {
                        activeResponse = nightlyResponse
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
                    val downloadInfo = activeResponse.extractDownloadInfo(target)
                    _state.value = SystemUpdateState.UpdateAvailable(
                        version = versionString,
                        isNightly = isNightly,
                        releaseNotes = releaseNotes,
                        downloadUrl = downloadInfo.browserDownloadUrl,
                        cnDownloadUrl = downloadInfo.cnDownloadUrl,
                        opensExternally = downloadInfo.opensExternally,
                    )
                    return true
                }
            }
            _state.value = SystemUpdateState.Latest
            return false
        } catch (error: CancellationException) {
            _state.value = SystemUpdateState.NoUpdate
            throw error
        } catch (error: Exception) {
            _state.value = SystemUpdateState.Error(error.message ?: "Unknown error")
            return false
        }
    }

    private fun SettingsStore.githubTokenOrNull(): String? = getStringOrNull(PREF_GITHUB_TOKEN)?.takeIf { it.isNotBlank() }

    companion object {
        internal const val AUTO_CHECK_INTERVAL_MILLIS = 3 * 60 * 60 * 1000L
        internal const val PREF_GITHUB_TOKEN = "githubToken"
        internal const val PREF_CHECK_NIGHTLY = "checkNightlyUpdates"
        internal const val PREF_SKIPPED_VERSION = "skippedVersion"
        internal const val PREF_LAST_UPDATE_CHECK = "lastUpdateCheck"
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
