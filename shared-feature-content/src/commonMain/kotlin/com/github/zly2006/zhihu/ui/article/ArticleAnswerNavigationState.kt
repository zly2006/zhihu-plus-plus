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

package com.github.zly2006.zhihu.ui.article

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.navigation.AnswerNavigator
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.navigation.withReadingQueueSource
import com.github.zly2006.zhihu.ui.navigation.AppNavHost
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.viewmodel.ArticleAnswerSwitchData
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel.CachedAnswerContent
import com.github.zly2006.zhihu.viewmodel.ContentOpenEnvironment
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Stable
internal class ArticleAnswerNavigationState(
    private val switchState: ArticleAnswerSwitchData?,
    private val environment: ZhihuApiEnvironment,
    private val viewModel: ArticleViewModel,
    private val navigator: Navigator,
    private val navHost: AppNavHost?,
    private val entryId: String?,
    private val coroutineScope: CoroutineScope,
    private val article: Article,
) {
    private val accountClient = environment.accountClient
    var navigatingToNextAnswer by mutableStateOf(false)
        private set

    val answerNavigator: AnswerNavigator?
        get() = switchState?.navigator

    fun prepareArticle(environment: ContentOpenEnvironment) {
        val state = switchState ?: return
        if (!isCurrentVisit()) return
        if (!state.navigatingFromAnswerSwitch) {
            state.reset()
        }
        state.navigatingFromAnswerSwitch = false

        val pending = state.pendingInitialContent ?: return
        state.pendingInitialContent = null
        if (pending.article != article || viewModel.hasLoaded) return
        viewModel.seedFromCached(pending)
        coroutineScope.launch { viewModel.recordCachedVisit(environment) }
    }

    fun navigateToPrevious() {
        if (!isCurrentVisit()) return
        val answerNavigator = answerNavigator ?: return
        answerNavigator.pushAnswer(viewModel.toCachedContent(sourceLabel = answerNavigator.sourceName))

        val previous = answerNavigator.goToPrevious()
        if (previous != null) {
            switchTo(answerNavigator, previous.article, previous)
            return
        }

        coroutineScope.launch {
            try {
                val loaded = answerNavigator.loadPrevious() ?: return@launch
                ensureActive()
                switchTo(answerNavigator, loaded.article, loaded)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (isCurrentVisit()) environment.handleFetchFailure("ArticleAnswerNavigation", error)
            }
        }
    }

    fun navigateToNext() {
        if (navigatingToNextAnswer || !isCurrentVisit()) return
        val answerNavigator = answerNavigator ?: return
        answerNavigator.pushAnswer(viewModel.toCachedContent(sourceLabel = answerNavigator.sourceName))

        val historyNext = answerNavigator.goToNext()
        if (historyNext != null) {
            switchTo(answerNavigator, historyNext.article, historyNext)
            return
        }

        val prefetched = answerNavigator.nextAnswer
        navigatingToNextAnswer = true
        coroutineScope.launch {
            try {
                val next = answerNavigator.loadNext() ?: return@launch
                ensureActive()
                switchTo(answerNavigator, next, prefetched)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (isCurrentVisit()) environment.handleFetchFailure("ArticleAnswerNavigation", error)
            } finally {
                navigatingToNextAnswer = false
            }
        }
    }

    private fun isCurrentVisit(): Boolean = accountClient.isCurrent &&
        environment.accountClient === accountClient &&
        coroutineScope.isActive &&
        (navHost == null || entryId == null || navHost.topEntryId == entryId)

    private fun switchTo(source: AnswerNavigator, target: Article, cached: CachedAnswerContent?) {
        val state = switchState ?: return
        if (!isCurrentVisit() || state.navigator !== source) return
        state.navigatingFromAnswerSwitch = true
        state.pendingInitialContent = cached?.takeIf { it.article == target }
        val destination = target.withReadingQueueSource(article.readingQueueSourceId)
        val top = navHost?.top
        if (top is Article && top.type == ArticleType.Answer) {
            navigator.onReplace(destination)
        } else {
            navigator.onNavigate(destination)
        }
    }
}

@Composable
internal fun rememberArticleAnswerNavigationState(
    switchState: ArticleAnswerSwitchData?,
    environment: ZhihuApiEnvironment,
    viewModel: ArticleViewModel,
    navigator: Navigator,
    navHost: AppNavHost?,
    entryId: String?,
    article: Article,
): ArticleAnswerNavigationState {
    val coroutineScope = rememberAccountCoroutineScope()
    return remember(switchState, environment, viewModel, navigator, navHost, entryId, coroutineScope, article.readingQueueSourceId) {
        ArticleAnswerNavigationState(
            switchState = switchState,
            environment = environment,
            viewModel = viewModel,
            navigator = navigator,
            navHost = navHost,
            entryId = entryId,
            coroutineScope = coroutineScope,
            article = article,
        )
    }
}
