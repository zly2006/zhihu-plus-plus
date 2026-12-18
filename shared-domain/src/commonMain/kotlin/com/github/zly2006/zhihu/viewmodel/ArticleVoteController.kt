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
import com.github.zly2006.zhihu.data.VoteUpState
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.confirmedZhihuJson
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.reflect.KMutableProperty0

/**
 * 文章页的点赞与赞同者。点赞成功后票态、数量、赞同者总数一起更新，回答还要重拉社交文案和赞同者列表，
 * 所以这几项放在同一个类里。状态仍声明在 [ArticleViewModel] 上。
 */
internal class ArticleVoteController(
    private val article: Article,
    private val userMessages: UserMessageSink,
    private val scope: () -> CoroutineScope,
    private val voters: VotersPageState,
    voteUpStateState: KMutableProperty0<VoteUpState>,
    voteUpCountState: KMutableProperty0<Int>,
    votersTotalState: KMutableProperty0<Int>,
    votersSocialTextState: KMutableProperty0<String>,
) {
    private var voteUpState by voteUpStateState
    private var voteUpCount by voteUpCountState
    private var votersTotal by votersTotalState
    private var votersSocialText by votersSocialTextState
    private var relationshipJob: Job? = null
    var isVoting by mutableStateOf(false)
        private set

    fun toggleVoteUp(environment: ZhihuApiEnvironment, newState: VoteUpState) {
        val owner = environment.accountClient
        scope().launch(start = CoroutineStart.UNDISPATCHED) {
            isVoting = true
            try {
                val endpoint = when (article.type) {
                    ArticleType.Answer -> "https://www.zhihu.com/api/v4/answers/${article.id}/voters"
                    ArticleType.Article -> "https://www.zhihu.com/api/v4/articles/${article.id}/voters"
                }

                val response = environment
                    .post(endpoint) {
                        when (article.type) {
                            ArticleType.Answer -> setBody(mapOf("type" to newState.key))
                            ArticleType.Article -> setBody(mapOf("voting" to if (newState == VoteUpState.Up) 1 else 0))
                        }
                        contentType(ContentType.Application.Json)
                    }.confirmedZhihuJson(endpoint, HttpMethod.Post, ContentStrings::voteFailed)
                    ?: throw DisplayFailure { DomainStrings.invalidResponse }
                val count = ZhihuJson.decodeJson<ArticleVoteReceipt>(response).voteupCount
                if (count < 0) throw DisplayFailure { DomainStrings.invalidResponse }
                if (!owner.isCurrent || environment.accountClient !== owner) return@launch

                voteUpState = newState
                voteUpCount = count
                votersTotal = count
                refreshAnswerVoters(environment)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (owner.isCurrent && environment.accountClient === owner) {
                    userMessages.showShortMessage(DomainStrings.voteFailed(zhihuFetchFailureMessage(e)))
                }
            } finally {
                isVoting = false
            }
        }
    }

    fun loadMoreVoters(environment: ZhihuApiEnvironment, reset: Boolean) {
        if (article.type != ArticleType.Answer) return
        voters.load(environment, scope(), reset) { total -> votersTotal = total.takeIf { it > 0 } ?: voteUpCount }
    }

    fun refreshAnswerVoters(environment: ZhihuApiEnvironment) {
        if (article.type != ArticleType.Answer) return
        relationshipJob?.cancel()
        votersSocialText = ""
        val owner = environment.accountClient
        relationshipJob = scope().launch {
            try {
                val response = environment.fetchJson("https://www.zhihu.com/api/v4/answers/${article.id}/relationship?desktop=true", "")
                    ?: return@launch
                val endorsement = ZhihuJson.decodeJson<AnswerRelationshipEndorsement>(response)
                if (isActive && owner.isCurrent && environment.accountClient === owner) votersSocialText = endorsement.text
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e("ArticleViewModel", "Failed to load answer relationship endorsement", e)
            }
        }
        voters.cancelLoad()
        loadMoreVoters(environment, reset = true)
    }
}

@Serializable
private data class ArticleVoteReceipt(
    val voteupCount: Int,
)

@Serializable
private data class AnswerRelationshipEndorsement(
    val type: String = "",
    val text: String = "",
)
