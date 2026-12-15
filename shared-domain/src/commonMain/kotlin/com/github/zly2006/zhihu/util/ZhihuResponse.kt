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

package com.github.zly2006.zhihu.util

import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.hasZhihuError
import com.github.zly2006.zhihu.i18n.DomainStrings
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.http.isSuccess
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 服务端明确拒绝请求。与写入后丢失回执或回执无法解析区分。 */
class ZhihuRequestRejected internal constructor(
    displayMessage: () -> String,
) : DisplayFailure(displayMessage)

/** 拒绝登录跳转、非 JSON 正文和明确的业务错误。空响应是否表示成功由具体接口决定。 */
suspend fun HttpResponse.confirmedZhihuJson(
    url: String,
    method: HttpMethod,
    rejected: () -> String,
): JsonObject? {
    raiseForStatus()
    if (!status.isSuccess()) throw HttpStatusException(status, request.url, "", request.method)
    if (request.url != Url(url) || request.method != method) throw DisplayFailure { DomainStrings.invalidResponse }
    val body = bodyAsText()
    currentCoroutineContext().ensureActive()
    if (body.isBlank()) return null
    val json = try {
        ZhihuJson.json.parseToJsonElement(body) as? JsonObject
    } catch (_: SerializationException) {
        null
    } ?: throw DisplayFailure { DomainStrings.invalidResponse }
    if (json.hasZhihuError || json["name"] == JsonPrimitive("NotActiveException")) throw ZhihuRequestRejected(rejected)
    return json
}
