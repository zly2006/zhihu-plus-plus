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

package com.github.zly2006.zhihu.runtime.environment

import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.data.AigcVoteVoter
import com.github.zly2006.zhihu.data.HISTORY_RECORDING_ENABLED_KEY
import com.github.zly2006.zhihu.data.LocalHistoryStorage
import com.github.zly2006.zhihu.filter.ContentOpenEventSupport
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.runtime.data.localHistoryStorage
import com.github.zly2006.zhihu.runtime.storage.filter.getContentFilterDatabase
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.viewmodel.ArticleAnswerSwitchData
import com.github.zly2006.zhihu.viewmodel.FeedDisplaySettings
import com.github.zly2006.zhihu.viewmodel.PageEnvironment
import com.github.zly2006.zhihu.viewmodel.filter.BlockedKeyword
import com.github.zly2006.zhihu.viewmodel.filter.BlockedQuestionAuthor
import com.github.zly2006.zhihu.viewmodel.filter.BlockedTopic
import com.github.zly2006.zhihu.viewmodel.filter.BlockedUser
import com.github.zly2006.zhihu.viewmodel.filter.ContentType
import com.github.zly2006.zhihu.viewmodel.filter.KeywordScope
import com.github.zly2006.zhihu.viewmodel.filter.KeywordType
import io.ktor.client.HttpClient

abstract class StoredPageEnvironment(
    final override val accountClient: ZhihuAccountClient,
    override val allowGuestAccess: Boolean,
    private val settings: SettingsStore,
) : PageEnvironment {
    private val contentResources = AccountContentResources.forClient(accountClient, settings)
    final override val answerSwitchState: ArticleAnswerSwitchData
        get() = contentResources.answerSwitchState

    final override fun isAigcVoteEnabled(): Boolean = contentResources.aigcVoteEnvironment.isAigcVoteEnabled()

    final override fun aigcVoteHttpClient(): HttpClient = contentResources.aigcVoteEnvironment.aigcVoteHttpClient()

    final override fun aigcVoteBaseUrl(): String = contentResources.aigcVoteEnvironment.aigcVoteBaseUrl()

    final override fun aigcVoteClientId(): String = contentResources.aigcVoteEnvironment.aigcVoteClientId()

    final override fun aigcVoteVoter(): AigcVoteVoter? = contentResources.aigcVoteEnvironment.aigcVoteVoter()

    protected val contentFilterDatabase by lazy { getContentFilterDatabase() }
    override val historyRecordingEnabled: Boolean
        get() = settings.getBoolean(HISTORY_RECORDING_ENABLED_KEY, true)

    override fun feedDisplaySettings(): FeedDisplaySettings = settings.readBatch { FeedDisplaySettings(this) }

    override val reverseBlockEnabled: Boolean
        get() = settings.getBoolean("reverseBlock", false)

    override suspend fun openedAnswerIds(ids: List<Long>): Set<Long> = ContentOpenEventSupport
        .getAlreadyOpenedContentIds(contentFilterDatabase, ids.map { ContentType.ANSWER to it.toString() })
        .mapNotNull { it.substringAfter(':', "").toLongOrNull() }
        .toSet()

    override suspend fun recordHistoryVisit(destination: NavDestination) {
        LocalHistoryStorage.recordVisit(destination) { localHistoryStorage }
    }

    override suspend fun isUserBlocked(userId: String): Boolean =
        contentFilterDatabase.blockedUserDao().isUserBlocked(userId)

    override suspend fun isQuestionAuthorBlocked(userId: String): Boolean =
        contentFilterDatabase.blockedQuestionAuthorDao().isUserBlocked(userId)

    override suspend fun blockedUserIds(): Set<String> = contentFilterDatabase
        .blockedUserDao()
        .getAllUsers()
        .map { it.userId }
        .toSet()

    override suspend fun addBlockedUser(
        userId: String,
        userName: String,
        urlToken: String?,
        avatarUrl: String?,
    ) {
        contentFilterDatabase.blockedUserDao().insertUser(
            BlockedUser(
                userId = userId,
                userName = userName,
                urlToken = urlToken,
                avatarUrl = avatarUrl,
            ),
        )
    }

    override suspend fun addBlockedQuestionAuthor(
        userId: String,
        userName: String,
        urlToken: String?,
        avatarUrl: String?,
    ) {
        contentFilterDatabase.blockedQuestionAuthorDao().insertUser(
            BlockedQuestionAuthor(
                userId = userId,
                userName = userName,
                urlToken = urlToken,
                avatarUrl = avatarUrl,
            ),
        )
    }

    override suspend fun addBlockedTopic(topicId: String, topicName: String) {
        contentFilterDatabase.blockedTopicDao().insertTopic(BlockedTopic(topicId = topicId, topicName = topicName))
    }

    override suspend fun addBlockedKeyword(keyword: String, scope: KeywordScope) {
        contentFilterDatabase.blockedKeywordDao().insertKeyword(
            BlockedKeyword(keyword = keyword.trim(), keywordType = KeywordType.NLP_SEMANTIC.name, scope = scope.name),
        )
    }

    override suspend fun removeBlockedUser(userId: String) {
        contentFilterDatabase.blockedUserDao().deleteUserById(userId)
    }

    override suspend fun removeBlockedQuestionAuthor(userId: String) {
        contentFilterDatabase.blockedQuestionAuthorDao().deleteUserById(userId)
    }

    override suspend fun recordContentOpenEvent(
        destination: NavDestination,
        questionId: Long?,
        openFrom: String,
    ) {
        ContentOpenEventSupport.recordOpenEvent(
            database = contentFilterDatabase,
            destination = destination,
            questionId = questionId,
            openFrom = openFrom,
        )
    }

    override suspend fun handleFetchFailure(tag: String?, error: Exception) {
        AppLog.e(tag ?: "PaginationViewModel", "Failed to fetch feeds", error)
    }
}
