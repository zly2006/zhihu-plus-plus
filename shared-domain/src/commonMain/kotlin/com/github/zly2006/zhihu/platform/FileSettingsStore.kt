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

import kotlinx.atomicfu.locks.reentrantLock
import kotlinx.atomicfu.locks.withLock

/**
 * 桌面设置没有跨进程缓存：每次读写均在同一 sidecar 字节锁内重读。
 * 观察者只通知本实例提交的键；通知发生在文件锁释放后，允许回调重新读取。
 */
internal abstract class FileSettingsStore : SettingsStore() {
    private val lock = reentrantLock()
    private val listeners = linkedSetOf<(String) -> Unit>()

    /** JVM FileChannel 与 Native fcntl 共用 <设置文件>.lock 的 [0, 1) 独占锁，锁文件不能删除。 */
    protected abstract fun <T> withFileLock(block: () -> T): T

    protected abstract fun loadEntries(): Map<String, SettingValue>

    protected abstract fun saveEntries(entries: Map<String, SettingValue>)

    override fun readValue(key: String): SettingValue? = readEntries()[key]

    override fun <T> readBatch(read: SettingsReader.() -> T): T {
        val entries = readEntries()
        return read(
            object : SettingsReader() {
                override fun readValue(key: String): SettingValue? = entries[key]
            },
        )
    }

    override fun readEntries(): Map<String, SettingValue> = lock.withLock {
        withFileLock { loadEntries() }
    }

    override fun observeKeyChanges(onChanged: (String) -> Unit): AutoCloseable = lock.withLock {
        listeners.add(onChanged)
        AutoCloseable { lock.withLock { listeners.remove(onChanged) } }
    }

    override fun commit(updates: Map<String, SettingValue?>) = update { updates }

    override fun removeByPrefix(prefix: String) = update { entries ->
        entries.keys.filter { it.startsWith(prefix) }.associateWith { null }
    }

    private fun update(updates: (Map<String, SettingValue>) -> Map<String, SettingValue?>) = lock.withLock {
        val changedKeys = withFileLock {
            val current = loadEntries()
            val changed = updates(current).filter { (key, value) -> current[key] != value }
            if (changed.isEmpty()) return@withFileLock emptyList()
            val next = current.toMutableMap().apply {
                changed.forEach { (key, value) -> if (value == null) remove(key) else put(key, value) }
            }
            saveEntries(next)
            changed.keys.toList()
        }
        changedKeys.forEach { key -> listeners.toList().forEach { it(key) } }
    }
}
