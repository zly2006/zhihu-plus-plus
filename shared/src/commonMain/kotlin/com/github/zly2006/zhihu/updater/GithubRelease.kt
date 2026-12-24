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

import com.github.zly2006.zhihu.util.raiseForStatus
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.http.HttpHeaders
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val ZHIHU_PLUS_PLUS_GITHUB_RELEASES_PAGE_URL = "https://github.com/zly2006/zhihu-plus-plus/releases"
const val ZHIHU_PLUS_PLUS_GITHUB_LATEST_RELEASE_URL = "https://api.github.com/repos/zly2006/zhihu-plus-plus/releases/latest"
const val ZHIHU_PLUS_PLUS_REDEN_LATEST_RELEASE_URL = "https://redenmc.com/api/zhihu/releases/latest"
const val ZHIHU_PLUS_PLUS_GITHUB_NIGHTLY_RELEASE_URL = "https://api.github.com/repos/zly2006/zhihu-plus-plus/releases/tags/nightly"

@Serializable
data class GithubRelease(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String? = null,
    val body: String? = null,
    val assets: List<GithubAsset> = emptyList(),
)

@Serializable
data class GithubAsset(
    val name: String,
    @SerialName("content_type") val contentType: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    @SerialName("cn_download_url") val cnDownloadUrl: String? = null,
)

fun extractGithubReleaseNotes(body: String): String = body
    .replace("\r\n", "\n")
    .substringAfter("## What's Changed\n")
    .substringBefore("\n**Full Changelog**:")
    .trimEnd('\n')

suspend fun fetchLatestZhihuRelease(
    client: HttpClient,
    githubToken: String?,
): GithubRelease = runCatching {
    client.get(ZHIHU_PLUS_PLUS_REDEN_LATEST_RELEASE_URL).raiseForStatus().body<GithubRelease>()
}.getOrNull() ?: client
    .get(ZHIHU_PLUS_PLUS_GITHUB_LATEST_RELEASE_URL) {
        githubToken?.let { token ->
            headers {
                append(HttpHeaders.Authorization, "Bearer $token")
            }
        }
    }.raiseForStatus()
    .body<GithubRelease>()

suspend fun fetchNightlyZhihuRelease(
    client: HttpClient,
    githubToken: String?,
): GithubRelease = client
    .get(ZHIHU_PLUS_PLUS_GITHUB_NIGHTLY_RELEASE_URL) {
        githubToken?.let { token ->
            headers {
                append(HttpHeaders.Authorization, "Bearer $token")
            }
        }
    }.raiseForStatus()
    .body<GithubRelease>()

internal enum class ReleaseDownloadTarget {
    AndroidFull,
    AndroidLite,
    WindowsX64,
    WindowsArm64,
    LinuxX64,
    LinuxArm64,
    MacosArm64,
    MacosX64,
    Other,
}

internal data class ReleaseDownloadInfo(
    val browserDownloadUrl: String,
    val cnDownloadUrl: String? = null,
    val opensExternally: Boolean = false,
)

internal fun resolveDesktopReleaseTarget(
    osName: String,
    osArch: String,
): ReleaseDownloadTarget {
    val normalizedOs = osName.lowercase()
    val isArm64 = osArch.lowercase().let { it.contains("aarch64") || it.contains("arm64") }
    return when {
        normalizedOs.contains("win") -> if (isArm64) ReleaseDownloadTarget.WindowsArm64 else ReleaseDownloadTarget.WindowsX64
        normalizedOs.contains("mac") || normalizedOs.contains("darwin") ->
            if (isArm64) ReleaseDownloadTarget.MacosArm64 else ReleaseDownloadTarget.MacosX64
        normalizedOs.contains("linux") -> if (isArm64) ReleaseDownloadTarget.LinuxArm64 else ReleaseDownloadTarget.LinuxX64
        else -> ReleaseDownloadTarget.Other
    }
}

