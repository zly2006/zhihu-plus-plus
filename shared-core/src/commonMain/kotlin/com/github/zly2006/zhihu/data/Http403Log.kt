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

package com.github.zly2006.zhihu.data

import io.ktor.utils.io.ioDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement

/** 仅保存首次 403 的脱敏反馈；没有文件的浏览器账号不收集网络诊断。 */
class Http403Log(
    val file: Path?,
) {
    private val failed = MutableStateFlow(false)
    private val feedback = MutableStateFlow<HttpFailureRecord?>(null)
    private var recordingStopped = false
    val revision: StateFlow<Long> = changes.asStateFlow()
    val writeFailed: StateFlow<Boolean> = failed.asStateFlow()
    val pendingFeedback: StateFlow<HttpFailureRecord?> = feedback.asStateFlow()

    suspend fun read(): HttpFailureRecord? = if (file == null) {
        null
    } else {
        withContext(ioDispatcher()) {
            mutex.withLock { readLocked() }
        }
    }

    suspend fun record(record: HttpFailureRecord) {
        if (file == null || record.status != 403) return
        try {
            withContext(ioDispatcher()) {
                mutex.withLock {
                    if (recordingStopped) return@withLock
                    val existing = try {
                        readLocked()
                    } catch (_: SerializationException) {
                        null
                    }
                    if (existing == null) {
                        val first = record.redacted()
                        writeLocked(file, first)
                        if (record.kind == HttpFailureKind.FORBIDDEN) {
                            feedback.value = first.copy(errorMessage = record.forbiddenDisplayMessage())
                        }
                        changes.update { it + 1 }
                    }
                    failed.value = false
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // 记录失败不改变业务响应，也不把凭据输出到备用日志。
            failed.value = true
        }
    }

    fun dismissFeedback() {
        feedback.value = null
    }

    suspend fun clear(stopRecording: Boolean = false) {
        if (file == null) return
        withContext(ioDispatcher()) {
            mutex.withLock {
                SystemFileSystem.delete(file, mustExist = false)
                if (stopRecording) recordingStopped = true
                feedback.value = null
                failed.value = false
                changes.update { it + 1 }
            }
        }
    }

    private fun readLocked(): HttpFailureRecord? {
        val file = file ?: return null
        if (!SystemFileSystem.exists(file)) return null
        val json = ZhihuJson.json
        val element = SystemFileSystem.source(file).buffered().use { json.parseToJsonElement(it.readString()) }
        val raw = if (element is JsonArray) element.firstOrNull() else element
        val record = raw?.let { json.decodeFromJsonElement<HttpFailureRecord>(it) } ?: return null
        val redacted = record.redacted()
        // 数组格式只保留首条；旧记录重写为脱敏快照。
        if (element is JsonArray || redacted != record) {
            writeLocked(file, redacted)
            changes.update { it + 1 }
        }
        return redacted
    }

    private fun writeLocked(file: Path, record: HttpFailureRecord) {
        val directory = requireNotNull(file.parent)
        SystemFileSystem.createDirectories(directory)
        val temporary = Path(directory, file.name + ".tmp")
        try {
            SystemFileSystem.sink(temporary).buffered().use {
                it.writeString(ZhihuJson.json.encodeToString(record))
            }
            SystemFileSystem.atomicMove(temporary, file)
        } finally {
            SystemFileSystem.delete(temporary, mustExist = false)
        }
    }

    private companion object {
        val mutex = Mutex()
        val changes = MutableStateFlow(0L)
    }
}
