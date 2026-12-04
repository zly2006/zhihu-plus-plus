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

package com.github.zly2006.zhihu.viewmodel

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 解析异常的 message/cause 可带原文；自动诊断只保留结构，不检查或输出响应值。 */
internal fun decodeFailureSummary(item: JsonElement, error: Exception): String {
    val shape = when (item) {
        JsonNull -> "null"
        is JsonObject -> "object fields=${item.size}"
        is JsonArray -> "array items=${item.size}"
        is JsonPrimitive -> if (item.isString) "string" else "primitive"
    }
    return "Failed to decode item: $shape; exception=${error::class.simpleName}"
}
