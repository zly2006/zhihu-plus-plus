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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.ZhidaSummarySsePayload
import com.github.zly2006.zhihu.util.buildZhidaSummaryRequest
import com.github.zly2006.zhihu.util.decodeZhidaAnswerData
import com.github.zly2006.zhihu.util.decodeZhidaStreamErrorMessage
import com.github.zly2006.zhihu.util.mergeSummaryChunk
import com.github.zly2006.zhihu.util.parseZhidaSsePayload
import com.github.zly2006.zhihu.util.serializeZhidaSummaryRequest
import com.github.zly2006.zhihu.util.signZhihuFetchRequest
import io.ktor.client.HttpClient
import io.ktor.client.request.accept
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ArticleAiSummaryController internal constructor(
    private val article: Article,
    private val httpClient: HttpClient?,
    private val scope: () -> CoroutineScope,
    private val readTitle: () -> String,
) {
    var text by mutableStateOf("")
        private set
    private var errorText by mutableStateOf<(() -> String)?>(null)
    val errorMessage: String? get() = errorText?.invoke()
    var loading by mutableStateOf(false)
        private set
    private var activeJob: Job? = null

    fun request(environment: ZhihuApiEnvironment) {
        if (httpClient == null) {
            errorText = { DomainStrings.summaryNoClient }
            return
        }
        val owner = httpClient
        val account = environment.accountClient
        activeJob?.cancel()
        activeJob = scope().launch(start = CoroutineStart.LAZY) {
            val requestJob = currentCoroutineContext().job

            fun ensureCurrentOwner() {
                requestJob.ensureActive()
                if (!account.isCurrent || environment.accountClient !== account || environment.httpClient() !== owner) {
                    throw CancellationException("总结期间账户已切换")
                }
            }

            try {
                ensureCurrentOwner()
                loading = true
                errorText = null
                text = ""
                val contentType = when (article.type) {
                    ArticleType.Answer -> "answer"
                    ArticleType.Article -> "article"
                }
                val request = buildZhidaSummaryRequest(
                    contentId = article.id,
                    contentType = contentType,
                    title = readTitle().ifBlank { "知乎内容" },
                )
                account.withAuthenticatedClient { client, cookies ->
                    if (client !== owner) throw CancellationException("总结期间账户已切换")
                    client
                        .preparePost("https://www.zhihu.com/ai_ingress/stream/completion") {
                            accept(ContentType.Text.EventStream)
                            contentType(ContentType.Application.Json)
                            header("x-xsrftoken", cookies["_xsrf"].orEmpty())
                            setBody(serializeZhidaSummaryRequest(request))
                            signZhihuFetchRequest(cookies)
                        }.execute { response ->
                            ensureCurrentOwner()
                            if (!response.status.isSuccess()) {
                                val errorBody = response.bodyAsText()
                                val status = response.status.value
                                val message = parseSummaryErrorMessage(errorBody)
                                throw DisplayFailure { message ?: DomainStrings.summaryHttpFailed(status) }
                            }

                            val channel = response.bodyAsChannel()
                            var seenAnswerEvent = false
                            var streamEnded = false
                            var frameEvent: String? = null
                            val frameDataLines = mutableListOf<String>()

                            fun handlePayload(payload: ZhidaSummarySsePayload) {
                                ensureCurrentOwner()
                                when (payload.event.lowercase()) {
                                    "answer" -> {
                                        val answer = decodeZhidaAnswerData(payload.data) ?: return
                                        if (answer.summary.isBlank()) return
                                        seenAnswerEvent = true
                                        text = if (answer.delta) {
                                            mergeSummaryChunk(text, answer.summary)
                                        } else {
                                            answer.summary
                                        }
                                    }
                                    "error" -> {
                                        val message = decodeZhidaStreamErrorMessage(payload.data)
                                        throw DisplayFailure { message ?: DomainStrings.summaryFailed }
                                    }
                                    "end" -> streamEnded = true
                                    else -> Unit
                                }
                            }

                            fun flushFrame() {
                                if (frameDataLines.isEmpty()) return
                                val joinedData = frameDataLines.joinToString("\n")
                                frameDataLines.clear()
                                val payload = parseZhidaSsePayload(joinedData, frameEvent) ?: return
                                handlePayload(payload)
                            }

                            while (!streamEnded) {
                                val line = channel.readLine() ?: break
                                when {
                                    line.startsWith("event:") -> {
                                        frameEvent = line.substringAfter("event:").trim()
                                    }
                                    line.startsWith("data:") -> {
                                        frameDataLines += line.substringAfter("data:")
                                    }
                                    line.isBlank() -> {
                                        flushFrame()
                                        frameEvent = null
                                    }
                                    line.startsWith(":") -> Unit
                                    else -> Unit
                                }
                            }

                            ensureCurrentOwner()
                            if (!streamEnded) {
                                flushFrame()
                            }

                            if (!seenAnswerEvent || text.isBlank()) {
                                errorText = { DomainStrings.summaryEmpty }
                            }
                        }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureCurrentOwner()
                AppLog.e("ArticleViewModel", "Failed to summarize article", e)
                errorText = { e.message ?: DomainStrings.summaryFailed }
            } finally {
                if (activeJob === requestJob) {
                    activeJob = null
                    loading = false
                }
            }
        }
        activeJob?.start()
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        loading = false
    }

    private fun parseSummaryErrorMessage(responseBody: String): String? = runCatching {
        val json = ZhihuJson.json.parseToJsonElement(responseBody).jsonObject
        json["error"]
            ?.jsonObject
            ?.get("message")
            ?.jsonPrimitive
            ?.contentOrNull
            ?: json["message"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()
}
