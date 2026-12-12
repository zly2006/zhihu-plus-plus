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

import android.content.Context
import androidx.core.content.edit
import com.github.zly2006.zhihu.data.currentAndroidApplicationContext
import com.github.zly2006.zhihu.ui.PREFERENCE_NAME
import com.github.zly2006.zhihu.viewmodel.filter.KeywordSemanticMatcher
import com.github.zly2006.zhihu.viewmodel.filter.androidKeywordSemanticMatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.io.files.Path

actual val platformBottomBarItemLimit: Int? = 5

actual val platformName: String = "Android"

actual val isJvm: Boolean = false

actual val isNative: Boolean = false

actual val isArticleHtmlExportSupported: Boolean = true

actual val isArticleImageExportSupported: Boolean = true

actual val isArticlePdfExportSupported: Boolean = true

actual val isPageTurnSupported: Boolean = true

actual val isAnswerSwipeSupported: Boolean = true

actual val defaultAnswerSwitchMode: String = "vertical"

actual fun platformSettingsStore(): SettingsStore = androidSettingsStore(currentAndroidApplicationContext())

actual fun appPrivateDirectory(): Path = Path(currentAndroidApplicationContext().filesDir.absolutePath)

actual val platformKeywordSemanticMatcher: KeywordSemanticMatcher?
    get() = if (isBlocklistNlpSupported) androidKeywordSemanticMatcher else null

actual val platformSemanticRuntimeGeneration: StateFlow<Long> = MutableStateFlow(0L).asStateFlow()

fun androidSettingsStore(context: Context): SettingsStore {
    val preferences = context.applicationContext.getSharedPreferences(PREFERENCE_NAME, Context.MODE_PRIVATE)

    fun android.content.SharedPreferences.Editor.putValue(key: String, value: SettingValue) {
        when (value) {
            is SettingValue.BooleanValue -> putBoolean(key, value.value)
            is SettingValue.IntValue -> putInt(key, value.value)
            is SettingValue.LongValue -> putLong(key, value.value)
            is SettingValue.FloatValue -> putFloat(key, value.value)
            is SettingValue.StringValue -> putString(key, value.value)
            is SettingValue.StringSetValue -> putStringSet(key, value.value)
        }
    }
    return object : SettingsStore() {
        // 平台类型只在适配器解码；类型错配交由 common getter 返回默认值。
        private fun valueOf(value: Any?): SettingValue? = when (value) {
            null -> null
            is Boolean -> SettingValue.BooleanValue(value)
            is Int -> SettingValue.IntValue(value)
            is Long -> SettingValue.LongValue(value)
            is Float -> SettingValue.FloatValue(value.toRawBits())
            is String -> SettingValue.StringValue(value)
            is Set<*> -> SettingValue.StringSetValue(value.map { it as String }.toSet())
            else -> error("Unsupported SharedPreferences value type")
        }

        override fun readValue(key: String): SettingValue? = valueOf(preferences.all[key])

        override fun <T> readBatch(read: SettingsReader.() -> T): T {
            val entries = preferences.all
            return read(
                object : SettingsReader() {
                    override fun readValue(key: String): SettingValue? = valueOf(entries[key])
                },
            )
        }

        override fun commit(updates: Map<String, SettingValue?>) = synchronized(preferences) {
            val current = preferences.all
            val changed = updates.filter { (key, value) -> valueOf(current[key]) != value }
            if (changed.isEmpty()) return@synchronized
            // 一个 Editor 原子发布整批内存值；仍沿用 SharedPreferences 的异步落盘语义。
            preferences.edit {
                changed.forEach { (key, value) -> if (value == null) remove(key) else putValue(key, value) }
            }
        }

        override fun readEntries(): Map<String, SettingValue> = preferences.all
            .mapNotNull { (key, value) ->
                valueOf(value)?.let { key to it }
            }.toMap()

        override fun removeByPrefix(prefix: String) = synchronized(preferences) {
            commit(
                preferences.all.keys
                    .filter { it.startsWith(prefix) }
                    .associateWith { null },
            )
        }

        override fun observeKeyChanges(onChanged: (String) -> Unit): AutoCloseable {
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key != null) {
                    onChanged(key)
                }
            }
            preferences.registerOnSharedPreferenceChangeListener(listener)
            return AutoCloseable {
                preferences.unregisterOnSharedPreferenceChangeListener(listener)
            }
        }
    }
}
