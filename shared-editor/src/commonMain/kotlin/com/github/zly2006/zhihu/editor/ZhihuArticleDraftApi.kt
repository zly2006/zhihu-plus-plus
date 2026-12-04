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

import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.util.json
import com.github.zly2006.zhihu.util.raiseForStatus
import com.github.zly2006.zhihu.util.signZhihuFetchRequest
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.contentType
import io.ktor.http.formUrlEncode
import kotlinx.serialization.Serializable

@Serializable
data class ArticleEditorDraft(
    val id: Long,
    val title: String = "",
    val content: String = "",
)

/** 绑定账号的文章草稿协议；保存结果先交给页面持久化，再由页面决定是否发布。 */
class ZhihuArticleDraftApi(
    private val accountClient: ZhihuAccountClient,
) {
    suspend fun save(
        title: String,
        html: String,
        articleId: Long?,
    ): ArticleEditorDraft = accountClient.withAuthenticatedClient { client, cookies ->
        val url = if (articleId == null) {
            "https://api.zhihu.com/articles/write"
        } else {
            "https://api.zhihu.com/articles/$articleId/draft"
        }
        client
            .post(url) {
                /** /articles/write 对 Web UA 返回 403，草稿请求需保留已验证的 Android 编辑器环境。 */
                header(HttpHeaders.UserAgent, "com.zhihu.android/Futureve/11.12.0 Mozilla/5.0 (Linux; Android 15)")
                header("x-api-version", "3.0.89")
                cookies["_xsrf"]?.let { header("x-xsrftoken", it) }
                contentType(ContentType.Application.FormUrlEncoded)
                setBody(
                    Parameters
                        .build {
                            append("title", title)
                            append("content", html)
                            append("copyright", if (articleId == null) "public" else "need_review")
                            if (articleId != null) {
                                append("delta_time", "30000")
                                append("topic_ids", "")
                            }
                        }.formUrlEncode(),
                )
                signZhihuFetchRequest(cookies)
            }.raiseForStatus()
            .json<ArticleEditorDraft>()
    }

    suspend fun publish(
        title: String,
        html: String,
        articleId: Long,
    ): ArticleEditorDraft = accountClient.withAuthenticatedClient { client, cookies ->
        client
            .put("https://api.zhihu.com/articles/$articleId/draft") {
                header(HttpHeaders.UserAgent, "com.zhihu.android/Futureve/11.12.0 Mozilla/5.0 (Linux; Android 15)")
                header("x-api-version", "3.0.89")
                cookies["_xsrf"]?.let { header("x-xsrftoken", it) }
                contentType(ContentType.Application.FormUrlEncoded)
                setBody(
                    Parameters
                        .build {
                            append("title", title)
                            append("content", html)
                            append("copyright_permission", "need_review")
                        }.formUrlEncode(),
                )
                signZhihuFetchRequest(cookies)
            }.raiseForStatus()
            .json<ArticleEditorDraft>()
    }
}
