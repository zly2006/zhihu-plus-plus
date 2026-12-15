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
import com.github.zly2006.zhihu.util.json
import com.github.zly2006.zhihu.util.raiseForStatus
import com.github.zly2006.zhihu.util.signZhihuFetchRequest
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put

/** 绑定账号的答案云草稿协议；本地草稿、编辑快照及保存后是否发布由页面持有。 */
class ZhihuAnswerDraftApi(
    private val accountClient: ZhihuAccountClient,
) {
    suspend fun existingAnswerId(questionId: Long): Long? = accountClient.withAuthenticatedClient { _, cookies ->
        if (cookies["d_c0"].isNullOrBlank()) throw DisplayFailure { ContentStrings.existingAnswerLoginRequired }
        val element = accountClient
            .get("https://api.zhihu.com/questions/$questionId") {
                url.parameters["include"] = "relationship,relationship.my_answer"
            }.raiseForStatus()
            .body<JsonObject>()
        val relationship = ZhihuJson.decodeJson(DataHolder.QuestionRelationshipApiResponse.serializer(), element).relationship
            ?: throw DisplayFailure { ContentStrings.existingAnswerStateMissing }
        relationship.myAnswer
            ?.takeUnless { it.isDeleted == true }
            ?.answerId
            ?.toLongOrNull()
    }

    suspend fun load(questionId: Long): JsonObject = accountClient.withAuthenticatedClient { _, _ ->
        val url = "https://www.zhihu.com/api/v4/questions/$questionId/draft"
        accountClient.get(url).confirmedZhihuJson(url, HttpMethod.Get, ContentStrings::cloudDraftRejected)
            ?: throw DisplayFailure { DomainStrings.invalidResponse }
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
        val response = client
            .post("https://www.zhihu.com/api/v4/content/publish") {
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
            }.raiseForStatus()
            .json<DataHolder.ContentPublishResponse>()
        if (response.message != "success") {
            if (response.code == 103003) {
                error(response.message ?: ContentStrings.alreadyAnswered)
            }
            error(ContentStrings.publishErrorResponse(response.message ?: "unknown", response))
        }
        parsePublishContentId(response.data?.result ?: error(ContentStrings.publishResultMissing))
            ?: error(ContentStrings.publishIdMissing)
    }
}
