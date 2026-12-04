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

package com.github.zly2006.zhihu.markdown

import com.github.zly2006.zhihu.account.createDirectHttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.security.MessageDigest
import java.util.zip.ZipInputStream

private const val VERSION = "1.8.1"
private const val ARTIFACT = "latex-fonts-katex-wasm-js"
private const val ARCHIVE_URL = "https://repo.maven.apache.org/maven2/io/github/huarangmeng/$ARTIFACT/$VERSION/" +
    "$ARTIFACT-$VERSION-kotlin_resources.kotlin_resources.zip"
private const val ARCHIVE_BYTES = 312_316
private const val ARCHIVE_SHA256 = "4c44693ce8d2514754afa8da239ded48ccbf807f4acb3929a166ca1a094f07c9"
private const val FONT_PATH = "composeResources/com.hrm.latex.fonts.katex.resources/font/"
private const val FONTS_SHA256 = "b12cbc291e7f63698b567bf751547d8c613a6a5d7544cd4bf55c89124e2a33ce"

/** 缓存摘要按文件名排序，逐个校验固定长度以保留文件边界。 */
private val fontSizes = sortedMapOf(
    "katex_ams_regular.ttf" to 63_632,
    "katex_caligraphic_bold.ttf" to 12_368,
    "katex_caligraphic_regular.ttf" to 12_344,
    "katex_fraktur_bold.ttf" to 19_584,
    "katex_fraktur_regular.ttf" to 19_572,
    "katex_main_bold.ttf" to 51_336,
    "katex_main_bolditalic.ttf" to 32_968,
    "katex_main_italic.ttf" to 33_580,
    "katex_main_regular.ttf" to 53_580,
    "katex_math_bolditalic.ttf" to 31_196,
    "katex_math_italic.ttf" to 31_308,
    "katex_sansserif_bold.ttf" to 24_504,
    "katex_sansserif_italic.ttf" to 22_364,
    "katex_sansserif_regular.ttf" to 19_436,
    "katex_script_regular.ttf" to 16_648,
    "katex_size1_regular.ttf" to 12_228,
    "katex_size2_regular.ttf" to 11_508,
    "katex_size3_regular.ttf" to 7_588,
    "katex_size4_regular.ttf" to 10_364,
    "katex_typewriter_regular.ttf" to 27_556,
)

private suspend fun downloadKatexArchive(): ByteArray = createDirectHttpClient {
    install(HttpTimeout) {
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 15_000
        requestTimeoutMillis = 30_000
    }
}.use { client ->
    client.prepareGet(ARCHIVE_URL).execute { response ->
        check(response.status == HttpStatusCode.OK) { "KaTeX font download returned HTTP ${response.status.value}" }
        val length = response.headers[HttpHeaders.ContentLength]
        check(length == null || length.toLongOrNull() == ARCHIVE_BYTES.toLong()) { "Unexpected KaTeX archive size" }
        response.bodyAsChannel().readBuffer(ARCHIVE_BYTES + 1L).readByteArray()
    }
}

private fun InputStream.readFont(size: Int): ByteArray {
    val bytes = ByteArray(size)
    DataInputStream(this).readFully(bytes)
    if (read() != -1) throw IOException("Unexpected KaTeX font size")
    return bytes
}

private fun hasVerifiedFonts(directory: Path): Boolean {
    if (!Files.isDirectory(directory, NOFOLLOW_LINKS)) return false
    return try {
        val count = Files.newDirectoryStream(directory).use { it.asSequence().take(fontSizes.size + 1).count() }
        if (count != fontSizes.size) return false
        val digest = MessageDigest.getInstance("SHA-256")
        for ((name, size) in fontSizes) {
            val path = directory.resolve(name)
            if (!Files.isRegularFile(path, NOFOLLOW_LINKS)) return false
            digest.update(Files.newInputStream(path).use { it.readFont(size) })
        }
        digest.digest().toHexString() == FONTS_SHA256
    } catch (_: IOException) {
        false
    }
}

/** [directory] 为应用私有父目录。每次修复发布新一代，Compose 延迟读取的旧路径仍保留。 */
internal suspend fun loadLiteKatexFontDirectory(directory: File): File = withContext(Dispatchers.IO) {
    val root = Files.createDirectories(directory.toPath().resolve("katex-$VERSION"))
    check(Files.isDirectory(root, NOFOLLOW_LINKS))
    val generation = Files.newDirectoryStream(root).use { paths ->
        paths.asSequence().mapNotNull { it.fileName.toString().toLongOrNull() }.maxOrNull() ?: 0L
    }
    val current = root.resolve(generation.toString())
    if (hasVerifiedFonts(current)) return@withContext current.toFile()

    val archive = downloadKatexArchive()
    check(archive.size == ARCHIVE_BYTES && MessageDigest.getInstance("SHA-256").digest(archive).toHexString() == ARCHIVE_SHA256) {
        "Invalid KaTeX font archive"
    }
    ensureActive()
    val staging = Files.createTempDirectory(root, ".partial-")
    try {
        val entries = fontSizes.entries.associateBy { FONT_PATH + it.key }
        ZipInputStream(archive.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val (name, size) = entries[entry.name] ?: continue
                ensureActive()
                Files.write(staging.resolve(name), zip.readFont(size), CREATE_NEW)
            }
        }
        check(hasVerifiedFonts(staging)) { "Incomplete KaTeX font pack" }
        ensureActive()
        val target = root.resolve((generation + 1).toString())
        try {
            Files.move(staging, target, ATOMIC_MOVE)
        } catch (error: IOException) {
            if (!hasVerifiedFonts(target)) throw error
        }
        target.toFile()
    } finally {
        staging.toFile().deleteRecursively()
    }
}
