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

package com.github.zly2006.zhihu.viewmodel.feed

import com.github.zly2006.zhihu.data.isSensitiveRequestHeader
import com.github.zly2006.zhihu.data.redactDiagnosticText
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 仅调试入口显式装配；保留最近 100 条且总 UTF-8 大小不超过 1 MiB 的脱敏响应。 */
internal class FeedDiagnostics {
    private val entries = ArrayDeque<Pair<String, Int>>()
    private var bytes = 0

    internal fun capturePage(page: JsonArray, replacing: Boolean) {
        if (replacing) {
            entries.clear()
            bytes = 0
        }
        for (entry in page) {
            val safe = entry.redacted().toString()
            val size = safe.encodeToByteArray().size
            if (size + 2 > MAX_BYTES) continue
            // 数组括号和元素间的逗号也计入交付文本的大小。
            while (entries.isNotEmpty() && (entries.size >= MAX_ENTRIES || bytes + size + entries.size + 2 > MAX_BYTES)) {
                bytes -= entries.removeFirst().second
            }
            entries.addLast(safe to size)
            bytes += size
        }
    }

    fun snapshot(): String = entries.joinToString(separator = ",", prefix = "[", postfix = "]") { it.first }

    private fun JsonElement.redacted(): JsonElement = when (this) {
        JsonNull -> {
            this
        }

        is JsonArray -> {
            JsonArray(map { it.redacted() })
        }

        is JsonObject -> {
            JsonObject(
                mapValues { (key, value) ->
                    if (isSensitiveRequestHeader(key) || key.lowercase() in PRIVATE_FIELDS) JsonPrimitive("已隐藏") else value.redacted()
                },
            )
        }

        is JsonPrimitive -> {
            if (isString) JsonPrimitive(redactDiagnosticText(content)) else this
        }
    }

    private companion object {
        const val MAX_ENTRIES = 100
        const val MAX_BYTES = 1_048_576
        val PRIVATE_FIELDS = setOf("z_c0", "d_c0", "_xsrf", "password", "passwd", "pwd", "cookies", "credentials")
    }
}
