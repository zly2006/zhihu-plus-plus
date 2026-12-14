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

@file:OptIn(kotlinx.cinterop.BetaInteropApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.zly2006.zhihu.platform

import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSCocoaErrorDomain
import platform.Foundation.NSDataWritingAtomic
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileNoSuchFileError
import platform.Foundation.NSFileReadNoSuchFileError
import platform.Foundation.NSRecursiveLock
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.stringWithContentsOfURL
import platform.Foundation.writeToURL
import platform.posix.EINTR
import platform.posix.F_SETLKW
import platform.posix.F_WRLCK
import platform.posix.O_CLOEXEC
import platform.posix.O_CREAT
import platform.posix.O_NOFOLLOW
import platform.posix.O_RDWR
import platform.posix.SEEK_SET
import platform.posix.__error
import platform.posix.close
import platform.posix.fcntl
import platform.posix.flock
import platform.posix.open

/** 同一物理文件共用设置实例，避免独立消费者用过期快照相互覆盖。 */
private val macosSettingsStores = mutableMapOf<String, SettingsStore>()
private val macosSettingsStoreLock = NSRecursiveLock()

internal actual fun nativeSettingsStore(relativePath: String): SettingsStore {
    val filePath = NSURL
        .fileURLWithPath("${nativeAppPrivateDirectoryPath()}/$relativePath")
        .standardizedURL
        ?.path ?: error("macOS 设置路径无效")
    macosSettingsStoreLock.lock()
    try {
        return macosSettingsStores.getOrPut(filePath) {
            MacosFileSettingsStore(filePath)
        }
    } finally {
        macosSettingsStoreLock.unlock()
    }
}

private class MacosFileSettingsStore(
    private val filePath: String,
) : FileSettingsStore() {
    override fun <T> withFileLock(block: () -> T): T = memScoped {
        check(NSFileManager.defaultManager.createDirectoryAtPath(filePath.substringBeforeLast('/'), true, null, null)) {
            "无法创建 macOS 设置目录"
        }
        val fd = open("$filePath.lock", O_RDWR or O_CREAT or O_NOFOLLOW or O_CLOEXEC, 384)
        check(fd >= 0) { "无法打开 macOS 设置锁" }
        try {
            val specification = alloc<flock>().apply {
                l_type = F_WRLCK.toShort()
                l_whence = SEEK_SET.toShort()
                l_start = 0L
                l_len = 1L
                l_pid = 0
            }
            while (fcntl(fd, F_SETLKW, specification.ptr) != 0) {
                check(checkNotNull(__error()).pointed.value == EINTR) { "无法取得 macOS 设置锁" }
            }
            block()
        } finally {
            close(fd)
        }
    }

    override fun loadEntries(): Map<String, SettingValue> = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        error.value = null
        val text = NSString.stringWithContentsOfURL(NSURL.fileURLWithPath(filePath), NSUTF8StringEncoding, error.ptr)
        if (text == null) {
            check(error.value?.domain == NSCocoaErrorDomain && error.value?.code in setOf(NSFileReadNoSuchFileError, NSFileNoSuchFileError)) {
                "无法读取 macOS 设置"
            }
            emptyMap()
        } else {
            SettingsFileCodec.decode(text) ?: readLegacyProperties(text)
        }
    }

    private fun readLegacyProperties(text: String): Map<String, SettingValue> {
        val result = linkedMapOf<String, SettingValue>()
        val logicalLines = mutableListOf<String>()
        var currentLine = ""
        text.lineSequence().forEach { physicalLine ->
            currentLine += physicalLine
            var trailingBackslashes = 0
            for (index in currentLine.lastIndex downTo 0) {
                if (currentLine[index] != '\\') break
                trailingBackslashes += 1
            }
            if (trailingBackslashes % 2 == 1) {
                currentLine = currentLine.dropLast(1)
            } else {
                logicalLines += currentLine
                currentLine = ""
            }
        }
        if (currentLine.isNotEmpty()) logicalLines += currentLine

        logicalLines.forEach { line ->
            val trimmedStart = line.trimStart()
            if (trimmedStart.isEmpty() || trimmedStart.startsWith('#') || trimmedStart.startsWith('!')) return@forEach
            var escaped = false
            var separatorIndex = -1
            for (index in trimmedStart.indices) {
                val character = trimmedStart[index]
                if (!escaped && (character == '=' || character == ':' || character.isWhitespace())) {
                    separatorIndex = index
                    break
                }
                escaped = !escaped && character == '\\'
                if (character != '\\') escaped = false
            }
            val rawKey = if (separatorIndex >= 0) trimmedStart.substring(0, separatorIndex) else trimmedStart
            var valueStart = if (separatorIndex >= 0) separatorIndex else trimmedStart.length
            while (valueStart < trimmedStart.length && trimmedStart[valueStart].isWhitespace()) valueStart += 1
            if (valueStart < trimmedStart.length && (trimmedStart[valueStart] == '=' || trimmedStart[valueStart] == ':')) {
                valueStart += 1
            }
            while (valueStart < trimmedStart.length && trimmedStart[valueStart].isWhitespace()) valueStart += 1
            val key = unescape(rawKey)
            result[key] = decodeLegacySetting(key, unescape(trimmedStart.substring(valueStart)))
        }
        return result
    }

    override fun saveEntries(entries: Map<String, SettingValue>) {
        val text = SettingsFileCodec.encode(entries)
        val data = checkNotNull(NSString.create(string = text).dataUsingEncoding(NSUTF8StringEncoding)) {
            "无法编码 macOS 设置"
        }
        check(data.writeToURL(NSURL.fileURLWithPath(filePath), NSDataWritingAtomic, null)) {
            "无法保存 macOS 设置"
        }
    }

    private fun unescape(value: String): String = buildString {
        var index = 0
        while (index < value.length) {
            val character = value[index]
            if (character != '\\' || index == value.lastIndex) {
                append(character)
                index += 1
                continue
            }
            index += 1
            when (val escaped = value[index]) {
                't' -> {
                    append('\t')
                }

                'n' -> {
                    append('\n')
                }

                'r' -> {
                    append('\r')
                }

                'f' -> {
                    append('\u000C')
                }

                'u' -> {
                    val endIndex = (index + 5).coerceAtMost(value.length)
                    val codePoint = value.substring(index + 1, endIndex).toIntOrNull(16)
                    if (codePoint != null && endIndex == index + 5) {
                        append(codePoint.toChar())
                        index += 4
                    } else {
                        append(escaped)
                    }
                }

                else -> {
                    append(escaped)
                }
            }
            index += 1
        }
    }
}
