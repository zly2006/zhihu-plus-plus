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
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.applyZhihuMobileHeaders
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.confirmedZhihuJson
import com.github.zly2006.zhihu.util.signZhihuFetchRequest
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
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
        require(articleId == null || articleId > 0) { ContentStrings.publishIdMissing }
        val url = if (articleId == null) {
            "https://api.zhihu.com/articles/write"
        } else {
            "https://api.zhihu.com/articles/$articleId/draft"
        }
        client
            .post(url) {
                // /articles/write 对 Web UA 返回 403，草稿请求需保留统一 Android App 请求头。
                applyZhihuMobileHeaders()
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
            }.readArticleDraft(url, HttpMethod.Post, articleId)
    }

    suspend fun publish(
        title: String,
        html: String,
        articleId: Long,
    ): ArticleEditorDraft = accountClient.withAuthenticatedClient { client, cookies ->
        require(articleId > 0) { ContentStrings.publishIdMissing }
        val url = "https://api.zhihu.com/articles/$articleId/draft"
        client
            .put(url) {
                applyZhihuMobileHeaders()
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
            }.readArticleDraft(url, HttpMethod.Put, articleId)
    }
}

/** 新建时才允许分配文章 id，已有草稿的回执不能切换下一次写入的目标。 */
private suspend fun HttpResponse.readArticleDraft(url: String, method: HttpMethod, expectedId: Long?): ArticleEditorDraft {
    val rejected = if (method == HttpMethod.Put) ContentStrings::articlePublishFailed else ContentStrings::cloudDraftRejected
    val json = confirmedZhihuJson(url, method, rejected) ?: throw DisplayFailure { DomainStrings.invalidResponse }
    val draft = ZhihuJson.decodeJson<ArticleEditorDraft>(json)
    if (draft.id <= 0 || (expectedId != null && draft.id != expectedId)) throw DisplayFailure { DomainStrings.invalidResponse }
    return draft
}
