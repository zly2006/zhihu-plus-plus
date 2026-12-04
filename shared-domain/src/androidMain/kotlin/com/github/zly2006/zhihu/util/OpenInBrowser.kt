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

import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.account.ZhihuLoginRequiredException
import com.github.zly2006.zhihu.data.Person
import com.github.zly2006.zhihu.data.ZhihuCollection
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.viewmodel.readValidatedJson
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

const val OPEN_IN_BROWSER_PLUGIN_VERSION = "1.0.0"

object OpenInBrowser {
    suspend fun openUrlInBrowser(account: ZhihuAccountClient, destination: NavDestination): Boolean {
        val session = account.load()
        val urlToken = session.profile?.urlToken?.takeIf(String::isNotBlank)
            ?: session.self?.let { runCatching { ZhihuJson.decodeJson<Person>(it).urlToken }.getOrNull() }
            ?: return false
        if (!session.login) throw ZhihuLoginRequiredException()
        val jojo = checkNotNull(account.get("https://www.zhihu.com/api/v4/people/$urlToken/collections?limit=50").readValidatedJson(account.load().login)) {
            DomainStrings.invalidResponse
        }
        val collection = ZhihuJson
            .decodeJson<List<ZhihuCollection>>(jojo["data"]!!)
            .firstOrNull { it.description == "com.github.zly2006.zhplus.openinbrowser" }
            ?: ZhihuJson.decodeJson<ZhihuCollection>(
                account
                    .post("https://www.zhihu.com/api/v4/collections") {
                        contentType(ContentType.Application.Json)
                        setBody(
                            buildJsonObject {
                                put("title", "Zhihu++: 要在浏览器中打开的内容")
                                put("description", "com.github.zly2006.zhplus.openinbrowser")
                                put("is_public", false)
                            },
                        )
                    }.body<JsonObject>()["collection"]!!,
            )
        if (destination is Article) {
            val contentType = when (destination.type) {
                ArticleType.Answer -> "answer"
                ArticleType.Article -> "article"
            }
            val url = "https://api.zhihu.com/collections/contents/$contentType/${destination.id}"
            val body = "add_collections=${collection.id}"
            return account
                .put(url) {
                    contentType(ContentType.Application.FormUrlEncoded)
                    setBody(body)
                }.status
                .isSuccess()
        }
        return false
    }
}
