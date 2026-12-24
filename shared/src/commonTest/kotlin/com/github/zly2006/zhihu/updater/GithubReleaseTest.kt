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

import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.platform.MapSettingsStore
import com.github.zly2006.zhihu.ui.subscreens.SharedSystemUpdateStore
import com.github.zly2006.zhihu.ui.subscreens.SystemUpdateState
import com.github.zly2006.zhihu.ui.subscreens.formatUpdateDownloadText
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GithubReleaseTest {
    @Test
    fun fallsBackToQuarkLinkInOriginalBodyWithoutApk() {
        for (body in listOf(
            "夸克：https://pan.quark.cn/s/abc123\n## What's Changed\n修复问题",
            "[夸克下载](https://pan.quark.cn/s/abc123)",
            "<https://pan.quark.cn/s/abc123>",
        )) {
            val info = GithubRelease(body = body).extractDownloadInfo(ReleaseDownloadTarget.AndroidLite)
            assertEquals("https://pan.quark.cn/s/abc123", info.browserDownloadUrl)
            assertNull(info.cnDownloadUrl)
            assertTrue(info.opensExternally)
        }
    }

    @Test
    fun missingApkAndQuarkLinkFails() {
        assertFailsWith<IllegalStateException> {
            GithubRelease(body = "https://example.com/s/abc123").extractDownloadInfo(ReleaseDownloadTarget.AndroidLite)
        }
    }

    @Test
    fun apkKeepsPriorityAndVariantSelection() {
        val lite = GithubAsset("app-lite.apk", "application/vnd.android.package-archive", "https://example.com/lite.apk", "https://example.com/mirror")
        val full = lite.copy(name = "app-full.apk", browserDownloadUrl = "https://example.com/full.apk")
        val release = GithubRelease(body = "https://pan.quark.cn/s/abc123", assets = listOf(full, lite))
        assertEquals(
            ReleaseDownloadInfo(lite.browserDownloadUrl, lite.cnDownloadUrl),
            release.extractDownloadInfo(ReleaseDownloadTarget.AndroidLite),
        )
        assertEquals(
            ReleaseDownloadInfo(full.browserDownloadUrl, full.cnDownloadUrl),
            release.extractDownloadInfo(ReleaseDownloadTarget.AndroidFull),
        )
    }

    @Test
    fun desktopSelectsPlatformInstallerInsteadOfFirstMappingAsset() {
        // Regression test for https://github.com/zly2006/zhihu-plus-plus/issues/874
        val release = realisticMultiPlatformRelease(tagName = "0.32.2", htmlUrl = null)

        assertEquals(
            ReleaseDownloadInfo(
                browserDownloadUrl = "https://github.com/zly2006/zhihu-plus-plus/releases/download/0.32.2/zhihu++-desktop-windows-x64.msi",
                cnDownloadUrl = "https://cn.example/zhihu++-desktop-windows-x64.msi",
                opensExternally = true,
            ),
            release.extractDownloadInfo(ReleaseDownloadTarget.WindowsX64),
        )
        assertEquals(
            ReleaseDownloadInfo(
                browserDownloadUrl = "https://github.com/zly2006/zhihu-plus-plus/releases/download/0.32.2/zhihu++-desktop-linux-x64.AppImage",
                cnDownloadUrl = "https://cn.example/zhihu++-desktop-linux-x64.AppImage",
                opensExternally = true,
            ),
            release.extractDownloadInfo(ReleaseDownloadTarget.LinuxX64),
        )
        assertEquals(
            ReleaseDownloadInfo(
                browserDownloadUrl = "https://github.com/zly2006/zhihu-plus-plus/releases/download/0.32.2/zhihu++-desktop-macos-arm64.app.zip",
                cnDownloadUrl = "https://cn.example/zhihu++-desktop-macos-arm64.app.zip",
                opensExternally = true,
            ),
            release.extractDownloadInfo(ReleaseDownloadTarget.MacosArm64),
        )
        assertEquals(
            ReleaseDownloadInfo(
                browserDownloadUrl = "https://github.com/zly2006/zhihu-plus-plus/releases/download/0.32.2/zhihu++-lite.apk",
                cnDownloadUrl = "https://cn.example/zhihu++-lite.apk",
                opensExternally = false,
            ),
            release.extractDownloadInfo(ReleaseDownloadTarget.AndroidLite),
        )
    }

    @Test
    fun desktopFallsBackToReleasePageWhenNoMatchingAssetExists() {
        val mappingOnlyRelease = GithubRelease(
            tagName = "0.32.2",
            htmlUrl = null,
            assets = listOf(
                GithubAsset(
                    name = "mapping-lite.zip",
                    contentType = "application/zip",
                    browserDownloadUrl = "https://github.com/zly2006/zhihu-plus-plus/releases/download/0.32.2/mapping-lite.zip",
                    cnDownloadUrl = "https://cn.example/mapping-lite.zip",
                ),
            ),
        )

        for (target in listOf(
            ReleaseDownloadTarget.WindowsX64,
            ReleaseDownloadTarget.LinuxX64,
            ReleaseDownloadTarget.MacosArm64,
            ReleaseDownloadTarget.Other,
        )) {
            assertEquals(
                ReleaseDownloadInfo(
                    browserDownloadUrl = "https://github.com/zly2006/zhihu-plus-plus/releases/tag/0.32.2",
                    cnDownloadUrl = null,
                    opensExternally = true,
                ),
                mappingOnlyRelease.extractDownloadInfo(target),
            )
        }

        val multiPlatformRelease = realisticMultiPlatformRelease(
            tagName = "0.32.2",
            htmlUrl = "https://github.com/zly2006/zhihu-plus-plus/releases/tag/0.32.2",
        )
        assertEquals(
            ReleaseDownloadInfo(
                browserDownloadUrl = "https://github.com/zly2006/zhihu-plus-plus/releases/tag/0.32.2",
                cnDownloadUrl = null,
                opensExternally = true,
            ),
            multiPlatformRelease.extractDownloadInfo(ReleaseDownloadTarget.MacosX64),
        )
    }

    @Test
    fun resolvesDesktopReleaseTargetFromOsAndArch() {
        assertEquals(ReleaseDownloadTarget.WindowsX64, resolveDesktopReleaseTarget("Windows 11", "amd64"))
        assertEquals(ReleaseDownloadTarget.WindowsArm64, resolveDesktopReleaseTarget("Windows 11", "aarch64"))
        assertEquals(ReleaseDownloadTarget.LinuxX64, resolveDesktopReleaseTarget("Linux", "x86_64"))
        assertEquals(ReleaseDownloadTarget.LinuxArm64, resolveDesktopReleaseTarget("Linux", "aarch64"))
        assertEquals(ReleaseDownloadTarget.MacosArm64, resolveDesktopReleaseTarget("Mac OS X", "aarch64"))
        assertEquals(ReleaseDownloadTarget.MacosX64, resolveDesktopReleaseTarget("Mac OS X", "x86_64"))
        assertEquals(ReleaseDownloadTarget.Other, resolveDesktopReleaseTarget("FreeBSD", "amd64"))
    }

    @Test
    fun sharedStoreChecksWindowsMsiAndRespectsAutoCheckThrottleAndSkip() = runTest {
        var nowMillis = 1_700_000_000_000L
        val store = SharedSystemUpdateStore(nowMillisProvider = { nowMillis })
        val settings = MapSettingsStore(mutableMapOf())
        val releaseJson = ZhihuJson.json.encodeToString(
            GithubRelease.serializer(),
            realisticMultiPlatformRelease(tagName = "0.32.2", htmlUrl = null),
        )
        val client = mockReleaseClient(latestJson = releaseJson)
        try {
            assertTrue(
                store.autoCheckForUpdate(
                    settings = settings,
                    client = client,
                    currentVersionName = "0.32.1",
                    target = ReleaseDownloadTarget.WindowsX64,
                ),
            )
            val available = assertIs<SystemUpdateState.UpdateAvailable>(store.state.value)
            assertEquals("0.32.2", available.version)
            assertEquals(
                "https://github.com/zly2006/zhihu-plus-plus/releases/download/0.32.2/zhihu++-desktop-windows-x64.msi",
                available.downloadUrl,
            )
            assertEquals("https://cn.example/zhihu++-desktop-windows-x64.msi", available.cnDownloadUrl)
            assertTrue(available.opensExternally)

            // Auto check within 3 hours is throttled when no GitHub token is configured.
            store.resetState()
            nowMillis += 60_000L
            assertFalse(
                store.autoCheckForUpdate(
                    settings = settings,
                    client = client,
                    currentVersionName = "0.32.1",
                    target = ReleaseDownloadTarget.WindowsX64,
                ),
            )
            assertEquals(SystemUpdateState.NoUpdate, store.state.value)

            // Skipping hides future auto-check prompts, while manual check still surfaces the update.
            store.skipVersion(settings, "0.32.2")
            assertEquals(SystemUpdateState.Latest, store.state.value)
            nowMillis += SharedSystemUpdateStore.AUTO_CHECK_INTERVAL_MILLIS
            assertFalse(
                store.autoCheckForUpdate(
                    settings = settings,
                    client = client,
                    currentVersionName = "0.32.1",
                    target = ReleaseDownloadTarget.WindowsX64,
                ),
            )
            assertEquals(SystemUpdateState.Latest, store.state.value)

            assertTrue(
                store.checkForUpdate(
                    settings = settings,
                    client = client,
                    currentVersionName = "0.32.1",
                    target = ReleaseDownloadTarget.WindowsX64,
                ),
            )
            assertIs<SystemUpdateState.UpdateAvailable>(store.state.value)
        } finally {
            client.close()
        }
    }

    @Test
    fun sharedStoreFallsBackToStableWhenNightlyRequestFails() = runTest {
        val store = SharedSystemUpdateStore(nowMillisProvider = { 10_000_000L })
        val settings = MapSettingsStore(mutableMapOf(SharedSystemUpdateStore.PREF_CHECK_NIGHTLY to true))
        val releaseJson = ZhihuJson.json.encodeToString(
            GithubRelease.serializer(),
            realisticMultiPlatformRelease(tagName = "0.32.2", htmlUrl = null),
        )
        val client = mockReleaseClient(latestJson = releaseJson, nightlyStatus = HttpStatusCode.InternalServerError)
        try {
            assertTrue(
                store.checkForUpdate(
                    settings = settings,
                    client = client,
                    currentVersionName = "0.32.1",
                    target = ReleaseDownloadTarget.MacosArm64,
                ),
            )
            val available = assertIs<SystemUpdateState.UpdateAvailable>(store.state.value)
            assertFalse(available.isNightly)
            assertEquals("0.32.2", available.version)
            assertEquals(
                "https://github.com/zly2006/zhihu-plus-plus/releases/download/0.32.2/zhihu++-desktop-macos-arm64.app.zip",
                available.downloadUrl,
            )
        } finally {
            client.close()
        }
    }

    @Test
    fun downloadingStateComputesProgressAndFormatsButtonText() {
        val unknownEmpty = SystemUpdateState.Downloading()
        assertNull(unknownEmpty.progress)
        assertEquals("下载中...", formatUpdateDownloadText(unknownEmpty))

        val unknownPartial = SystemUpdateState.Downloading(downloadedBytes = (3.4 * 1024 * 1024).toLong(), totalBytes = null)
        assertNull(unknownPartial.progress)
        assertEquals("下载中 3.4 MB", formatUpdateDownloadText(unknownPartial))

        val start = SystemUpdateState.Downloading(downloadedBytes = 0L, totalBytes = 10_000L)
        assertEquals(0f, start.progress)
        assertEquals("下载中 0%", formatUpdateDownloadText(start))

        val halfway = SystemUpdateState.Downloading(downloadedBytes = 4_200L, totalBytes = 10_000L)
        assertEquals(0.42f, halfway.progress)
        assertEquals("下载中 42%", formatUpdateDownloadText(halfway))

        val overflow = SystemUpdateState.Downloading(downloadedBytes = 12_000L, totalBytes = 10_000L)
        assertEquals(1f, overflow.progress)
        assertEquals("下载中 100%", formatUpdateDownloadText(overflow))
    }

    @Test
    fun decodesGithubReleasePayload() {
        val release = ZhihuJson.json.decodeFromString<GithubRelease>(
            """
            {
              "tag_name": "1.2.3",
              "body": "changes",
              "assets": [
                {
                  "name": "release-notes.txt",
                  "content_type": "text/plain",
                  "browser_download_url": "https://github.com/example/release-notes.txt",
                  "cn_download_url": "https://example.cn/release-notes.txt"
                }
              ]
            }
            """.trimIndent(),
        )

        assertEquals("1.2.3", release.tagName)
        assertEquals("changes", release.body)
        assertEquals("release-notes.txt", release.assets.single().name)
        assertEquals("text/plain", release.assets.single().contentType)
        assertEquals("https://github.com/example/release-notes.txt", release.assets.single().browserDownloadUrl)
        assertEquals("https://example.cn/release-notes.txt", release.assets.single().cnDownloadUrl)
    }

    @Test
    fun extractsReleaseNotesBetweenGithubMarkers() {
        val notes = extractGithubReleaseNotes(
            """
            # Release

            ## What's Changed
            * Added shared updater logic
            * Fixed something

            **Full Changelog**: https://github.com/example/compare
            """.trimIndent(),
        )

        assertEquals("* Added shared updater logic\n* Fixed something", notes)
    }

    private fun realisticMultiPlatformRelease(
        tagName: String,
        htmlUrl: String?,
    ): GithubRelease {
        val base = "https://github.com/zly2006/zhihu-plus-plus/releases/download/$tagName"
        return GithubRelease(
            tagName = tagName,
            htmlUrl = htmlUrl,
            body = "## What's Changed\n* Fix desktop updater\n**Full Changelog**: https://github.com/zly2006/zhihu-plus-plus/compare",
            assets = listOf(
                GithubAsset("mapping-lite.zip", "application/zip", "$base/mapping-lite.zip", "https://cn.example/mapping-lite.zip"),
                GithubAsset(
                    "zhihu++-desktop-linux-x64.AppImage",
                    "application/octet-stream",
                    "$base/zhihu++-desktop-linux-x64.AppImage",
                    "https://cn.example/zhihu++-desktop-linux-x64.AppImage",
                ),
                GithubAsset(
                    "zhihu++-desktop-macos-arm64.app.zip",
                    "application/zip",
                    "$base/zhihu++-desktop-macos-arm64.app.zip",
                    "https://cn.example/zhihu++-desktop-macos-arm64.app.zip",
                ),
                GithubAsset(
                    "zhihu++-desktop-windows-x64.msi",
                    "application/x-msi",
                    "$base/zhihu++-desktop-windows-x64.msi",
                    "https://cn.example/zhihu++-desktop-windows-x64.msi",
                ),
                GithubAsset(
                    "zhihu++-full.apk",
                    "application/vnd.android.package-archive",
                    "$base/zhihu++-full.apk",
                    "https://cn.example/zhihu++-full.apk",
                ),
                GithubAsset(
                    "zhihu++-lite.apk",
                    "application/vnd.android.package-archive",
                    "$base/zhihu++-lite.apk",
                    "https://cn.example/zhihu++-lite.apk",
                ),
            ),
        )
    }

    private fun mockReleaseClient(
        latestJson: String,
        nightlyJson: String = "",
        nightlyStatus: HttpStatusCode = HttpStatusCode.OK,
    ): HttpClient = HttpClient(
        MockEngine { request ->
            val headers = headersOf(HttpHeaders.ContentType, "application/json")
            when (request.url.toString()) {
                ZHIHU_PLUS_PLUS_REDEN_LATEST_RELEASE_URL,
                ZHIHU_PLUS_PLUS_GITHUB_LATEST_RELEASE_URL,
                -> respond(latestJson, HttpStatusCode.OK, headers)
                ZHIHU_PLUS_PLUS_GITHUB_NIGHTLY_RELEASE_URL -> respond(nightlyJson, nightlyStatus, headers)
                else -> respond("", HttpStatusCode.NotFound, headers)
            }
        },
    ) {
        install(ContentNegotiation) {
            json(ZhihuJson.json)
        }
    }
}