internal fun GithubRelease.extractDownloadInfo(target: ReleaseDownloadTarget): ReleaseDownloadInfo =
    when (target) {
        ReleaseDownloadTarget.AndroidLite -> extractAndroidDownloadInfo(isLiteVariant = true)
        ReleaseDownloadTarget.AndroidFull -> extractAndroidDownloadInfo(isLiteVariant = false)
        ReleaseDownloadTarget.WindowsX64 -> extractExternalDownloadInfo(
            assets.findBySuffixAndArch(listOf(".msi", ".exe"), X64_ARCH_TOKENS, ARM64_ARCH_TOKENS),
        )
        ReleaseDownloadTarget.WindowsArm64 -> extractExternalDownloadInfo(
            assets.findBySuffixAndArch(listOf(".msi", ".exe"), ARM64_ARCH_TOKENS, emptyList()),
        )
        ReleaseDownloadTarget.LinuxX64 -> extractExternalDownloadInfo(
            assets.findBySuffixAndArch(listOf(".appimage"), X64_ARCH_TOKENS, ARM64_ARCH_TOKENS),
        )
        ReleaseDownloadTarget.LinuxArm64 -> extractExternalDownloadInfo(
            assets.findBySuffixAndArch(listOf(".appimage"), ARM64_ARCH_TOKENS, X64_ARCH_TOKENS),
        )
        ReleaseDownloadTarget.MacosArm64 -> extractExternalDownloadInfo(
            assets.findBySuffixAndArch(listOf(".app.zip", ".dmg"), ARM64_ARCH_TOKENS, MACOS_X64_ARCH_TOKENS),
        )
        ReleaseDownloadTarget.MacosX64 -> extractExternalDownloadInfo(
            assets.findBySuffixAndArch(listOf(".app.zip", ".dmg"), MACOS_X64_ARCH_TOKENS, ARM64_ARCH_TOKENS),
        )
        ReleaseDownloadTarget.Other -> extractExternalDownloadInfo(asset = null)
    }

private fun GithubRelease.extractAndroidDownloadInfo(isLiteVariant: Boolean): ReleaseDownloadInfo {
    val apkAssets = assets.filter {
        it.contentType == "application/vnd.android.package-archive" || it.name.endsWith(".apk", ignoreCase = true)
    }
    val variant = if (isLiteVariant) "lite" else "full"
    val selectedAsset = apkAssets.firstOrNull { it.name.contains(variant, ignoreCase = true) } ?: apkAssets.firstOrNull()
    if (selectedAsset != null) {
        return ReleaseDownloadInfo(
            browserDownloadUrl = selectedAsset.browserDownloadUrl,
            cnDownloadUrl = selectedAsset.cnDownloadUrl?.takeIf { it.isNotBlank() },
        )
    }
    val quarkUrl = Regex("""https://pan\.quark\.cn/s/[A-Za-z0-9_-]+(?:\?[A-Za-z0-9._~%!$&*+,;=:@/?-]+)?""")
        .find(body.orEmpty())
        ?.value
        ?: error("发布中未找到 APK 或夸克网盘下载链接")
    return ReleaseDownloadInfo(browserDownloadUrl = quarkUrl, opensExternally = true)
}

private fun GithubRelease.extractExternalDownloadInfo(asset: GithubAsset?): ReleaseDownloadInfo =
    if (asset != null) {
        ReleaseDownloadInfo(
            browserDownloadUrl = asset.browserDownloadUrl,
            cnDownloadUrl = asset.cnDownloadUrl?.takeIf { it.isNotBlank() },
            opensExternally = true,
        )
    } else {
        val fallbackUrl = htmlUrl?.takeIf { it.isNotBlank() }
            ?: tagName.takeIf { it.isNotBlank() }?.let { "$ZHIHU_PLUS_PLUS_GITHUB_RELEASES_PAGE_URL/tag/$it" }
            ?: ZHIHU_PLUS_PLUS_GITHUB_RELEASES_PAGE_URL
        ReleaseDownloadInfo(
            browserDownloadUrl = fallbackUrl,
            cnDownloadUrl = null,
            opensExternally = true,
        )
    }

private fun List<GithubAsset>.findBySuffixAndArch(
    suffixes: List<String>,
    preferred: List<String>,
    incompatible: List<String>,
): GithubAsset? = suffixes.firstNotNullOfOrNull { suffix ->
    val matching = filter { it.name.endsWith(suffix, ignoreCase = true) }
    matching.firstOrNull { asset -> preferred.any { asset.name.contains(it, ignoreCase = true) } }
        ?: matching.firstOrNull { asset -> incompatible.none { asset.name.contains(it, ignoreCase = true) } }
}

private val X64_ARCH_TOKENS = listOf("x64", "x86_64", "amd64")
private val MACOS_X64_ARCH_TOKENS = listOf("x64", "x86_64", "intel")
private val ARM64_ARCH_TOKENS = listOf("arm64", "aarch64")
