package com.github.zly2006.zhihu.platform

import kotlinx.atomicfu.locks.reentrantLock
import kotlinx.atomicfu.locks.withLock
import kotlinx.serialization.json.Json

private val ohosSettingsLock = reentrantLock()
private val ohosSettingsStores = mutableMapOf<String, SettingsStore>()
private const val STRING_SET_SEPARATOR = '\u001F'

internal actual fun nativeSettingsStore(relativePath: String): SettingsStore =
    ohosSettingsLock.withLock {
        val fullPath = "${nativeAppPrivateDirectoryPath()}/$relativePath.json"
        ohosSettingsStores.getOrPut(fullPath) { FileBackedOhosSettingsStore(fullPath) }
    }

private class FileBackedOhosSettingsStore(
    private val filePath: String,
) : SettingsStore {
    private val lock = reentrantLock()
    private val listeners = mutableListOf<(String) -> Unit>()
    private val values: MutableMap<String, String> = linkedMapOf()

    init {
        readNativeTextFile(filePath)?.let { raw ->
            runCatching { Json.decodeFromString<Map<String, String>>(raw) }
                .getOrNull()
                ?.let(values::putAll)
        }
    }

    private fun read(key: String): String? = lock.withLock { values[key] }

    private fun write(key: String, value: String?) {
        val snapshot = lock.withLock {
            if (value == null) values.remove(key) else values[key] = value
            writeNativeFileBytes(filePath, Json.encodeToString(values.toMap()).encodeToByteArray())
            listeners.toList()
        }
        snapshot.forEach { it(key) }
    }

    override fun observeKeyChanges(onChanged: (String) -> Unit): AutoCloseable =
        lock.withLock {
            listeners.add(onChanged)
            AutoCloseable { lock.withLock { listeners.remove(onChanged) } }
        }

    override fun getBoolean(key: String, defaultValue: Boolean) = read(key)?.toBooleanStrictOrNull() ?: defaultValue
    override fun putBoolean(key: String, value: Boolean) = write(key, value.toString())
    override fun getString(key: String, defaultValue: String) = read(key) ?: defaultValue
    override fun putString(key: String, value: String) = write(key, value)
    override fun getStringOrNull(key: String) = read(key)
    override fun putStringSet(key: String, value: Set<String>) = write(key, value.joinToString(STRING_SET_SEPARATOR.toString()))
    override fun getStringSet(key: String, defaultValue: Set<String>) =
        read(key)?.split(STRING_SET_SEPARATOR)?.filter(String::isNotEmpty)?.toSet() ?: defaultValue
    override fun getInt(key: String, defaultValue: Int) = read(key)?.toIntOrNull() ?: defaultValue
    override fun putInt(key: String, value: Int) = write(key, value.toString())
    override fun getLong(key: String, defaultValue: Long) = read(key)?.toLongOrNull() ?: defaultValue
    override fun putLong(key: String, value: Long) = write(key, value.toString())
    override fun getFloat(key: String, defaultValue: Float) = read(key)?.toFloatOrNull() ?: defaultValue
    override fun putFloat(key: String, value: Float) = write(key, value.toString())
    override fun remove(key: String) = write(key, null)

    override fun removeByPrefix(prefix: String) {
        val (removed, snapshot) = lock.withLock {
            val keys = values.keys.filter { it.startsWith(prefix) }
            if (keys.isNotEmpty()) {
                keys.forEach(values::remove)
                writeNativeFileBytes(filePath, Json.encodeToString(values.toMap()).encodeToByteArray())
            }
            keys to listeners.toList()
        }
        removed.forEach { key -> snapshot.forEach { it(key) } }
    }
}
