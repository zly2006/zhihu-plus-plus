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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.type
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.nlp.KeywordWithWeight
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.viewmodel.feed.BaseFeedViewModel
import com.github.zly2006.zhihu.viewmodel.filter.KeywordScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

expect suspend fun extractFeedKeywords(
    title: String,
    excerpt: String?,
): List<KeywordWithWeight>

expect val feedKeywordExtractionAvailable: Boolean

@Composable
fun FeedAuthorBlockConfirmDialog(
    request: FeedAuthorBlockRequest?,
    viewModel: BaseFeedViewModel,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val userMessages = rememberUserMessageSink()
    val environment = rememberPageEnvironment(allowGuestAccess = false)
    var questionAuthorStats by remember(request) { mutableStateOf<QuestionAuthorActivityStats?>(null) }
    var isQuestionAuthorStatsLoading by remember(request) {
        mutableStateOf(request?.type == FeedAuthorBlockType.QUESTION_AUTHOR)
    }

    LaunchedEffect(request) {
        if (request?.type != FeedAuthorBlockType.QUESTION_AUTHOR) return@LaunchedEffect

        isQuestionAuthorStatsLoading = true
        questionAuthorStats = try {
            environment
                .fetchJson(
                    "https://api.zhihu.com/people/${request.userId}",
                    "answer_count,question_count",
                )?.let { profile ->
                    val questionCount = profile["question_count"]?.jsonPrimitive?.intOrNull
                    val answerCount = profile["answer_count"]?.jsonPrimitive?.intOrNull
                    if (questionCount != null && answerCount != null) {
                        QuestionAuthorActivityStats(questionCount, answerCount)
                    } else {
                        null
                    }
                }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.e("FeedBlocking", "Failed to load question author activity stats", error)
            null
        } finally {
            isQuestionAuthorStatsLoading = false
        }
    }

    FeedAuthorBlockConfirmDialogContent(
        request = request,
        displayItems = viewModel.displayItems,
        questionAuthorStats = questionAuthorStats,
        isQuestionAuthorStatsLoading = isQuestionAuthorStatsLoading,
        onDismiss = onDismiss,
        onConfirmBlock = { author ->
            coroutineScope.launch {
                try {
                    when (request?.type) {
                        FeedAuthorBlockType.CONTENT_AUTHOR -> viewModel.blockUser(environment, author.id, author.name, author.urlToken, author.avatarUrl)
                        FeedAuthorBlockType.QUESTION_AUTHOR -> viewModel.blockQuestionAuthor(environment, author.id, author.name, author.urlToken, author.avatarUrl)
                        null -> return@launch
                    }
                    onConfirm()
                    userMessages.showShortMessage(
                        if (request.type == FeedAuthorBlockType.QUESTION_AUTHOR) {
                            WidgetsStrings.blockedQuestionAuthor(author.name)
                        } else {
                            WidgetsStrings.blockedUser(author.name)
                        },
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.e("FeedBlocking", "Failed to block feed author", e)
                    userMessages.showShortMessage(WidgetsStrings.blockFailed(e.message ?: WidgetsStrings.unknownError))
                }
            }
        },
    )
}

@Composable
fun BlockByKeywordsDialog(
    showDialog: Boolean,
    feedTitle: String,
    feedExcerpt: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val userMessages = rememberUserMessageSink()
    val coroutineScope = rememberCoroutineScope()
    val environment = rememberPageEnvironment(allowGuestAccess = false)

    var keywordScope by remember(showDialog, feedTitle, feedExcerpt) { mutableStateOf(KeywordScope.ALL) }
    var extractedKeywords by remember { mutableStateOf<List<String>>(emptyList()) }
    var keywordInfoList by remember { mutableStateOf<List<KeywordWithWeight>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var isAdding by remember { mutableStateOf(false) }

    LaunchedEffect(showDialog, feedTitle, feedExcerpt) {
        if (showDialog) {
            isLoading = true
            try {
                val keywordsWithWeight = extractFeedKeywords(feedTitle, feedExcerpt)
                keywordInfoList = keywordsWithWeight
                extractedKeywords = keywordsWithWeight.take(8).map { it.keyword }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e("FeedBlocking", "Failed to extract block keywords", e)
                userMessages.showShortMessage(WidgetsStrings.keywordExtractionFailed(e.message ?: WidgetsStrings.unknownError))
            } finally {
                isLoading = false
            }
        }
    }

    BlockByKeywordsDialogContent(
        showDialog = showDialog,
        feedTitle = feedTitle,
        feedExcerpt = feedExcerpt,
        extractedKeywords = extractedKeywords,
        keywordInfoList = keywordInfoList,
        isLoading = isLoading,
        isAdding = isAdding,
        onDismiss = onDismiss,
        scope = keywordScope,
        onScopeChange = { keywordScope = it },
        onConfirmPhrase = { phrase ->
            isAdding = true
            coroutineScope.launch {
                try {
                    environment.addBlockedKeyword(phrase, keywordScope)
                    userMessages.showShortMessage(WidgetsStrings.blockingPhraseAdded(phrase))
                    onConfirm()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.e("FeedBlocking", "Failed to add NLP block phrase", e)
                    userMessages.showShortMessage(WidgetsStrings.addPhraseFailed(e.message ?: WidgetsStrings.unknownError))
                } finally {
                    isAdding = false
                }
            }
        },
    )
}
