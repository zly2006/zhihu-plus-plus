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

import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.platform.SettingValue
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.appPrivateDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.UUID

actual val isCustomMathFontSupported: Boolean = true

private val mathFonts by lazy { MathFontStore(Path(appPrivateDirectory(), "custom-math-fonts")) }

internal actual suspend fun loadCustomMathFont(font: ImportedMathFont): ByteArray = mathFonts.load(font)

actual suspend fun importMathFont(settings: SettingsStore, name: String, bytes: ByteArray) = mathFonts.import(settings, name, bytes)

actual suspend fun selectMathFont(settings: SettingsStore, font: ImportedMathFont?) = mathFonts.select(settings, font)

actual suspend fun deleteMathFont(settings: SettingsStore, font: ImportedMathFont) = mathFonts.delete(settings, font)

/** 先写不可变内容副本再原子发布目录与选择；失败不破坏旧文件或选择。 */
internal class MathFontStore(
    private val directory: Path,
    private val validateFont: (ByteArray) -> Unit = ::validateDisplayFont,
) {
    private val mutex = Mutex()
    private var cachedId: String? = null
    private var cachedBytes: ByteArray? = null

    suspend fun load(font: ImportedMathFont): ByteArray = withContext(Dispatchers.IO) {
        mutex.withLock { loadBytes(font) }
    }

    private fun loadBytes(font: ImportedMathFont): ByteArray {
        if (cachedId == font.id) return checkNotNull(cachedBytes)
        val bytes = SystemFileSystem.source(fontPath(font.id)).buffered().use {
            require(!it.request(MAX_MATH_FONT_BYTES.toLong() + 1)) { DomainStrings.fileMaxMb(16) }
            it.readByteArray()
        }
        if (font.id.length == 64) require(contentId(bytes) == font.id) { SettingsStrings.mathFontLoadFailed }
        validate(bytes)
        cachedId = font.id
        cachedBytes = bytes
        return bytes
    }

    suspend fun import(settings: SettingsStore, name: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        mutex.withLock {
            require(name.substringAfterLast('.').lowercase() in setOf("ttf", "otf")) { SettingsStrings.mathFontFileRequired }
            require(bytes.size <= MAX_MATH_FONT_BYTES) { DomainStrings.fileMaxMb(16) }
            val snapshot = bytes.copyOf()
            validate(snapshot)
            val id = contentId(snapshot)
            val font = ImportedMathFont(id, name.substringAfterLast('/').substringAfterLast('\\').take(160))
            val fonts = importedMathFonts(settings).filterNot { it.id == id } + font
            SystemFileSystem.createDirectories(directory)
            val target = fontPath(id)
            val existed = SystemFileSystem.exists(target)
            val temporary = fontPath(UUID.randomUUID().toString())
            try {
                SystemFileSystem.sink(temporary).buffered().use { it.write(snapshot) }
                SystemFileSystem.atomicMove(temporary, target)
                settings.restore(
                    mapOf(
                        CUSTOM_MATH_FONTS_KEY to SettingValue.StringValue(Json.encodeToString(fonts)),
                        SELECTED_MATH_FONT_KEY to SettingValue.StringValue(id),
                    ),
                )
            } catch (error: Exception) {
                if (!existed) {
                    try {
                        SystemFileSystem.delete(target, mustExist = false)
                    } catch (_: Throwable) {
                    }
                }
                throw error
            } finally {
                try {
                    SystemFileSystem.delete(temporary, mustExist = false)
                } catch (_: Throwable) {
                }
            }
            cachedId = id
            cachedBytes = snapshot
        }
    }

    suspend fun select(settings: SettingsStore, font: ImportedMathFont?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (font != null) {
                require(font in importedMathFonts(settings))
                loadBytes(font)
            }
            settings.putString(SELECTED_MATH_FONT_KEY, font?.id.orEmpty())
        }
    }

    suspend fun delete(settings: SettingsStore, font: ImportedMathFont) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val fonts = importedMathFonts(settings)
            require(font in fonts)
            val path = fontPath(font.id)
            val selected = settings.getString(SELECTED_MATH_FONT_KEY, "")
            settings.restore(
                mapOf(
                    CUSTOM_MATH_FONTS_KEY to SettingValue.StringValue(Json.encodeToString(fonts - font)),
                    SELECTED_MATH_FONT_KEY to SettingValue.StringValue(selected.takeUnless { it == font.id }.orEmpty()),
                ),
            )
            if (cachedId == font.id) {
                cachedId = null
                cachedBytes = null
            }
            SystemFileSystem.delete(path, mustExist = false)
        }
    }

    private fun fontPath(id: String): Path {
        val parent = File(directory.toString()).canonicalFile
        val file = File(parent, id).canonicalFile
        require(file.parentFile == parent && file.name == id) { SettingsStrings.mathFontFileRequired }
        return Path(file.path)
    }

    private fun contentId(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

    private fun validate(bytes: ByteArray) {
        try {
            validateFont(bytes)
        } catch (error: Exception) {
            throw IllegalArgumentException(SettingsStrings.mathFontInvalid, error)
        }
    }
}
