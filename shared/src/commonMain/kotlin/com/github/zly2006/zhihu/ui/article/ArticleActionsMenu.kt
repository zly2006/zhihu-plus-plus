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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GetApp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import com.github.zly2006.zhihu.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.WriteAnswer
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.reading.ReadingContentType
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import com.github.zly2006.zhihu.reading.ReadingQueueSourceRegistry
import com.github.zly2006.zhihu.reading.ReadingStartRequest
import com.github.zly2006.zhihu.reading.hasReadableFields
import com.github.zly2006.zhihu.reading.isReadingPlayerSupported
import com.github.zly2006.zhihu.reading.loadReadingPlaybackSpeed
import com.github.zly2006.zhihu.reading.loadReadingPreferences
import com.github.zly2006.zhihu.reading.rememberReadingPlayerController
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens
import com.github.zly2006.zhihu.ui.TtsState
import com.github.zly2006.zhihu.ui.articleActionText
import com.github.zly2006.zhihu.ui.articleSpeechText
import com.github.zly2006.zhihu.ui.components.AppCircularProgressIndicator
import com.github.zly2006.zhihu.ui.components.MyModalBottomSheet
import com.github.zly2006.zhihu.ui.components.ShareAction
import com.github.zly2006.zhihu.ui.components.rememberShareActionExecutor
import com.github.zly2006.zhihu.ui.rememberArticleBrowserOpener
import com.github.zly2006.zhihu.ui.rememberArticleSpeechToggler
import com.github.zly2006.zhihu.ui.rememberArticleTtsState
import com.github.zly2006.zhihu.util.Log
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import com.materialkolor.ktx.harmonize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val VoteUpNeutralContent = Color(0xFF3671EE)
private val VoteUpNeutralContentDark = Color(0xFF628DF7)

@Composable
internal fun voteUpNeutralContent() = if (ThemeManager.isDarkTheme()) VoteUpNeutralContentDark else VoteUpNeutralContent

@Composable
internal fun voteUpNeutralContentDuo3() = if (ThemeManager.isDarkTheme()) {
    VoteUpNeutralContentDark.harmonize(MaterialTheme.colorScheme.primary)
} else {
    VoteUpNeutralContent.harmonize(MaterialTheme.colorScheme.primary)
}

@Composable
internal fun voteUpActiveButtonColors() = ButtonDefaults.buttonColors(
    containerColor = voteUpNeutralContent(),
    contentColor = Color.White,
)

