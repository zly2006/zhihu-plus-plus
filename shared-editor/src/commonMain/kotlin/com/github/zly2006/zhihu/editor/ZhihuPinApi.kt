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

import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.account.ZhihuLoginRequiredException
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.util.json
import com.github.zly2006.zhihu.util.raiseForStatus
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 绑定账号的想法协议；本地草稿、输入快照和保存后的页面行为仍由编辑页持有。 */
class ZhihuPinApi(
    private val accountClient: ZhihuAccountClient,
) {
    suspend fun suggestTopics(
        title: String,
        markdown: String,
        searchTerm: String,
    ): List<PinTopicSuggestion> = accountClient.withAuthenticatedClient { _, _ ->
        val request = PinTopicSuggestionRequest(title, compilePinMarkdown(markdown).html)
        currentCoroutineContext().ensureActive()
        if (!accountClient.load().login) throw ZhihuLoginRequiredException()
        val response = accountClient
            .post(
                "https://api.zhihu.com/content/publish/topics/recommend?" +
                    "recommend_type=pin&key_word=${searchTerm.encodeURLParameter(spaceToPlus = true)}",
            ) {
                contentType(ContentType.Application.Json)
                setBody(request)
            }.raiseForStatus()
            .json<PinTopicSuggestionResponse>()
        currentCoroutineContext().ensureActive()
        response.data.list
    }

    suspend fun save(
        title: String,
        markdown: String,
        images: List<UploadedZhihuImage>,
    ): Unit = accountClient.withAuthenticatedClient { _, cookies ->
        val payload = buildPinContentPayload(title, compilePinMarkdown(markdown), images)
        currentCoroutineContext().ensureActive()
        val xsrf = cookies["_xsrf"]
        check(xsrf != null) { ContentStrings.pinSaveXsrfMissing }
        accountClient
            .post("https://api.zhihu.com/content/drafts") {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Referrer, "https://www.zhihu.com/")
                header("x-xsrftoken", xsrf)
                setBody(PinContentRequest(data = payload))
            }.raiseForStatus()
        currentCoroutineContext().ensureActive()
    }

    suspend fun publish(
        title: String,
        markdown: String,
        images: List<UploadedZhihuImage>,
    ): Long = accountClient.withAuthenticatedClient { _, cookies ->
        val payload = buildPinContentPayload(title, compilePinMarkdown(markdown), images)
        currentCoroutineContext().ensureActive()
        val xsrf = cookies["_xsrf"]
        check(xsrf != null) { ContentStrings.pinPublishXsrfMissing }
        val response = accountClient
            .post("https://www.zhihu.com/api/v4/content/publish") {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Referrer, "https://www.zhihu.com/")
                header("x-xsrftoken", xsrf)
                setBody(PinContentRequest(data = payload))
            }.raiseForStatus()
            .json<DataHolder.ContentPublishResponse>()
        currentCoroutineContext().ensureActive()
        if (response.message != "success") {
            error(ContentStrings.publishErrorResponse(response.message ?: "unknown", response))
        }
        parsePublishContentId(response.data?.result ?: error(ContentStrings.publishResultMissing))
            ?: error(ContentStrings.publishIdMissing)
    }
}

private fun buildPinContentPayload(
    title: String,
    content: CompiledPinMarkdown,
    images: List<UploadedZhihuImage>,
): PinContentPayload =
    PinContentPayload(
        publish = PublishTrace(traceId = newPublishTraceId()),
        title = title
            .takeIf { it.isNotBlank() }
            ?.let { PinContentTitle(title = it) },
        hybrid = content.html
            .takeIf { it.isNotBlank() }
            ?.let {
                PinContentHybrid(
                    html = it,
                    textLength = calculatePinHtmlTextLength(it),
                )
            },
        media = images
            .takeIf { it.isNotEmpty() }
            ?.let { uploadedImages ->
                PinContentMedia(
                    medias = uploadedImages.map { image ->
                        PinContentMediaItem(
                            image = PinContentImage(
                                height = image.rawHeight,
                                width = image.rawWidth,
                                url = image.url,
                                originalUrl = image.originalUrl,
                                watermark = image.watermarkMode
                                    ?: image.watermark?.let { if (it) "watermark" else "original" },
                                watermarkUrl = image.watermarkUrl,
                            ),
                        )
                    },
                )
            },
        topic = content.topics
            .takeIf { it.isNotEmpty() }
            ?.map { it.copy(topicName = "#${it.topicName}#") }
            ?.let(::PinContentTopic),
    )

private fun calculatePinHtmlTextLength(html: String): Int =
    Ksoup
        .parseBodyFragment(html)
        .body()
        .text()
        .length

@Serializable
private data class PinContentRequest(
    val action: String = "pin",
    val data: PinContentPayload,
)

@Serializable
private data class PinContentPayload(
    val publish: PublishTrace,
    val commentsPermission: PublishCommentsPermission = PublishCommentsPermission(),
    @SerialName("extra_info")
    val extraInfo: PinContentExtraInfo = PinContentExtraInfo(),
    val draft: PinContentDraft = PinContentDraft(),
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val title: PinContentTitle? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val hybrid: PinContentHybrid? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val media: PinContentMedia? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val topic: PinContentTopic? = null,
)

@Serializable
private data class PinContentExtraInfo(
    @SerialName("view_permission")
    val viewPermission: String = "all",
    val publisher: String = "pc",
)

@Serializable
private data class PinContentDraft(
    val disabled: Int = 1,
)

@Serializable
private data class PinContentTitle(
    val title: String,
)

@Serializable
private data class PinContentHybrid(
    val html: String,
    val textLength: Int,
)

@Serializable
private data class PinContentMedia(
    val medias: List<PinContentMediaItem>,
)

@Serializable
private data class PinContentMediaItem(
    val image: PinContentImage,
)

@Serializable
private data class PinContentImage(
    val height: Int,
    val width: Int,
    val url: String,
    val originalUrl: String,
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val watermark: String? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val watermarkUrl: String? = null,
)

@Serializable
private data class PinContentTopic(
    val topics: List<PinContentTopicItem> = emptyList(),
)

@Serializable
data class PinContentTopicItem(
    @SerialName("topic_id")
    val topicId: String,
    @SerialName("topic_name")
    val topicName: String,
)

@Serializable
private data class PinTopicSuggestionRequest(
    val title: String,
    val content: String,
)

@Serializable
private data class PinTopicSuggestionResponse(
    val data: PinTopicSuggestionData = PinTopicSuggestionData(),
)

@Serializable
private data class PinTopicSuggestionData(
    val list: List<PinTopicSuggestion> = emptyList(),
)

@Serializable
data class PinTopicSuggestion(
    val id: String,
    val name: String,
    val topicId: Long,
    val discussCount: String = "",
)
