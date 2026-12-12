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

package com.github.zly2006.zhihu.ui.components

import com.github.zly2006.zhihu.data.SegmentInfoMeta
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.util.SegmentHighlightSpan
import com.github.zly2006.zhihu.util.raiseForStatus
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

fun buildSegmentUnlikeBody(highlight: SegmentHighlightSpan): String = buildJsonObject {
    put("seg_ids", highlight.meta.segIds.joinToString(","))
}.toString()

fun buildSegmentLikeBody(highlight: SegmentHighlightSpan): String = buildJsonObject {
    if (highlight.meta.segIds.isNotEmpty()) {
        put("seg_id", highlight.meta.segIds.joinToString(","))
        if (highlight.meta.isSpan) return@buildJsonObject
    }
    put("content", highlight.text)
    put(
        "position",
        buildJsonObject {
            put(
                "start",
                buildJsonObject {
                    put("paragraph_id", highlight.paragraphId.orEmpty())
                    put("offset", highlight.startOffset ?: 0)
                },
            )
            put(
                "end",
                buildJsonObject {
                    put("paragraph_id", highlight.paragraphId.orEmpty())
                    put("offset", highlight.endOffset ?: 0)
                },
            )
        },
    )
}.toString()

fun updateSegmentMetaAfterUnlike(highlight: SegmentHighlightSpan): SegmentInfoMeta = highlight.meta.copy(
    isLike = false,
    likeCount = (highlight.meta.likeCount - 1).coerceAtLeast(0),
)

fun updateSegmentMetaAfterLike(
    highlight: SegmentHighlightSpan,
    response: JsonObject?,
): SegmentInfoMeta {
    val segId = response
        ?.get("payload")
        ?.jsonObject
        ?.get("segId")
        ?.jsonPrimitive
        ?.content
        ?.split(',')
        ?.filter(String::isNotEmpty)
        ?: highlight.meta.segIds
    return highlight.meta.copy(
        segIds = segId,
        isLike = true,
        likeCount = highlight.meta.likeCount + 1,
    )
}

/** 偏移沿用原始段落的 UTF-16 半开区间。 */
data class SegmentCreationRange(
    val paragraphId: String,
    val startOffset: Int,
    val endOffset: Int,
    val text: String,
)

enum class SegmentReactionFailure {
    LOGIN_REQUIRED,
    HTTP,
    MISSING_DATA,
    NETWORK,
}

class SegmentReactionException(
    val failure: SegmentReactionFailure,
    message: String,
    val statusCode: Int? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

/** 新建划线不传 seg_id。 */
suspend fun createSegmentReactions(
    environment: PaginationEnvironment,
    target: SegmentSelectionTarget,
    ranges: List<SegmentCreationRange>,
): List<Pair<SegmentCreationRange, String>> {
    if (!environment.isLoggedIn) {
        throw SegmentReactionException(SegmentReactionFailure.LOGIN_REQUIRED, WidgetsStrings.segmentLoginRequired)
    }
    if (ranges.size > 1) {
        throw SegmentReactionException(SegmentReactionFailure.MISSING_DATA, WidgetsStrings.singleParagraphOnly)
    }
    if (ranges.isEmpty()) return emptyList()
    if (target.contentId.isBlank() || target.contentType.isBlank()) {
        throw SegmentReactionException(SegmentReactionFailure.MISSING_DATA, WidgetsStrings.missingContentReference)
    }
    val range = ranges.single()
    if (range.text.length < 5) {
        throw SegmentReactionException(SegmentReactionFailure.MISSING_DATA, WidgetsStrings.selectionTooShort)
    }
    val url = "https://www.zhihu.com/api/v4/reaction/${target.contentType}s/${target.contentId}/segment_reaction"
    try {
        val response = environment.post(url) {
            contentType(ContentType.Application.Json)
            setBody(
                buildJsonObject {
                    put("content", range.text)
                    put(
                        "position",
                        buildJsonObject {
                            put(
                                "start",
                                buildJsonObject {
                                    put("paragraph_id", range.paragraphId)
                                    put("offset", range.startOffset)
                                },
                            )
                            put(
                                "end",
                                buildJsonObject {
                                    put("paragraph_id", range.paragraphId)
                                    put("offset", range.endOffset)
                                },
                            )
                        },
                    )
                }.toString(),
            )
        }
        if (response.status != HttpStatusCode.OK && response.status != HttpStatusCode.Created) {
            throw SegmentReactionException(
                SegmentReactionFailure.HTTP,
                WidgetsStrings.highlightHttpError(response.status.value),
                statusCode = response.status.value,
            )
        }
        val bodyText = response.bodyAsText()
        val obj = try {
            ZhihuJson.json.parseToJsonElement(bodyText) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        }
        val value = obj?.get("seg_id") ?: (obj?.get("payload") as? JsonObject)?.get("segId")
        val segId = (value as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.contentOrNull
            ?.split(',')
            ?.firstOrNull { it.isNotBlank() }
            ?: throw SegmentReactionException(SegmentReactionFailure.MISSING_DATA, WidgetsStrings.highlightMissingId)
        return listOf(range to segId)
    } catch (error: CancellationException) {
        throw error
    } catch (error: ResponseException) {
        throw SegmentReactionException(
            SegmentReactionFailure.HTTP,
            WidgetsStrings.highlightHttpError(error.response.status.value),
            statusCode = error.response.status.value,
        )
    } catch (error: IOException) {
        throw SegmentReactionException(SegmentReactionFailure.NETWORK, WidgetsStrings.highlightNetworkError, cause = error)
    }
}

suspend fun toggleSegmentLike(
    environment: PaginationEnvironment,
    highlight: SegmentHighlightSpan,
): SegmentInfoMeta {
    check(environment.isLoggedIn) { WidgetsStrings.segmentLoginRequired }
    val contentId = checkNotNull(highlight.contentId?.takeIf(String::isNotBlank)) { WidgetsStrings.missingContentId }
    val targetType = checkNotNull(highlight.contentType?.takeIf(String::isNotBlank)) { WidgetsStrings.missingContentType }
    val url = "https://www.zhihu.com/api/v4/reaction/${targetType}s/$contentId/segment_reaction"

    return if (highlight.meta.isLike) {
        val response = environment
            .delete(url) {
                contentType(ContentType.Application.Json)
                setBody(buildSegmentUnlikeBody(highlight))
            }.raiseForStatus()
        check(response.status.value in 200..299) { WidgetsStrings.segmentUnlikeHttpError(response.status.value) }
        updateSegmentMetaAfterUnlike(highlight)
    } else {
        val response = environment
            .post(url) {
                contentType(ContentType.Application.Json)
                setBody(buildSegmentLikeBody(highlight))
            }.raiseForStatus()
        check(response.status.value in 200..299) { WidgetsStrings.segmentLikeHttpError(response.status.value) }
        updateSegmentMetaAfterLike(
            highlight,
            if (response.status == HttpStatusCode.NoContent) null else response.body<JsonElement>() as? JsonObject,
        )
    }
}
