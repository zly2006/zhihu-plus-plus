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

import com.github.zly2006.zhihu.desktop.desktopZhihuDataDir
import com.github.zly2006.zhihu.desktop.desktopZhihuDataFile
import com.github.zly2006.zhihu.nlp.OfflineNlpController
import com.github.zly2006.zhihu.nlp.OfflineNlpModelState
import com.github.zly2006.zhihu.viewmodel.filter.KeywordSemanticMatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.io.files.Path
import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import java.util.Properties

actual fun platformSettingsStore(): SettingsStore = desktopSettingsStore()

actual fun appPrivateDirectory(): Path = Path(desktopZhihuDataDir().absolutePath)

actual val platformKeywordSemanticMatcher: KeywordSemanticMatcher?
    get() = OfflineNlpController.takeIf { it.state.value == OfflineNlpModelState.Ready }

actual val platformSemanticRuntimeGeneration: StateFlow<Long>
    get() = OfflineNlpController.policyGeneration

private val desktopSettingsOwners = mutableMapOf<File, SettingsStore>()

fun desktopSettingsStore(relativePath: String = "settings.properties"): SettingsStore = synchronized(desktopSettingsOwners) {
    val file = desktopZhihuDataFile(relativePath).canonicalFile
    desktopSettingsOwners.getOrPut(file) { DesktopSettingsStore(file) }
}

private class DesktopSettingsStore(
    private val file: File,
) : FileSettingsStore() {
    override fun <T> withFileLock(block: () -> T): T {
        val target = file.toPath()
        Files.createDirectories(target.parent)
        // 稳定 sidecar 不随原子替换换 inode，也不在释放时删除；与 Native fcntl 共用字节区间。
        return FileChannel.open(target.resolveSibling("${file.name}.lock"), CREATE, WRITE, NOFOLLOW_LINKS).use { channel ->
            channel.lock(0L, 1L, false).use { block() }
        }
    }

    override fun loadEntries(): Map<String, SettingValue> {
        val bytes = try {
            Files.readAllBytes(file.toPath())
        } catch (_: NoSuchFileException) {
            return emptyMap()
        }
        return SettingsFileCodec.decode(bytes.toString(Charsets.UTF_8)) ?: Properties().run {
            bytes.inputStream().use(::load)
            stringPropertyNames().associateWith { decodeLegacySetting(it, getProperty(it)) }
        }
    }

    override fun saveEntries(entries: Map<String, SettingValue>) {
        val target = file.toPath()
        val temporary = Files.createTempFile(target.parent, ".settings-", ".tmp")
        try {
            FileChannel.open(temporary, WRITE).use { channel ->
                val buffer = ByteBuffer.wrap(SettingsFileCodec.encode(entries).encodeToByteArray())
                while (buffer.hasRemaining()) channel.write(buffer)
                channel.force(true)
            }
            // 不支持原子替换时明确失败，不能隐式降级为可能损坏原文件的写入。
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}

actual val isLiteVariant: Boolean = false

actual val platformBottomBarItemLimit: Int? = null

actual val platformName: String = "JVM"

actual val isJvm: Boolean = true

actual val isNative: Boolean = false

actual val isAigcVoteSupported: Boolean = true

actual val isBlocklistNlpSupported: Boolean = true

actual val isArticleHtmlExportSupported: Boolean = true

actual val isArticlePdfExportSupported: Boolean = true

actual val isArticleImageExportSupported: Boolean = true

actual val isPageTurnSupported: Boolean = true

actual val isAnswerSwipeSupported: Boolean = true

actual val defaultAnswerSwitchMode: String = "off"
