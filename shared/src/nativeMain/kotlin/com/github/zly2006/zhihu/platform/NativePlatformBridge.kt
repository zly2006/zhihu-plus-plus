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

package com.github.zly2006.zhihu.platform

import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

internal expect val nativeIsDesktop: Boolean

internal expect val nativeAppVersionName: String

internal expect fun copyNativePlainText(text: String)

internal expect fun nativeAccountFilePath(): String

internal expect fun nativeAppPrivateDirectoryPath(): String

internal expect fun nativeDownloadsDirectoryPath(): String

internal expect fun nativeBundledResourcePath(relativePath: String): String?

internal expect fun nativeSettingsStore(relativePath: String): SettingsStore

internal fun readNativeFileBytes(filePath: String): ByteArray? {
    val path = Path(filePath)
    if (!SystemFileSystem.exists(path)) return null
    return runCatching {
        SystemFileSystem.source(path).buffered().use { it.readByteArray() }
    }.getOrNull()
}

internal fun readNativeTextFile(filePath: String): String? =
    readNativeFileBytes(filePath)?.decodeToString()

internal fun writeNativeFileBytes(filePath: String, bytes: ByteArray): Boolean =
    runCatching {
        val path = Path(filePath)
        path.parent?.let { parent ->
            SystemFileSystem.createDirectories(parent, mustCreate = false)
        }
        SystemFileSystem.sink(path).buffered().use { it.write(bytes) }
        true
    }.getOrDefault(false)

internal fun deleteNativeFile(filePath: String) {
    runCatching { SystemFileSystem.delete(Path(filePath), mustExist = false) }
}
