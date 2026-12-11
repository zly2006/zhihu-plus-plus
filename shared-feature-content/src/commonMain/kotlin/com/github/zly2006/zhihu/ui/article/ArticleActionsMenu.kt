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

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GetApp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.WriteAnswer
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.reading.ReadingContentType
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import com.github.zly2006.zhihu.reading.ReadingQueueSourceRegistry
import com.github.zly2006.zhihu.reading.ReadingStartRequest
import com.github.zly2006.zhihu.reading.hasReadableFields
import com.github.zly2006.zhihu.reading.loadReadingPlaybackSpeed
import com.github.zly2006.zhihu.reading.loadReadingPreferences
import com.github.zly2006.zhihu.reading.rememberReadingPlayerController
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.TtsState
import com.github.zly2006.zhihu.ui.articleActionText
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.ShareAction
import com.github.zly2006.zhihu.ui.components.rememberAppBottomSheetState
import com.github.zly2006.zhihu.ui.components.rememberShareActionExecutor
import com.github.zly2006.zhihu.ui.platform.rememberWebViewUrlOpener
import com.github.zly2006.zhihu.ui.rememberArticleBrowserOpener
import com.github.zly2006.zhihu.ui.rememberArticleSpeechToggler
import com.github.zly2006.zhihu.ui.rememberArticleTtsState
import com.github.zly2006.zhihu.ui.reportUrl
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleActionsMenu(
    article: Article,
    viewModel: ArticleViewModel,
    answerQueueFallbackProvider: (suspend (limit: Int) -> List<Article>)? = null,
    showMenu: Boolean,
    onDismissRequest: () -> Unit,
    onRefreshRequest: () -> Unit,
    onSummaryRequest: () -> Unit,
    onAigcFlagRequest: () -> Unit,
    onExportRequest: () -> Unit,
    onSetImmersiveDoubleTap: () -> Unit = {},
) {
    val ttsState = rememberArticleTtsState()
    val toggleSpeech = rememberArticleSpeechToggler()
    val environment = rememberPageEnvironment(allowGuestAccess = true)
    val openArticleInBrowser = rememberArticleBrowserOpener()
    val openWebUrl = rememberWebViewUrlOpener()
    val executeShareAction = rememberShareActionExecutor()
    val coroutineScope = rememberAccountCoroutineScope()
    var showReportConfirm by remember { mutableStateOf(false) }
    var actionPending by remember { mutableStateOf(false) }
    var dismissNotified by remember(showMenu) { mutableStateOf(false) }
    val sheetState = rememberAppBottomSheetState(skipPartiallyExpanded = true)

    fun dismissMenu() {
        if (!dismissNotified) {
            dismissNotified = true
            onDismissRequest()
        }
    }

    fun runAction(requiresUserActivation: Boolean, action: () -> Unit) {
        if (actionPending || dismissNotified || !showMenu || !sheetState.isVisible) return
        actionPending = true
        // 原生面板退出会卸载内容；保留所有者协程，路由覆盖由 hide() 取消。
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                currentCoroutineContext().ensureActive()
                // 浏览器、分享与剪贴板必须在当前点击的用户激活内调用。
                if (requiresUserActivation) action()
                if (!sheetState.hide()) return@launch
                currentCoroutineContext().ensureActive()
                if (dismissNotified) return@launch
                dismissMenu()
                if (!requiresUserActivation) action()
            } finally {
                actionPending = false
            }
        }
    }

    @Composable
    fun MenuActionButton(
        icon: @Composable () -> Unit,
        text: String,
        enabled: Boolean = true,
        requiresUserActivation: Boolean = false,
        onClick: () -> Unit,
    ) {
        AppDropdownMenuItem(
            text = { Text(text) },
            onClick = { runAction(requiresUserActivation, onClick) },
            modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
            leadingIcon = icon,
            enabled = enabled && !actionPending,
        )
    }

    @Composable
    fun MenuActionButton(
        icon: ImageVector,
        text: String,
        enabled: Boolean = true,
        requiresUserActivation: Boolean = false,
        onClick: () -> Unit,
    ) {
        MenuActionButton(
            icon = { AppIcon(imageVector = icon, contentDescription = null) },
            text = text,
            enabled = enabled,
            requiresUserActivation = requiresUserActivation,
            onClick = onClick,
        )
    }

    @Composable
    fun Content() {
        val readingPlayer = rememberReadingPlayerController()
        val readingSettings = rememberSettingsStore()
        val readingItem = ReadingQueueItem(
            contentType = when (article.type) {
                ArticleType.Answer -> ReadingContentType.Answer
                ArticleType.Article -> ReadingContentType.Article
            },
            id = article.id,
            title = viewModel.title,
            author = viewModel.authorName,
            questionId = viewModel.questionId.takeIf { it > 0 },
            bodyHtml = viewModel.content.takeIf(String::isNotBlank),
            publishedAt = viewModel.createdAt,
            updatedAt = viewModel.updatedAt,
            voteUpCount = viewModel.voteUpCount,
            commentCount = viewModel.commentCount,
        )
        val readingPreferences = loadReadingPreferences(readingSettings)
        val readingPlaybackSpeed = loadReadingPlaybackSpeed(readingSettings)
        val hasReadingSession = readingPlayer?.state?.value?.hasSession == true
        val navigator = LocalNavigator.current
        val accounts by rememberZhihuAccountStore().accountsState.collectAsState()
        if (viewModel.httpClient != null) {
            MenuActionButton(
                icon = Icons.Filled.Refresh,
                text = WidgetsStrings.refresh,
                enabled = !viewModel.isLoading && !viewModel.isLoadingFullContent,
                onClick = onRefreshRequest,
            )
        }
        if (
            article.type == ArticleType.Answer &&
            viewModel.questionId > 0 &&
            accounts.session.login &&
            viewModel.authorId.isNotBlank() &&
            accounts.session.profile?.id == viewModel.authorId
        ) {
            MenuActionButton(
                icon = Icons.Filled.Edit,
                text = ContentStrings.editAnswer,
                onClick = {
                    navigator.onNavigate(WriteAnswer(questionId = viewModel.questionId, questionTitle = viewModel.title))
                },
            )
        }
        MenuActionButton(
            icon = {
                if (hasReadingSession) {
                    AppIcon(
                        Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = null,
                    )
                } else {
                    when (ttsState) {
                        TtsState.Initializing, TtsState.Uninitialized -> AppSpinner(modifier = Modifier.height(24.dp))

                        else -> AppIcon(
                            if (readingPlayer == null && ttsState.isSpeaking) {
                                Icons.AutoMirrored.Filled.VolumeOff
                            } else {
                                Icons.AutoMirrored.Filled.VolumeUp
                            },
                            contentDescription = null,
                        )
                    }
                }
            },
            text = if (readingPlayer != null) {
                if (hasReadingSession) ContentStrings.stopReading else ContentStrings.startContinuousReading
            } else if (ttsState.isSpeaking) {
                ContentStrings.stopReading
            } else {
                ContentStrings.startReading
            },
            enabled = if (readingPlayer != null) {
                hasReadingSession || readingItem.hasReadableFields(readingPreferences)
            } else {
                ttsState !in listOf(TtsState.Error, TtsState.Uninitialized, TtsState.Initializing)
            },
            onClick = {
                if (readingPlayer != null) {
                    if (hasReadingSession) {
                        readingPlayer.stop()
                    } else {
                        coroutineScope.launch {
                            val useQuestionAnswerOrder = article.type == ArticleType.Answer &&
                                article.readingQueueSourceId?.startsWith("home:") == true
                            val originQueue = ReadingQueueSourceRegistry.queueStartingAt(
                                current = readingItem,
                                sourceId = article.readingQueueSourceId.takeUnless { useQuestionAnswerOrder },
                                limit = readingPreferences.queueLimit,
                                openedAnswerIdsProvider = environment::openedAnswerIds,
                            )
                            val queue = if (
                                article.type == ArticleType.Answer &&
                                (useQuestionAnswerOrder || originQueue.size < readingPreferences.queueLimit) &&
                                readingPreferences.queueLimit > 1
                            ) {
                                val fallbackAfterCurrent = try {
                                    val fallbackArticles = answerQueueFallbackProvider
                                        ?.invoke(readingPreferences.queueLimit - 1)
                                        ?: viewModel.answerNextIds.map { answerId ->
                                            Article(
                                                type = ArticleType.Answer,
                                                id = answerId,
                                                title = viewModel.title,
                                            )
                                        }
                                    fallbackArticles.map { fallback ->
                                        ReadingQueueItem(
                                            contentType = ReadingContentType.Answer,
                                            id = fallback.id,
                                            title = fallback.title
                                                .takeUnless { it == "loading..." }
                                                .orEmpty()
                                                .ifBlank { viewModel.title },
                                            author = fallback.authorName
                                                .takeUnless { it == "loading..." }
                                                .orEmpty(),
                                            questionId = viewModel.questionId.takeIf { it > 0 },
                                        )
                                    }
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    AppLog.w("ArticleActionsMenu", "Failed to load the remaining reading queue", error)
                                    emptyList()
                                }
                                ReadingQueueSourceRegistry.queueStartingAt(
                                    current = readingItem,
                                    sourceId = article.readingQueueSourceId.takeUnless { useQuestionAnswerOrder },
                                    limit = readingPreferences.queueLimit,
                                    fallbackAfterCurrent = fallbackAfterCurrent,
                                    openedAnswerIdsProvider = environment::openedAnswerIds,
                                )
                            } else {
                                originQueue
                            }
                            readingPlayer.start(
                                ReadingStartRequest(
                                    queue = queue,
                                    preferences = readingPreferences,
                                    sourceId = article.readingQueueSourceId,
                                    playbackSpeed = readingPlaybackSpeed,
                                ),
                            )
                        }
                    }
                } else {
                    toggleSpeech(viewModel.title, viewModel.content)
                }
            },
        )

        MenuActionButton(
            icon = Icons.Filled.Share,
            text = ContentStrings.share,
            requiresUserActivation = true,
            onClick = {
                executeShareAction(
                    ShareAction.Share,
                    article,
                    articleActionText(article, viewModel.questionId, viewModel.title, viewModel.authorName),
                )
            },
        )

        MenuActionButton(
            icon = Icons.Filled.Summarize,
            text = ContentStrings.summarizeContent,
            onClick = onSummaryRequest,
        )

        MenuActionButton(
            icon = Icons.Filled.Flag,
            text = ContentStrings.flagAiContent,
            onClick = onAigcFlagRequest,
        )

        MenuActionButton(
            icon = Icons.Filled.Report,
            text = ContentStrings.report,
            onClick = { showReportConfirm = true },
        )

        MenuActionButton(
            icon = Icons.Filled.ContentCopy,
            text = ContentStrings.copyLink,
            requiresUserActivation = true,
            onClick = {
                executeShareAction(
                    ShareAction.CopyLink,
                    article,
                    articleActionText(article, viewModel.questionId, viewModel.title, viewModel.authorName),
                )
            },
        )

        MenuActionButton(
            icon = Icons.Filled.FilterCenterFocus,
            text = ContentStrings.enterImmersive,
            onClick = onSetImmersiveDoubleTap,
        )

        MenuActionButton(
            icon = Icons.Filled.GetApp,
            text = ContentStrings.exportArticleFormats,
            onClick = onExportRequest,
        )

        MenuActionButton(
            icon = Icons.Filled.Share,
            text = ContentStrings.shareMarkdownBody,
            requiresUserActivation = true,
            onClick = {
                executeShareAction(ShareAction.DirectShare, article, viewModel.convertToMarkdown())
            },
        )

        MenuActionButton(
            icon = Icons.Outlined.DesktopWindows,
            text = if (platformName == "Android") ContentStrings.openOnComputer else ContentStrings.openInBrowser,
            requiresUserActivation = true,
            onClick = { openArticleInBrowser(article) },
        )
    }

    ArticleActionsMenuHost(
        showMenu = showMenu,
        onDismissRequest = ::dismissMenu,
        sheetState = sheetState,
        content = { Content() },
    )

    if (showReportConfirm) {
        AppAlertDialog(
            onDismissRequest = { showReportConfirm = false },
            title = { Text(ContentStrings.report) },
            text = { Text(ContentStrings.reportHelp) },
            confirmButton = {
                AppTextButton(ContentStrings.openReportPage, {
                    showReportConfirm = false
                    openWebUrl(reportUrl(article.id.toString(), if (article.type == ArticleType.Article) "article" else "answer"))
                })
            },
            dismissButton = { AppTextButton(ContentStrings.cancel, { showReportConfirm = false }) },
        )
    }
}
