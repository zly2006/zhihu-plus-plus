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
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.confirmedZhihuJson
import com.github.zly2006.zhihu.util.signZhihuFetchRequest
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.contentType
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put

/** 绑定账号的答案云草稿协议；本地草稿、编辑快照及保存后是否发布由页面持有。 */
class ZhihuAnswerDraftApi(
    private val accountClient: ZhihuAccountClient,
) {
    suspend fun existingAnswerId(questionId: Long): Long? = accountClient.withAuthenticatedClient { _, cookies ->
        if (cookies["d_c0"].isNullOrBlank()) throw DisplayFailure { ContentStrings.existingAnswerLoginRequired }
        val url = URLBuilder("https://api.zhihu.com/questions/$questionId")
            .apply { parameters["include"] = "relationship,relationship.my_answer" }
            .buildString()
        val element = accountClient.get(url).confirmedZhihuJson(url, HttpMethod.Get, ContentStrings::existingAnswerStateMissing)
            ?: throw DisplayFailure { ContentStrings.existingAnswerStateMissing }
        val response = ZhihuJson.decodeJson<DataHolder.QuestionRelationshipApiResponse>(element)
        if (response.id != null && response.id != questionId) throw DisplayFailure { ContentStrings.existingAnswerStateMissing }
        val relationship = response.relationship ?: throw DisplayFailure { ContentStrings.existingAnswerStateMissing }
        val answer = relationship.myAnswer?.takeUnless { it.isDeleted == true } ?: return@withAuthenticatedClient null
        answer.answerId?.toLongOrNull()?.takeIf { it > 0 }
            ?: throw DisplayFailure { ContentStrings.existingAnswerStateMissing }
    }

    suspend fun load(questionId: Long): JsonObject = accountClient.withAuthenticatedClient { _, _ ->
        val url = "https://www.zhihu.com/api/v4/questions/$questionId/draft"
        val draft = accountClient.get(url).confirmedZhihuJson(url, HttpMethod.Get, ContentStrings::cloudDraftRejected)
            ?: throw DisplayFailure { DomainStrings.invalidResponse }
        // 允许空草稿，但不能把布尔或数字错误值当作正文，或在保存时静默重置未读懂的设置。
        for (key in listOf("editable_content", "content")) {
            val value = draft[key] ?: continue
            if (value !is JsonNull && (value !is JsonPrimitive || !value.isString)) throw DisplayFailure { DomainStrings.invalidResponse }
        }
        val settings = draft["settings"]
        if (settings != null && settings !is JsonNull && settings !is JsonObject) throw DisplayFailure { DomainStrings.invalidResponse }
        draft
    }

    suspend fun save(
        questionId: Long,
        answerId: Long?,
        html: String,
        tocEnabled: Boolean,
        remoteSettings: JsonObject?,
    ): Unit = accountClient.withAuthenticatedClient<Unit> { client, cookies ->
        check(cookies["_xsrf"] != null) { ContentStrings.answerDraftXsrfMissing }
        val url = "https://www.zhihu.com/api/v4/questions/$questionId/draft"
        client
            .post(url) {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Referrer, "https://www.zhihu.com/question/$questionId/answer/${answerId ?: ""}")
                val draftBody = ZhihuJson.json.encodeToJsonElement(
                    PatchDraftRequest.serializer(),
                    PatchDraftRequest(content = html, settings = PatchDraftSettings(tableOfContentsEnabled = tocEnabled)),
                ) as JsonObject
                setBody(
                    JsonObject(
                        draftBody + (
                            "settings" to buildJsonObject {
                                (remoteSettings ?: draftBody.getValue("settings") as JsonObject).forEach { (key, value) -> put(key, value) }
                                put("table_of_contents_enabled", tocEnabled)
                            }
                        ),
                    ),
                )
                signZhihuFetchRequest(cookies)
            }.confirmedZhihuJson(url, HttpMethod.Post, ContentStrings::cloudDraftRejected)
    }

    suspend fun publish(
        questionId: Long,
        answerId: Long?,
        html: String,
        tocEnabled: Boolean,
    ): Long = accountClient.withAuthenticatedClient { client, cookies ->
        check(cookies["_xsrf"] != null) { ContentStrings.answerDraftXsrfMissing }
        val publishedId = client
            .post(CONTENT_PUBLISH_URL) {
                contentType(ContentType.Application.Json)
                setBody(
                    PublishAnswerRequest(
                        data = PublishAnswerData(
                            publish = PublishTrace(traceId = newPublishTraceId()),
                            draft = PublishDraft(
                                isPublished = answerId != null,
                                contentId = answerId?.toString(),
                            ),
                            extraInfo = PublishExtraInfo(
                                questionId = questionId.toString(),
                                pcBusinessParams = buildPcBusinessParams(tocEnabled),
                            ),
                            hybrid = PublishHybrid(html),
                            contentsTables = PublishContentsTables(tocEnabled),
                        ),
                    ),
                )
                signZhihuFetchRequest(cookies)
            }.publishedContentId()
        if (answerId != null && publishedId != answerId) throw DisplayFailure { ContentStrings.answerUpdateUnconfirmed }
        publishedId
    }
}
