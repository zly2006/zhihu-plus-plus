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

import com.github.zly2006.zhihu.util.DisplayFailure
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.fail

class UpdateDownloadSafetyTest {
    private val officialAsset = GithubAsset(
        name = "zhihu++-lite.apk",
        contentType = "application/octet-stream",
        browserDownloadUrl = "https://github.com/zly2006/zhihu-plus-plus/releases/download/v2.0.0/zhihu%2B%2B-lite.apk",
        size = 8,
    )

    @Test
    fun assetFromAnotherRepositoryNeverStartsDownloading() = runTest {
        val untrusted = officialAsset.copy(browserDownloadUrl = officialAsset.browserDownloadUrl.replace("/zly2006/", "/unrelated-owner/"))
        assertFailsWith<DisplayFailure> { GithubRelease(assets = listOf(untrusted)).extractAndroidDownloadInfo(isLiteVariant = true) }

        val client = HttpClient(MockEngine) {
            engine { addHandler { fail("Untrusted asset made an HTTP request") } }
        }
        try {
            assertFailsWith<IllegalArgumentException> {
                downloadReleaseAsset(client, untrusted) { _, _ -> fail("Untrusted asset wrote bytes") }
            }
        } finally {
            client.close()
        }
    }

    @Test
    fun releaseWithOlderApkCannotStartDownloading() = runTest {
        val mixed = Json.encodeToString(GithubRelease(tagName = "v2.1.0", assets = listOf(officialAsset)))
        val sources = setOf(ZHIHU_PLUS_PLUS_REDEN_LATEST_RELEASE_URL, ZHIHU_PLUS_PLUS_GITHUB_LATEST_RELEASE_URL)
        val engine = MockEngine { request ->
            if (request.url.toString() !in sources) fail("The v2.0.0 APK was requested for v2.1.0")
            respond(mixed, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }
        try {
            withUpdateHttpClient(engine) { client ->
                assertFailsWith<DisplayFailure> {
                    val release = fetchLatestZhihuRelease(client, githubToken = null)
                    val apk = release.extractAndroidDownloadInfo(isLiteVariant = true)
                    downloadReleaseAsset(client, checkNotNull(apk.asset)) { _, _ -> fail("Older APK wrote bytes") }
                }
            }
        } finally {
            engine.close()
        }
    }

    @Test
    fun truncatedAssetCannotCompleteDownload() = runTest {
        val partial = "partial"
        val client = HttpClient(MockEngine) {
            engine {
                addHandler { respond(partial, headers = headersOf(HttpHeaders.ContentType, "application/octet-stream")) }
            }
        }
        try {
            var staged = 0
            assertFailsWith<IllegalStateException> {
                downloadReleaseAsset(client, officialAsset) { _, count -> staged += count }
            }
            assertEquals(partial.length, staged)
        } finally {
            client.close()
        }
    }
}
