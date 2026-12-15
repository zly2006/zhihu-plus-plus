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

package com.github.zly2006.zhihu.editor

import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.EditorStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.confirmedZhihuJson
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpMethod
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException

/** 申请和轮询都可能返回业务拒绝。解析异常可包含上传凭据，不能直接交给编辑器或评论提示。 */
internal suspend fun <T> HttpResponse.confirmedUpload(
    url: String,
    method: HttpMethod,
    serializer: KSerializer<T>,
): T {
    val json = confirmedZhihuJson(url, method, EditorStrings::uploadRejected)
        ?: throw DisplayFailure { DomainStrings.invalidResponse }
    return try {
        ZhihuJson.decodeJson(serializer, json)
    } catch (_: SerializationException) {
        throw DisplayFailure { DomainStrings.invalidResponse }
    }
}
