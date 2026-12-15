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

package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.zly2006.zhihu.account.ZhihuRequestProfile
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.decodePinContentDetail
import com.github.zly2006.zhihu.data.displayDraftTitle
import com.github.zly2006.zhihu.data.pinSummaryText
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.raiseForStatus
import com.github.zly2006.zhihu.viewmodel.ContentLoadEnvironment
import com.github.zly2006.zhihu.viewmodel.VotersPageState
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import com.github.zly2006.zhihu.viewmodel.addReadHistory
import com.github.zly2006.zhihu.viewmodel.setAuthorFollowing
import com.github.zly2006.zhihu.viewmodel.setPinLiked
import com.github.zly2006.zhihu.viewmodel.voteOnPinPoll
import com.github.zly2006.zhihu.viewmodel.zhihuFetchFailureText
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

internal data class PinLikeFailure(
    val targetLiked: Boolean,
    val message: () -> String,
)

internal class PinScreenData(
    private val pin: Pin,
) : ViewModel() {
    val content = mutableStateOf<DataHolder.Pin?>(null)
    val isLiked = mutableStateOf(false)
    val likeCount = mutableIntStateOf(0)
    private var likeCountRevision = 0
    var likeChanging by mutableStateOf(false)
        private set
    var likeFailure by mutableStateOf<PinLikeFailure?>(null)
        private set
    val voters = VotersPageState("https://www.zhihu.com/api/v4/pins/${pin.id}/upvoters?limit=10&offset=0")
    private var loadErrorText by mutableStateOf<(() -> String)?>(null)
    val loadError: String? get() = loadErrorText?.invoke()
    var pollVotingOptionId by mutableStateOf<String?>(null)
        private set
    private var pollErrorText by mutableStateOf<(() -> String)?>(null)
    val pollError: String? get() = pollErrorText?.invoke()
    val refreshEnabled: Boolean get() = !likeChanging && pollVotingOptionId == null
    val isLoading = mutableStateOf(false)
    val authorFollowChanging = mutableStateOf(false)
    val authorFollowError = mutableStateOf<String?>(null)
    var contentClient: HttpClient? = null
        private set
    private var detailLoadJob: Job? = null
    private var detailLoadClient: HttpClient? = null
    private var detailLoadGeneration = 0
    private var authorFollowJob: Job? = null
    private var authorFollowGeneration = 0

    override fun onCleared() {
        detailLoadGeneration++
        detailLoadJob?.cancel()
        cancelAuthorFollow()
        super.onCleared()
    }

    fun canFollowAuthor(environment: ZhihuApiEnvironment): Boolean {
        val pin = content.value ?: return false
        return contentClient === environment.httpClient() &&
            environment.isLoggedIn &&
            !pin.selfCreate &&
            pin.author.id.isNotBlank() &&
            pin.author.id != environment.accountClient
                .load()
                .profile
                ?.id &&
            pin.author.urlToken.isNotBlank()
    }

    fun cancelAuthorFollow() {
        authorFollowGeneration++
        authorFollowJob?.cancel()
        authorFollowJob = null
        authorFollowChanging.value = false
        authorFollowError.value = null
    }

    suspend fun toggleAuthorFollow(environment: ZhihuApiEnvironment) {
        if (!canFollowAuthor(environment) || isLoading.value || authorFollowChanging.value) return
        val pin = content.value ?: return
        val owner = contentClient ?: return
        val following = !pin.author.isFollowing
        val generation = ++authorFollowGeneration
        authorFollowChanging.value = true
        authorFollowError.value = null
        authorFollowJob = currentCoroutineContext()[Job]
        try {
            environment.setAuthorFollowing(owner, pin.author.urlToken, following)
            if (generation != authorFollowGeneration || !canFollowAuthor(environment)) return
            val current = content.value ?: return
            if (current.author.id == pin.author.id && current.author.urlToken == pin.author.urlToken) {
                content.value = current.copy(author = current.author.copy(isFollowing = following))
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (generation == authorFollowGeneration && environment.httpClient() === owner) {
                authorFollowError.value = if (following) ContentStrings.followFailedRetry else ContentStrings.unfollowFailedRetry
            }
        } finally {
            if (generation == authorFollowGeneration) {
                authorFollowChanging.value = false
                authorFollowJob = null
            }
        }
    }

    fun loadMoreVoters(environment: ZhihuApiEnvironment, reset: Boolean) {
        // 关掉名单后请求仍可返回。旧总数不能覆盖已确认的点赞，也不能参与点赞回执缺少计数时的加减。
        val revision = likeCountRevision
        voters.load(environment, viewModelScope, reset) { total ->
            if (total > 0 && revision == likeCountRevision && !likeChanging && !isLoading.value) {
                likeCount.intValue = total
            }
        }
    }

    /** 重试沿用用户点击时的目标状态。刷新已确认目标时不能反向操作。 */
    suspend fun setLiked(environment: ZhihuApiEnvironment, liked: Boolean) {
        if (isLoading.value || likeChanging || liked == isLiked.value || contentClient !== environment.httpClient()) return
        val owner = environment.accountClient
        likeChanging = true
        likeFailure = null
        try {
            val count = environment.setPinLiked(pin, liked)
            isLiked.value = liked
            likeCountRevision++
            likeCount.intValue = count ?: (likeCount.intValue + if (liked) 1 else -1).coerceAtLeast(0)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (owner.isCurrent && owner === environment.accountClient) {
                likeFailure = PinLikeFailure(liked, zhihuFetchFailureText(error))
            }
        } finally {
            likeChanging = false
        }
    }

    /** 投票只提交所选选项，想法的点赞状态由单独的点赞操作维护。 */
    suspend fun submitPollVote(environment: ZhihuApiEnvironment, pollId: String, optionId: String) {
        val poll = content.value?.bottomPoll?.voting ?: return
        if (isLoading.value || pollVotingOptionId != null || contentClient !== environment.httpClient()) return
        if (poll.id != pollId || poll.isVoted || !poll.acceptsVote() || poll.options.none { it.id == optionId }) return
        val owner = environment.accountClient
        pollVotingOptionId = optionId
        pollErrorText = null
        try {
            environment.voteOnPinPoll(pollId, optionId)
            if (owner.isCurrent && owner === environment.accountClient) {
                content.value = content.value?.withSelectedPinPollOption(pollId, optionId)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (owner.isCurrent && owner === environment.accountClient) pollErrorText = zhihuFetchFailureText(error)
        } finally {
            pollVotingOptionId = null
        }
    }

    suspend fun load(environment: ContentLoadEnvironment) {
        val client = environment.httpClient()
        if (isLoading.value && detailLoadClient === client) return
        if (!refreshEnabled && contentClient === client) return
        detailLoadJob?.cancel()
        cancelAuthorFollow()
        val generation = ++detailLoadGeneration
        detailLoadClient = client
        detailLoadJob = currentCoroutineContext()[Job]
        isLoading.value = true
        loadErrorText = null
        try {
            environment.addReadHistory(pin.id.toString(), "pin")
            currentCoroutineContext().ensureActive()
            if (generation != detailLoadGeneration || environment.httpClient() !== client) {
                throw CancellationException("加载已失效")
            }
            val jsonObject = environment
                .get("https://api.zhihu.com/v2/pins/${pin.id}", profile = ZhihuRequestProfile.Mobile)
                .raiseForStatus()
                .body<JsonObject>()
            val loadedPin = decodePinContentDetail(jsonObject)
            if (loadedPin.id.toLongOrNull() != pin.id) throw DisplayFailure { DomainStrings.invalidResponse }
            currentCoroutineContext().ensureActive()
            if (generation != detailLoadGeneration || environment.httpClient() !== client) {
                throw CancellationException("加载已失效")
            }
            val historyEntry = withContext(Dispatchers.Default) {
                val text = loadedPin.content.filterIsInstance<DataHolder.Pin.ContentText>().firstOrNull()
                val summary = text?.content?.pinSummaryText()?.takeIf(String::isNotBlank)
                    ?: loadedPin.contentHtml.pinSummaryText().takeIf(String::isNotBlank)
                    ?: loadedPin.excerptTitle.pinSummaryText().takeIf(String::isNotBlank)
                    ?: loadedPin.content.filterIsInstance<DataHolder.Pin.ContentLinkCard>().firstNotNullOfOrNull { it.displayDraftTitle }
                pin.copy(
                    authorName = loadedPin.author.name,
                    excerpt = listOfNotNull(text?.title, summary)
                        .filter(String::isNotBlank)
                        .distinct()
                        .joinToString("\n")
                        .take(600),
                )
            }
            if (generation != detailLoadGeneration || environment.httpClient() !== client) {
                throw CancellationException("加载已失效")
            }
            environment.recordContentOpenEvent(destination = pin)
            currentCoroutineContext().ensureActive()
            if (generation != detailLoadGeneration || environment.httpClient() !== client) {
                throw CancellationException("加载已失效")
            }
            contentClient = client
            content.value = loadedPin
            pollErrorText = null
            likeFailure = null
            isLiked.value = loadedPin.virtuals.booleanCompat("isLiked", "is_liked")
            likeCountRevision++
            likeCount.intValue = loadedPin.likeCount
            environment.recordHistoryVisit(historyEntry)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (generation == detailLoadGeneration && environment.httpClient() === client) {
                loadErrorText = zhihuFetchFailureText(error)
            }
        } finally {
            if (generation == detailLoadGeneration) {
                isLoading.value = false
                detailLoadJob = null
            }
        }
    }
}
