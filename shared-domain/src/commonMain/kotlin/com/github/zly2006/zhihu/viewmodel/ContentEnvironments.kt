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

import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.data.AigcVoteVoter
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.viewmodel.filter.FilterableContent
import com.github.zly2006.zhihu.viewmodel.filter.KeywordScope
import io.ktor.client.HttpClient

interface MobileHomeFeedEnvironment : ZhihuApiEnvironment {
    suspend fun handleMobileHomeFeedFailure(error: Exception) {
        handleFetchFailure("AndroidHomeFeedViewModel", error)
    }
}

interface ContentOpenEnvironment {
    /** 宿主持有本地历史；初始化和保存失败不得影响正文，取消仍须传播。 */
    suspend fun recordHistoryVisit(destination: NavDestination)

    suspend fun recordContentOpenEvent(
        destination: NavDestination,
        questionId: Long? = null,
        openFrom: String = "",
    )
}

interface AigcVoteEnvironment {
    val accountClient: ZhihuAccountClient

    fun isAigcVoteEnabled(): Boolean

    fun aigcVoteHttpClient(): HttpClient

    fun aigcVoteBaseUrl(): String

    fun aigcVoteClientId(): String

    fun aigcVoteVoter(): AigcVoteVoter?
}

interface ContentBlocklistEnvironment {
    suspend fun isUserBlocked(userId: String): Boolean

    suspend fun isQuestionAuthorBlocked(userId: String): Boolean

    suspend fun blockedUserIds(): Set<String>

    suspend fun addBlockedUser(
        userId: String,
        userName: String,
        urlToken: String? = null,
        avatarUrl: String? = null,
    )

    suspend fun addBlockedQuestionAuthor(
        userId: String,
        userName: String,
        urlToken: String? = null,
        avatarUrl: String? = null,
    )

    suspend fun addBlockedTopic(topicId: String, topicName: String)

    suspend fun addBlockedKeyword(keyword: String, scope: KeywordScope)

    suspend fun removeBlockedUser(userId: String)

    suspend fun removeBlockedQuestionAuthor(userId: String)
}

interface LocalRecommendationEnvironment : ZhihuApiEnvironment {
    suspend fun showLocalRecommendationDatabaseError() = Unit
}

interface ClipboardEnvironment {
    /** 等待平台确认写入；失败抛异常，取消继续传播。 */
    suspend fun setPlainTextClipboard(
        label: String,
        text: String,
    )
}

interface FeedDisplayEnvironment {
    fun feedDisplaySettings(): FeedDisplaySettings

    val reverseBlockEnabled: Boolean
        get() = feedDisplaySettings().reverseBlock
}

interface ContentLoadEnvironment :
    ZhihuApiEnvironment,
    ContentOpenEnvironment,
    FeedDisplayEnvironment {
    val historyRecordingEnabled: Boolean

    suspend fun openedAnswerIds(ids: List<Long>): Set<Long>
}

interface ProfileLoadEnvironment :
    ContentLoadEnvironment,
    ContentBlocklistEnvironment

interface ArticleLoadEnvironment :
    ContentLoadEnvironment,
    AigcVoteEnvironment {
    /** 页面借用 runtime 按账号客户端共享的导航状态，不自行创建或关闭。 */
    val answerSwitchState: ArticleAnswerSwitchData
}

/** 列表只消费请求、过滤及失败反馈，不获得详情历史、导出或剪贴板能力。 */
interface PaginationEnvironment :
    MobileHomeFeedEnvironment,
    LocalRecommendationEnvironment,
    ContentBlocklistEnvironment,
    FeedDisplayEnvironment {
    fun showNlpBlockedMessage(blocked: Collection<FilterableContent>) = Unit
}

/** 页面入口装配的能力集合；业务方法仍声明实际使用的窄接口。 */
interface PageEnvironment :
    PaginationEnvironment,
    ClipboardEnvironment,
    ProfileLoadEnvironment,
    ArticleLoadEnvironment