@Composable
internal fun voteUpNeutralButtonColors() = ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleActionsMenu(
    article: Article,
    viewModel: ArticleViewModel,
    answerQueueFallbackProvider: (suspend (limit: Int) -> List<Article>)? = null,
    showMenu: Boolean,
    onDismissRequest: () -> Unit,
    onSummaryRequest: () -> Unit,
    onAigcFlagRequest: () -> Unit,
    onExportRequest: () -> Unit,
    onSetImmersiveDoubleTap: () -> Unit = {},
) {
    val navigator = LocalNavigator.current
    val accounts by rememberZhihuAccountStore().accountsState.collectAsState()
    val ttsState = rememberArticleTtsState()
    val toggleSpeech = rememberArticleSpeechToggler()
    val readingPlayer = rememberReadingPlayerController()
    val readingPlayerState by readingPlayer.state
    val readingSettings = rememberSettingsStore()
    val openArticleInBrowser = rememberArticleBrowserOpener()
    val executeShareAction = rememberShareActionExecutor()
    val coroutineScope = rememberCoroutineScope()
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
    val hasReadingSession = readingPlayerState.hasSession
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass

    @Composable
    fun MenuGroup(content: @Composable ColumnScope.() -> Unit) {
        if (isLiquidGlass) {
            val glassTokens = liquidGlassSemanticTokens()
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = glassTokens.contentSurface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(content = content)
            }
        } else {
            Column(content = content)
        }
    }

    @Composable
    fun MenuItemDivider() {
        if (isLiquidGlass) {
            val glassTokens = liquidGlassSemanticTokens()
            HorizontalDivider(
                modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                thickness = 0.5.dp,
                color = glassTokens.separator,
            )
        } else {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    @Composable
    fun MenuActionButton(
        icon: @Composable () -> Unit,
        text: String,
        enabled: Boolean = true,
        iconTileColor: Color = liquidGlassSemanticTokens().settingIconBlue,
        backgroundColor: Color = if (isLiquidGlass) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor: Color = if (isLiquidGlass) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        onClick: () -> Unit,
    ) {
        if (isLiquidGlass) {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.45f)
                    .clickable(enabled = enabled) { onClick() }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(iconTileColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(modifier = Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                        icon()
                    }
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = contentColor,
                )
            }
        } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onClick() },
                shape = RoundedCornerShape(12.dp),
                color = if (enabled) backgroundColor else backgroundColor.copy(alpha = 0.5f),
            ) {
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.size(24.dp)) {
                        icon()
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (enabled) contentColor else contentColor.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }

    @Composable
    fun MenuActionButton(
        icon: ImageVector,
        text: String,
        enabled: Boolean = true,
        iconTileColor: Color = liquidGlassSemanticTokens().settingIconBlue,
        backgroundColor: Color = if (isLiquidGlass) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor: Color = if (isLiquidGlass) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        onClick: () -> Unit,
    ) {
        MenuActionButton(
            icon = {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isLiquidGlass) Color.White else contentColor,
                )
            },
            text = text,
            enabled = enabled,
            iconTileColor = iconTileColor,
            backgroundColor = backgroundColor,
            contentColor = contentColor,
            onClick = onClick,
        )
    }

    @Composable
    fun Content() {
        val glassTokens = liquidGlassSemanticTokens()
        val canEditAnswer = article.type == ArticleType.Answer &&
            accounts.session.login &&
            viewModel.authorId.isNotBlank() &&
            accounts.session.profile?.id == viewModel.authorId &&
            viewModel.questionId > 0
        if (isLiquidGlass) {
            Text(
                text = "更多操作",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 6.dp, bottom = 12.dp),
            )
        }
        MenuGroup {
            if (canEditAnswer) {
                MenuActionButton(
                    icon = Icons.Filled.Edit,
                    text = "编辑回答",
                    iconTileColor = glassTokens.settingIconBlue,
                    onClick = {
                        onDismissRequest()
                        navigator.onNavigate(
                            WriteAnswer(
                                questionId = viewModel.questionId,
                                questionTitle = viewModel.title,
                            ),
                        )
                    },
                )
                MenuItemDivider()
            }

            MenuActionButton(
                icon = {
                    val iconTint = if (isLiquidGlass) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    if (isReadingPlayerSupported && hasReadingSession) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = null,
                            tint = iconTint,
                        )
                    } else {
                        when (ttsState) {
                            TtsState.Initializing, TtsState.Uninitialized -> AppCircularProgressIndicator(
                                modifier = Modifier.height(18.dp),
                                strokeWidth = 2.dp,
                            )

                            else -> Icon(
                                if (!isReadingPlayerSupported && ttsState.isSpeaking) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = null,
                                tint = iconTint,
                            )
                        }
                    }
                },
                text = if (isReadingPlayerSupported) {
                    if (hasReadingSession) "停止朗读" else "开始连续朗读"
                } else if (ttsState.isSpeaking) {
                    "停止朗读"
                } else {
                    "开始朗读"
                },
                iconTileColor = glassTokens.settingIconPurple,
                enabled = if (isReadingPlayerSupported) {
                    hasReadingSession || readingItem.hasReadableFields(readingPreferences)
                } else {
                    ttsState !in listOf(TtsState.Error, TtsState.Uninitialized, TtsState.Initializing)
                },
                onClick = {
                    onDismissRequest()
                    if (isReadingPlayerSupported) {
                        if (hasReadingSession) {
                            readingPlayer.stop()
                        } else {
                            coroutineScope.launch {
                                // Home feed mixes unrelated content; the question navigator owns answer order.
                                val useQuestionAnswerOrder = article.type == ArticleType.Answer &&
                                    article.readingQueueSourceId?.startsWith("home:") == true
                                val originQueue = ReadingQueueSourceRegistry.queueStartingAt(
                                    current = readingItem,
                                    sourceId = article.readingQueueSourceId.takeUnless { useQuestionAnswerOrder },
                                    limit = readingPreferences.queueLimit,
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
                                        Log.w("ArticleActionsMenu", "Failed to load the remaining reading queue", error)
                                        emptyList()
                                    }
                                    ReadingQueueSourceRegistry.queueStartingAt(
                                        current = readingItem,
                                        sourceId = article.readingQueueSourceId.takeUnless { useQuestionAnswerOrder },
                                        limit = readingPreferences.queueLimit,
                                        fallbackAfterCurrent = fallbackAfterCurrent,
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
                    } else if (ttsState.isSpeaking) {
                        toggleSpeech(viewModel.title, viewModel.content)
                    } else if (ttsState !in listOf(TtsState.Error, TtsState.Uninitialized, TtsState.Initializing)) {
                        viewModel.viewModelScope.launch {
                            try {
                                withContext(Dispatchers.Default) {
                                    val textToRead = articleSpeechText(viewModel.title, viewModel.content)
                                    withContext(Dispatchers.Main) {
                                        if (textToRead.isNotBlank()) {
                                            toggleSpeech(viewModel.title, viewModel.content)
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                withContext(Dispatchers.Main) { Unit }
                            }
                        }
                    }
                },
            )
            MenuItemDivider()
            MenuActionButton(
                icon = Icons.Filled.FilterCenterFocus,
                text = "进入沉浸式",
                iconTileColor = glassTokens.settingIconTeal,
                onClick = {
                    onDismissRequest()
                    onSetImmersiveDoubleTap()
                },
            )
            MenuItemDivider()
            MenuActionButton(
                icon = Icons.AutoMirrored.Filled.Comment,
                text = "总结本文",
                iconTileColor = glassTokens.settingIconBlue,
                onClick = {
                    onDismissRequest()
                    onSummaryRequest()
                },
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        MenuGroup {
            MenuActionButton(
                icon = Icons.Filled.Share,
                text = "分享",
                iconTileColor = glassTokens.settingIconBlue,
                onClick = {
                    onDismissRequest()
                    executeShareAction(
                        ShareAction.Share,
                        article,
                        articleActionText(article, viewModel.questionId, viewModel.title, viewModel.authorName),
                    )
                },
            )
            MenuItemDivider()
            MenuActionButton(
                icon = Icons.Filled.ContentCopy,
                text = "复制链接",
                iconTileColor = glassTokens.settingIconNeutral,
                onClick = {
                    onDismissRequest()
                    executeShareAction(
                        ShareAction.CopyLink,
                        article,
                        articleActionText(article, viewModel.questionId, viewModel.title, viewModel.authorName),
                    )
                },
            )
            MenuItemDivider()
            MenuActionButton(
                icon = Icons.Filled.GetApp,
                text = "导出文章 (Markdown、图片、HTML、PDF)",
                iconTileColor = glassTokens.settingIconTeal,
                onClick = {
                    onDismissRequest()
                    onExportRequest()
                },
            )
            MenuItemDivider()
            MenuActionButton(
                icon = Icons.Filled.Share,
                text = "分享 Markdown 正文",
                iconTileColor = glassTokens.settingIconBlue,
                onClick = {
                    onDismissRequest()
                    executeShareAction(ShareAction.DirectShare, article, viewModel.convertToMarkdown())
                },
            )
            MenuItemDivider()
            MenuActionButton(
                icon = Icons.Outlined.DesktopWindows,
                text = "在电脑打开",
                iconTileColor = glassTokens.settingIconNeutral,
                onClick = {
                    coroutineScope.launch {
                        openArticleInBrowser(article)
                        onDismissRequest()
                    }
                },
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        MenuGroup {
            MenuActionButton(
                icon = Icons.Filled.Flag,
                text = "标记疑似 AIGC",
                iconTileColor = glassTokens.settingIconOrange,
                onClick = {
                    onDismissRequest()
                    onAigcFlagRequest()
                },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showMenu) {
        MyModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Content()
            }
        }
    }
}
