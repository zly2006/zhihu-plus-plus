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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.data.AigcVoteFlagRequest
import com.github.zly2006.zhihu.data.AigcVoteFlagResponse
import com.github.zly2006.zhihu.data.AigcVoteFlagStatusResponse
import com.github.zly2006.zhihu.data.AigcVoteFlagSubmission
import com.github.zly2006.zhihu.data.AigcVoteNamedVoter
import com.github.zly2006.zhihu.data.AigcVoteReadEvent
import com.github.zly2006.zhihu.data.AigcVoteReadEventsRequest
import com.github.zly2006.zhihu.data.AigcVoteReadEventsResponse
import com.github.zly2006.zhihu.data.AigcVoteReadEvidence
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.ZhihuFetchSignature
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.time.Clock

enum class AigcFlagOperation { Idle, Checking, Submitting }

class ArticleAigcController internal constructor(
    private val article: Article,
    private val userMessages: UserMessageSink,
    private val scope: () -> CoroutineScope,
    private val titleValue: () -> String,
    private val contentValue: () -> String,
    private val updatedAtValue: () -> Long,
    private val createdAtValue: () -> Long,
    private val authorIdValue: () -> String,
    private val authorUrlTokenValue: () -> String,
    private val authorNameValue: () -> String,
) {
    private val title: String
        get() = titleValue()
    private val content: String
        get() = contentValue()
    private val updatedAt: Long
        get() = updatedAtValue()
    private val createdAt: Long
        get() = createdAtValue()
    private val authorId: String
        get() = authorIdValue()
    private val authorUrlToken: String
        get() = authorUrlTokenValue()
    private val authorName: String
        get() = authorNameValue()

    var operation by mutableStateOf(AigcFlagOperation.Idle)
        private set
    private var errorText by mutableStateOf<(() -> String)?>(null)
    val errorMessage: String? get() = errorText?.invoke()
    var credit by mutableIntStateOf(0)
        private set
    var progress by mutableIntStateOf(0)
        private set
    var creditCap by mutableIntStateOf(5)
        private set
    var creditBypassAvailable by mutableStateOf(false)
        private set
    var voterName by mutableStateOf("")
        private set
    var namedVoters by mutableStateOf<List<AigcVoteNamedVoter>>(emptyList())
        private set

    /** 自家后端支持人数：在 Zhihu++ 服务中把该内容标记为 AIGC 的有效用户数。 */
    var effectiveFlagCount by mutableIntStateOf(0)
        private set
    var currentVersionFlagCount by mutableIntStateOf(0)
        private set

    /** 外部来源支持人数：仅来自 zhihuai.sx349.xyz 的支持票投票人数。 */
    var externalVoterCount by mutableIntStateOf(0)
        private set

    /** 展示用 AIGC 支持总人数：自家后端支持人数 + zhihuai 外部支持人数。 */
    val supportVoterCount: Int
        get() = effectiveFlagCount + externalVoterCount
    var flagged by mutableStateOf(false)
        private set

    private var maxScrollRatio by mutableFloatStateOf(0f)
    private var readSyncStarted = false
    private val openedAtEpochSeconds = Clock.System.now().epochSeconds

    fun updateReadProgress(
        currentScroll: Int,
        maxScroll: Int,
    ) {
        val ratio = when {
            content.isBlank() -> 0f
            maxScroll <= 0 -> 1f
            else -> (currentScroll.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
        }
        if (ratio > maxScrollRatio) {
            maxScrollRatio = ratio
        }
    }

    fun isEvidenceReady(): Boolean = currentAigcReadEvidence().isEligibleForCredit()

    fun loadFlagStatus(environment: AigcVoteEnvironment) {
        if (operation != AigcFlagOperation.Idle || !environment.accountClient.isCurrent) return
        val voter = environment.aigcVoteVoter()
        voterName = voter?.name.orEmpty()
        if (!environment.isAigcVoteEnabled()) return
        val client = environment.aigcVoteHttpClient()

        scope().launch {
            if (operation != AigcFlagOperation.Idle) return@launch
            operation = AigcFlagOperation.Checking
            errorText = null
            try {
                val response = client
                    .get(
                        "${environment.aigcVoteBaseUrl().trimEnd('/')}/v1/contents/" +
                            "${aigcContentType()}/${article.id}/aigc-flag",
                    ) {
                        parameter("client_id", environment.aigcVoteClientId())
                        voter?.let {
                            parameter("voter_id", it.id)
                            parameter("voter_name", it.name)
                            it.urlToken?.takeIf(String::isNotBlank)?.let { token -> parameter("voter_url_token", token) }
                        }
                    }.requireAigcSuccess()
                    .body<AigcVoteFlagStatusResponse>()
                if (!environment.accountClient.isCurrent) return@launch
                flagged = response.myFlagged
                credit = response.credit
                progress = response.progress
                creditCap = response.cap
                creditBypassAvailable = response.creditBypassAvailable
                effectiveFlagCount = response.effectiveFlagCount
                namedVoters = response.voters
                externalVoterCount = response.externalSource?.voterCount ?: 0
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e("ArticleViewModel", "Failed to load AIGC vote status", e)
                errorText = { e.message ?: DomainStrings.aigcStatusFailed }
            } finally {
                operation = AigcFlagOperation.Idle
            }
        }
    }

    fun syncReadIfEligible(environment: AigcVoteEnvironment) {
        if (readSyncStarted || content.isBlank() || !environment.accountClient.isCurrent) return
        val evidence = currentAigcReadEvidence()
        val contentUpdatedAt = currentContentUpdatedAt()
        if (!evidence.isEligibleForCredit() || contentUpdatedAt <= 0) return
        // 滚动只累积阅读进度，真正发送前才核对当前账号和持久化开关。
        if (!environment.isAigcVoteEnabled()) return
        val client = environment.aigcVoteHttpClient()
        readSyncStarted = true

        scope().launch {
            try {
                val event = AigcVoteReadEvent(
                    contentType = aigcContentType(),
                    contentId = article.id.toString(),
                    title = title,
                    authorHash = currentAuthorHash(),
                    contentHtml = content,
                    contentUpdatedAt = contentUpdatedAt,
                    evidence = evidence,
                )
                val response = client
                    .post("${environment.aigcVoteBaseUrl().trimEnd('/')}/v1/read-events:batch") {
                        contentType(ContentType.Application.Json)
                        setBody(AigcVoteReadEventsRequest(environment.aigcVoteClientId(), listOf(event.toRequestEvent())))
                    }.requireAigcSuccess()
                    .body<AigcVoteReadEventsResponse>()
                if (!environment.accountClient.isCurrent) return@launch
                credit = response.credit
                progress = response.progress
                creditCap = response.cap
                errorText = null
            } catch (e: CancellationException) {
                readSyncStarted = false
                throw e
            } catch (e: Exception) {
                AppLog.e("ArticleViewModel", "Failed to sync AIGC read event", e)
                errorText = { e.message ?: DomainStrings.aigcCreditSyncFailed }
                readSyncStarted = false
            }
        }
    }

    private fun reject(reason: () -> String) {
        errorText = reason
        userMessages.showShortMessage(reason())
    }

    fun submitFlag(environment: AigcVoteEnvironment) {
        if (operation != AigcFlagOperation.Idle || !environment.accountClient.isCurrent) return
        if (!environment.isAigcVoteEnabled()) return reject { DomainStrings.aigcNotConfigured }
        if (content.isBlank()) return reject { DomainStrings.articleNotReady }
        val voter = environment.aigcVoteVoter()
        voterName = voter?.name.orEmpty()
        if (voter == null) return reject { DomainStrings.aigcLoginNeeded }
        if (credit <= 0 && !flagged && !creditBypassAvailable) return reject { DomainStrings.aigcNoCredit }
        if (!creditBypassAvailable && !isEvidenceReady()) return reject { DomainStrings.aigcReadMore }
        val client = environment.aigcVoteHttpClient()

        scope().launch {
            if (operation != AigcFlagOperation.Idle) return@launch
            operation = AigcFlagOperation.Submitting
            errorText = null
            try {
                val submission = AigcVoteFlagSubmission(
                    contentType = aigcContentType(),
                    contentId = article.id.toString(),
                    voter = voter,
                    title = title,
                    authorHash = currentAuthorHash(),
                    contentHtml = content,
                    contentUpdatedAt = currentContentUpdatedAt(),
                    evidence = currentAigcReadEvidence(),
                )
                val response = client
                    .post(
                        "${environment.aigcVoteBaseUrl().trimEnd('/')}/v1/contents/" +
                            "${submission.contentType}/${submission.contentId}/aigc-flag",
                    ) {
                        contentType(ContentType.Application.Json)
                        setBody(
                            AigcVoteFlagRequest(
                                clientId = environment.aigcVoteClientId(),
                                voter = submission.voter,
                                title = submission.title,
                                authorHash = submission.authorHash,
                                contentHtml = submission.contentHtml,
                                contentUpdatedAt = submission.contentUpdatedAt,
                                evidence = submission.evidence.toFlagEvidence(),
                            ),
                        )
                    }.requireAigcSuccess()
                    .body<AigcVoteFlagResponse>()
                if (!environment.accountClient.isCurrent) return@launch
                flagged = response.myFlagged
                credit = response.credit
                creditBypassAvailable = response.creditBypassAvailable
                effectiveFlagCount = response.effectiveFlagCount
                currentVersionFlagCount = response.currentVersionFlagCount
                namedVoters = response.voters
                externalVoterCount = response.externalSource?.voterCount ?: 0
                userMessages.showShortMessage(DomainStrings.aigcFlagSaved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e("ArticleViewModel", "AIGC flag failed", e)
                errorText = { e.message ?: DomainStrings.aigcFlagFailed }
                userMessages.showShortMessage(DomainStrings.aigcFlagFailedDetail(e.message.orEmpty()))
            } finally {
                operation = AigcFlagOperation.Idle
            }
        }
    }

    private fun currentAigcReadEvidence(): AigcVoteReadEvidence {
        val nowEpochSeconds = Clock.System.now().epochSeconds
        return AigcVoteReadEvidence(
            foregroundDurationMs = (nowEpochSeconds - openedAtEpochSeconds).coerceAtLeast(0) * 1_000,
            maxScrollRatio = maxScrollRatio.toDouble(),
            openedAtEpochSeconds = openedAtEpochSeconds,
        )
    }

    private fun currentContentUpdatedAt(): Long = when {
        updatedAt > 0L -> updatedAt
        createdAt > 0L -> createdAt
        else -> 0L
    }

    private fun currentAuthorHash(): String = ZhihuFetchSignature.md5Hex(
        authorId.ifBlank { authorUrlToken.ifBlank { authorName } },
    )

    private fun aigcContentType(): String = when (article.type) {
        ArticleType.Answer -> "answer"
        ArticleType.Article -> "article"
    }
}

@Serializable
private data class AigcVoteServiceError(
    val error: String,
)

/** 第三方服务失败不走知乎风控，保留 HTTP 状态及服务返回的业务原因。 */
private suspend fun HttpResponse.requireAigcSuccess(): HttpResponse {
    if (status.isSuccess()) return this
    val responseBody = bodyAsText()
    val detail = runCatching { ZhihuJson.json.decodeFromString<AigcVoteServiceError>(responseBody).error }.getOrNull()
    throw IllegalStateException("HTTP ${status.value} ${status.description}" + detail?.let { ": $it" }.orEmpty())
}
