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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.pageDown
import androidx.compose.ui.semantics.pageUp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.account.ZhihuAccountStore
import com.github.zly2006.zhihu.data.VoteUpState
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.markdown.MarkdownSearchState
import com.github.zly2006.zhihu.markdown.RenderMarkdown
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.theme.AppSkinTokens
import com.github.zly2006.zhihu.ui.article.ArticleActionsMenu
import com.github.zly2006.zhihu.ui.article.ArticleBottomBarState
import com.github.zly2006.zhihu.ui.article.ArticleContentSearchState
import com.github.zly2006.zhihu.ui.article.ArticleTopBarState
import com.github.zly2006.zhihu.ui.article.ArticleVideoAttachmentContent
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppEmptyState
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppPageTitleBar
import com.github.zly2006.zhihu.ui.components.AppPageTitleBarScrollState
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.ContentEndMarker
import com.github.zly2006.zhihu.ui.components.ContentSkeleton
import com.github.zly2006.zhihu.ui.components.LocalOnRequestContentRefresh
import com.github.zly2006.zhihu.ui.components.LocalSegmentSelectionTarget
import com.github.zly2006.zhihu.ui.components.PageTurnTarget
import com.github.zly2006.zhihu.ui.components.SegmentSelectionTarget
import com.github.zly2006.zhihu.ui.components.SkeletonLayout
import com.github.zly2006.zhihu.ui.components.appPageActionColor
import com.github.zly2006.zhihu.ui.components.appPageTitleBarScroll
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.parseEmphasizedHtmlText
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.ui.components.usesFeedCards
import com.github.zly2006.zhihu.viewmodel.ArticleAnswerSwitchData
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import com.github.zly2006.zhihu.viewmodel.PageEnvironment
import kotlinx.coroutines.launch

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
internal fun ArticleMainContent(
    article: Article,
    viewModel: ArticleViewModel,
    navigator: Navigator,
    readingPlayerOverlayPadding: Dp,
    environment: PageEnvironment,
    accountStore: ZhihuAccountStore,
    onVote: (VoteUpState) -> Unit,
    skin: AppSkinTokens,
    displayTitle: String,
    hasBody: Boolean,
    awaitingDetail: Boolean,
    scrollState: ScrollState,
    pinAnswerDate: Boolean,
    legacyWebViewActive: Boolean,
    userMessages: UserMessageSink,
    onTitleDoubleClick: () -> Unit,
    onShowComments: () -> Unit,
    onShowCollectionDialog: () -> Unit,
    showActionsMenu: Boolean,
    onActionsMenuVisibilityChange: (Boolean) -> Unit,
    showWebViewLimits: Boolean,
    onWebViewLimitsVisibilityChange: (Boolean) -> Unit,
    onShowSummaryDialog: () -> Unit,
    onShowAigcFlagSheet: () -> Unit,
    onShowExportDialog: () -> Unit,
    onShowVoters: () -> Unit,
    markdownSearch: MarkdownSearchState,
    contentSearch: ArticleContentSearchState,
    topBarState: ArticleTopBarState,
    bottomBarState: ArticleBottomBarState,
    sharedData: ArticleAnswerSwitchData?,
    isImmersiveMode: Boolean,
    onToggleImmersiveMode: () -> Unit,
    scrollBehavior: AppPageTitleBarScrollState,
    pageTurnTarget: PageTurnTarget,
    articleBringIntoViewSpec: BringIntoViewSpec,
    onRememberedScrollYSyncChange: (Boolean) -> Unit,
    onContentReadyChange: (Boolean) -> Unit,
    answerDoubleTapModifier: Modifier,
    onAnswerDoubleTap: () -> Unit,
    bodyViewport: (@Composable (PaddingValues, @Composable () -> Unit) -> Unit)?,
) {
    val density = LocalDensity.current
    val useCards = usesFeedCards()
    ReadingPlayerBottomBarHeightEffect {
        if (isImmersiveMode) 0.dp else with(density) { bottomBarState.visibleHeightPx.toDp() }
    }
    val showContentTitle = isImmersiveMode && displayTitle.isNotBlank()
    val questionId = viewModel.questionId.takeIf { it > 0 } ?: article.questionId
    val onOpenQuestion: (() -> Unit)? = if (article.type == ArticleType.Answer && questionId > 0 && displayTitle.isNotBlank()) {
        { navigator.onNavigate(Question(questionId, displayTitle)) }
    } else {
        null
    }
    val titleScroll = if (!isImmersiveMode) Modifier.appPageTitleBarScroll(scrollBehavior) else Modifier
    AppScaffold(
        modifier = Modifier.fillMaxSize().then(if (bodyViewport == null) titleScroll else Modifier),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = if (isImmersiveMode) {
            {}
        } else {
            {
                ArticleMainTopBar(
                    navigator = navigator,
                    skin = skin,
                    displayTitle = displayTitle,
                    onOpenQuestion = onOpenQuestion,
                    onTitleDoubleClick = onTitleDoubleClick,
                    legacyWebViewActive = legacyWebViewActive,
                    contentSearch = contentSearch,
                    topBarState = topBarState,
                    scrollBehavior = scrollBehavior,
                    onWebViewLimitsVisibilityChange = onWebViewLimitsVisibilityChange,
                    onActionsMenuVisibilityChange = onActionsMenuVisibilityChange,
                )
            }
        },
        bottomBar = if (isImmersiveMode) {
            {}
        } else {
            @Composable {
                ArticleMainBottomBar(
                    viewModel = viewModel,
                    onVote = onVote,
                    userMessages = userMessages,
                    bottomBarState = bottomBarState,
                    readingPlayerOverlayPadding = readingPlayerOverlayPadding,
                    onShowComments = onShowComments,
                    onShowCollectionDialog = onShowCollectionDialog,
                )
            }
        },
    ) { innerPadding ->
        if (showWebViewLimits) {
            ArticleWebViewLimitsDialog(
                navigator = navigator,
                onWebViewLimitsVisibilityChange = onWebViewLimitsVisibilityChange,
            )
        }
        ArticleMainActionsMenu(
            article = article,
            viewModel = viewModel,
            environment = environment,
            sharedData = sharedData,
            showActionsMenu = showActionsMenu,
            userMessages = userMessages,
            onActionsMenuVisibilityChange = onActionsMenuVisibilityChange,
            onShowSummaryDialog = onShowSummaryDialog,
            onShowAigcFlagSheet = onShowAigcFlagSheet,
            onShowExportDialog = onShowExportDialog,
            onToggleImmersiveMode = onToggleImmersiveMode,
        )

        CompositionLocalProvider(LocalBringIntoViewSpec provides articleBringIntoViewSpec) {
            @Composable
            fun ScrollableContent() {
                val a11yScrollScope = rememberCoroutineScope()
                val playerPadding = if (isImmersiveMode) readingPlayerOverlayPadding else 0.dp

                fun scrollPage(forward: Boolean): Boolean {
                    val canScroll = if (forward) scrollState.canScrollForward else scrollState.canScrollBackward
                    if (!canScroll) return false
                    // 顶底栏在滚动容器内留白。按正文高度翻页，避免相邻两页都被栏位遮住同一段文字。
                    val covered = innerPadding.calculateTopPadding() + innerPadding.calculateBottomPadding() + playerPadding
                    val visibleHeight = scrollState.viewportSize - with(density) { covered.roundToPx() }
                    if (visibleHeight <= 0) return false
                    val step = (visibleHeight * 0.85f).coerceAtLeast(1f)
                    a11yScrollScope.launch { scrollState.animateScrollBy(if (forward) step else -step) }
                    return true
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (bodyViewport != null) titleScroll else Modifier)
                        .semantics {
                            pageDown { scrollPage(forward = true) }
                            pageUp { scrollPage(forward = false) }
                        }.verticalScroll(scrollState)
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .padding(top = AppDimens.Space4, bottom = playerPadding),
                ) {
                    if (showContentTitle) {
                        ArticleContentTitle(displayTitle, skin, onOpenQuestion, onTitleDoubleClick)
                    }
                    if (viewModel.authorName.isNotBlank()) {
                        ArticleMainHeader(viewModel, navigator, environment, useCards)
                    }
                    val ipInfo = viewModel.ipInfo?.takeIf { article.type == ArticleType.Answer && it.isNotBlank() }
                    if (hasBody || ipInfo != null) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(
                                horizontal = AppDimens.PageHorizontalPadding,
                                vertical = AppDimens.Space4,
                            ),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                        ) {
                            if (ipInfo != null) {
                                Text(
                                    text = ContentStrings.ipLocation(ipInfo),
                                    modifier = Modifier.testTag(ARTICLE_IP_INFO_TAG),
                                    color = skin.onSurfaceVariantSummary,
                                    style = skin.footnote2,
                                )
                            }
                            if (hasBody) {
                                ArticleMainLoadState(viewModel, environment, skin, hasBody, awaitingDetail)
                                ArticleMainMetadata(
                                    article = article,
                                    viewModel = viewModel,
                                    navigator = navigator,
                                    environment = environment,
                                    pinAnswerDate = pinAnswerDate,
                                    onShowVoters = onShowVoters,
                                )
                            }
                        }
                    }

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppDimens.PageHorizontalPadding)
                            .padding(top = AppDimens.Space4)
                            .then(if (hasBody) answerDoubleTapModifier else Modifier),
                    ) {
                        when {
                            !hasBody -> {
                                val preview = viewModel.previewHtml
                                val excerpt = article.excerpt
                                when {
                                    !legacyWebViewActive && !preview.isNullOrBlank() -> {
                                        RenderMarkdown(
                                            html = preview,
                                            modifier = Modifier.testTag("article_preview").articleMarkdownSelectionWorkaround(),
                                            scrollState = scrollState,
                                            enableScroll = false,
                                        )
                                    }

                                    !excerpt.isNullOrBlank() && !viewModel.hasLoaded -> {
                                        Text(
                                            text = parseEmphasizedHtmlText(excerpt, MaterialTheme.colorScheme.primary),
                                            style = skin.body2,
                                            modifier = Modifier.fillMaxWidth().testTag("article_preview"),
                                        )
                                    }
                                }
                                ArticleMainLoadState(viewModel, environment, skin, hasBody, awaitingDetail)
                            }

                            legacyWebViewActive -> {
                                ArticleMainWebView(
                                    article = article,
                                    viewModel = viewModel,
                                    skin = skin,
                                    scrollState = scrollState,
                                    pinAnswerDate = pinAnswerDate,
                                    useCards = useCards,
                                    userMessages = userMessages,
                                    onWebViewLimitsVisibilityChange = onWebViewLimitsVisibilityChange,
                                    onRememberedScrollYSyncChange = onRememberedScrollYSyncChange,
                                    onAnswerDoubleTap = onAnswerDoubleTap,
                                )
                            }

                            else -> {
                                ArticleMainMarkdown(
                                    article = article,
                                    viewModel = viewModel,
                                    environment = environment,
                                    accountStore = accountStore,
                                    skin = skin,
                                    scrollState = scrollState,
                                    pinAnswerDate = pinAnswerDate,
                                    useCards = useCards,
                                    markdownSearch = markdownSearch,
                                    contentSearch = contentSearch,
                                    onContentReadyChange = onContentReadyChange,
                                )
                            }
                        }
                    }
                }
            }
            Box(contentAlignment = Alignment.TopCenter) {
                if (bodyViewport == null) {
                    ScrollableContent()
                } else {
                    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
                    // 只扣仍可见的栏位；不缩短平时的正文滚动视口。
                    val viewportPadding = if (isImmersiveMode) {
                        innerPadding
                    } else {
                        object : PaddingValues by innerPadding {
                            override fun calculateTopPadding(): Dp = maxOf(
                                safePadding.calculateTopPadding(),
                                innerPadding.calculateTopPadding() * (1f - topBarState.hiddenFraction.value),
                            )

                            override fun calculateBottomPadding(): Dp = maxOf(
                                safePadding.calculateBottomPadding(),
                                innerPadding.calculateBottomPadding() - with(density) {
                                    if (bottomBarState.showSlot) bottomBarState.offset.value.toDp() else 0.dp
                                },
                            )
                        }
                    }
                    bodyViewport(viewportPadding) { ScrollableContent() }
                }
                ArticleMainOverlays(
                    innerPadding = innerPadding,
                    pageTurnTarget = pageTurnTarget,
                    showStatusBarScrim = article.type != ArticleType.Answer,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArticleMainTopBar(
    navigator: Navigator,
    skin: AppSkinTokens,
    displayTitle: String,
    onOpenQuestion: (() -> Unit)?,
    onTitleDoubleClick: () -> Unit,
    legacyWebViewActive: Boolean,
    contentSearch: ArticleContentSearchState,
    topBarState: ArticleTopBarState,
    scrollBehavior: AppPageTitleBarScrollState,
    onWebViewLimitsVisibilityChange: (Boolean) -> Unit,
    onActionsMenuVisibilityChange: (Boolean) -> Unit,
) {
    val actionColor = appPageActionColor()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged {
                topBarState.heightPx = it.height.toFloat()
            }.graphicsLayer {
                val hidden = topBarState.hiddenFraction.value
                translationY = -size.height * hidden
                alpha = 1f - hidden
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppPageTitleBar(
            title = displayTitle,
            modifier = Modifier.fillMaxWidth(),
            titleTag = ARTICLE_FULL_TITLE_TAG,
            scrollState = scrollBehavior,
            onBack = navigator.onNavigateBack,
            backTag = ARTICLE_BACK_BUTTON_TAG,
            multilineTitle = true,
            onTitleClick = onOpenQuestion,
            onTitleDoubleClick = onTitleDoubleClick,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = if (settingSkinIsMiuix()) skin.surface else MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            actions = {
                AppIconButton(
                    onClick = {
                        if (legacyWebViewActive) onWebViewLimitsVisibilityChange(true) else contentSearch.show()
                    },
                    modifier = Modifier.testTag("article_search"),
                ) {
                    AppIcon(
                        Icons.Default.Search,
                        contentDescription = ContentStrings.searchContent,
                        modifier = Modifier.size(AppDimens.IconSizeMedium),
                        tint = actionColor,
                    )
                }
                AppIconButton(onClick = { onActionsMenuVisibilityChange(true) }, modifier = Modifier.testTag("article_actions_button")) {
                    AppIcon(
                        Icons.Filled.MoreVert,
                        contentDescription = ContentStrings.moreOptions,
                        tint = actionColor,
                    )
                }
            },
        )
        AnimatedVisibility(visible = contentSearch.visible) {
            ArticleContentSearchPanel(state = contentSearch)
        }
    }
}

@Composable
private fun ArticleMainBottomBar(
    viewModel: ArticleViewModel,
    onVote: (VoteUpState) -> Unit,
    userMessages: UserMessageSink,
    bottomBarState: ArticleBottomBarState,
    readingPlayerOverlayPadding: Dp,
    onShowComments: () -> Unit,
    onShowCollectionDialog: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (bottomBarState.showSlot) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { bottomBarState.heightPx = it.height.toFloat() }
                    .graphicsLayer {
                        translationY = bottomBarState.offset.value
                        alpha = if (bottomBarState.heightPx > 0f) {
                            1f - (bottomBarState.offset.value / bottomBarState.heightPx)
                        } else {
                            1f
                        }
                    },
            ) {
                ArticleActionBar(
                    viewModel = viewModel,
                    onVote = onVote,
                    userMessages = userMessages,
                    onShowComments = onShowComments,
                    onShowCollectionDialog = onShowCollectionDialog,
                )
            }
        }
        Spacer(modifier = Modifier.height(readingPlayerOverlayPadding))
    }
}

@Composable
private fun ArticleWebViewLimitsDialog(
    navigator: Navigator,
    onWebViewLimitsVisibilityChange: (Boolean) -> Unit,
) {
    AppDialog(
        modifier = Modifier.testTag("article_webview_limitations"),
        title = ContentStrings.webviewDeprecated,
        summary = ContentStrings.webviewLimitations,
        confirmText = ContentStrings.goToSettings,
        onConfirm = {
            onWebViewLimitsVisibilityChange(false)
            navigator.onNavigate(Account.ReadingSettings(ARTICLE_USE_WEBVIEW_PREFERENCE_KEY))
        },
        dismissText = ContentStrings.gotIt,
        onDismissRequest = { onWebViewLimitsVisibilityChange(false) },
    )
}

@Composable
private fun ArticleMainActionsMenu(
    article: Article,
    viewModel: ArticleViewModel,
    environment: PageEnvironment,
    sharedData: ArticleAnswerSwitchData?,
    showActionsMenu: Boolean,
    userMessages: UserMessageSink,
    onActionsMenuVisibilityChange: (Boolean) -> Unit,
    onShowSummaryDialog: () -> Unit,
    onShowAigcFlagSheet: () -> Unit,
    onShowExportDialog: () -> Unit,
    onToggleImmersiveMode: () -> Unit,
) {
    ArticleActionsMenu(
        article = article,
        viewModel = viewModel,
        answerQueueFallbackProvider = sharedData?.navigator?.let { answerNavigator ->
            { limit -> answerNavigator.remainingAnswersSnapshot(article.id, limit) }
        },
        showMenu = showActionsMenu,
        onDismissRequest = { onActionsMenuVisibilityChange(false) },
        onRefreshRequest = { viewModel.loadArticle(environment, manual = true) },
        onSummaryRequest = {
            onShowSummaryDialog()
            viewModel.summary.request(environment)
        },
        onAigcFlagRequest = {
            onShowAigcFlagSheet()
            viewModel.aigc.loadFlagStatus(environment)
        },
        onExportRequest = onShowExportDialog,
        onSetImmersiveDoubleTap = {
            onToggleImmersiveMode()
            userMessages.showMessage(ContentStrings.immersiveEntered)
        },
    )
}

@Composable
private fun ArticleMainLoadState(
    viewModel: ArticleViewModel,
    environment: PageEnvironment,
    skin: AppSkinTokens,
    hasBody: Boolean,
    awaitingDetail: Boolean,
) {
    if (viewModel.loadError != null) {
        if (hasBody) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = AppDimens.Space12)
                    .testTag(ARTICLE_LOAD_ERROR_TAG),
            ) {
                Text(
                    text = ContentStrings.refreshFailedContentKept,
                    style = skin.footnote1,
                    color = skin.onSurfaceVariantSummary,
                )
                AppTextButton(
                    text = ContentStrings.retry,
                    onClick = { viewModel.loadArticle(environment, manual = true) },
                    enabled = viewModel.canLoadArticle,
                    modifier = Modifier.testTag(ARTICLE_LOAD_RETRY_TAG),
                )
            }
        } else {
            AppEmptyState(
                title = ContentStrings.contentLoadFailed,
                description = viewModel.loadError,
                modifier = Modifier.testTag(ARTICLE_LOAD_ERROR_TAG),
                action = {
                    AppButton(
                        text = ContentStrings.retry,
                        onClick = { viewModel.loadArticle(environment, manual = true) },
                        enabled = viewModel.canLoadArticle,
                        modifier = Modifier.testTag(ARTICLE_LOAD_RETRY_TAG),
                    )
                },
            )
        }
    } else if (!hasBody && awaitingDetail) {
        ContentSkeleton(SkeletonLayout.Paragraph, Modifier.testTag(ARTICLE_LOADING_TAG), description = ContentStrings.loadingContent)
    } else if (!hasBody && !viewModel.isLoading && viewModel.hasLoaded) {
        AppEmptyState(
            title = ContentStrings.noBody,
            description = ContentStrings.noBodyDescription,
            modifier = Modifier.testTag(ARTICLE_EMPTY_TAG),
        )
    }
}

@Composable
private fun ArticleMainWebView(
    article: Article,
    viewModel: ArticleViewModel,
    skin: AppSkinTokens,
    scrollState: ScrollState,
    pinAnswerDate: Boolean,
    useCards: Boolean,
    userMessages: UserMessageSink,
    onWebViewLimitsVisibilityChange: (Boolean) -> Unit,
    onRememberedScrollYSyncChange: (Boolean) -> Unit,
    onAnswerDoubleTap: () -> Unit,
) {
    AppTextButton(
        text = ContentStrings.webviewLimitationsLink,
        onClick = { onWebViewLimitsVisibilityChange(true) },
        modifier = Modifier.testTag("article_webview_notice"),
    )
    ArticleWebViewContent(
        article = article,
        html = viewModel.content,
        title = viewModel.title,
        scrollState = scrollState,
        rememberedScrollY = viewModel.visit.scrollY,
        rememberedScrollYSync = viewModel.visit.scrollSynchronized,
        onRememberedScrollYSyncChange = onRememberedScrollYSyncChange,
        onImageLoadFailed = { userMessages.showMessage(ContentStrings.imageLoadReport) },
        onDoubleTap = onAnswerDoubleTap,
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
    ) {
        if (!pinAnswerDate || (article.type == ArticleType.Article && viewModel.ipInfo != null)) {
            ArticleFooterDivider(useCards)
        }
        if (!pinAnswerDate) {
            ArticleDateTexts(viewModel)
        }
        if (article.type == ArticleType.Article && viewModel.ipInfo != null) {
            Text(
                ContentStrings.ipLocation(viewModel.ipInfo),
                color = skin.onSurfaceVariantSummary,
                style = skin.footnote2,
            )
        }
    }
    Spacer(modifier = Modifier.height((16 + 36).dp))
}

@Composable
private fun ArticleMainMarkdown(
    article: Article,
    viewModel: ArticleViewModel,
    environment: PageEnvironment,
    accountStore: ZhihuAccountStore,
    skin: AppSkinTokens,
    scrollState: ScrollState,
    pinAnswerDate: Boolean,
    useCards: Boolean,
    markdownSearch: MarkdownSearchState,
    contentSearch: ArticleContentSearchState,
    onContentReadyChange: (Boolean) -> Unit,
) {
    CompositionLocalProvider(
        LocalSegmentSelectionTarget provides SegmentSelectionTarget(
            contentId = article.id.toString(),
            contentType = when (article.type) {
                ArticleType.Answer -> "answer"
                ArticleType.Article -> "article"
            },
        ),
        LocalOnRequestContentRefresh provides {
            viewModel.loadArticle(environment)
        },
    ) {
        RenderMarkdown(
            html = viewModel.content,
            sourceHtml = viewModel.sourceContent,
            segmentCommentSnapshot = viewModel.segmentCommentSnapshot,
            modifier = Modifier
                .testTag("article_content")
                .articleMarkdownSelectionWorkaround(),
            scrollState = scrollState,
            selectable = true,
            enableScroll = false,
            searchState = markdownSearch.takeIf { contentSearch.visible },
            onContentReadyChange = onContentReadyChange,
            header = {},
            footer = {
                ArticleVideoAttachmentContent(viewModel.attachment)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start,
                ) {
                    if (!pinAnswerDate || (article.type == ArticleType.Article && viewModel.ipInfo != null)) {
                        ArticleFooterDivider(useCards)
                    }
                    if (!pinAnswerDate) {
                        ArticleDateTexts(viewModel)
                    }
                    if (article.type == ArticleType.Article && viewModel.ipInfo != null) {
                        Text(
                            ContentStrings.ipLocation(viewModel.ipInfo),
                            color = skin.onSurfaceVariantSummary,
                            style = skin.footnote2,
                        )
                    }
                    if (accountStore.session.login && viewModel.paidContentActionVisible) {
                        AppTextButton(
                            text = if (viewModel.isLoadingFullContent) ContentStrings.loadingEllipsis else ContentStrings.loadFullContent,
                            onClick = { viewModel.loadFullContent(environment) },
                            enabled = !viewModel.isLoadingFullContent,
                        )
                    }
                }
                ContentEndMarker()
                Spacer(modifier = Modifier.height((16 + 36).dp))
            },
        )
    }
}

@Composable
private fun ArticleFooterDivider(useCards: Boolean) {
    val colors = MaterialTheme.colorScheme
    val useThickDivider = useCards && !settingSkinIsMiuix()
    HorizontalDivider(
        modifier = Modifier.fillMaxWidth().padding(vertical = AppDimens.Space12),
        thickness = if (useThickDivider) AppDimens.Space4 else AppDimens.DividerThickness,
        color = if (useThickDivider) colors.surfaceContainerLow else colors.outlineVariant,
    )
}

@Composable
private fun ArticleMainOverlays(
    innerPadding: PaddingValues,
    pageTurnTarget: PageTurnTarget,
    showStatusBarScrim: Boolean,
) {
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .pageTurnViewportWithGuide(pageTurnTarget, PaddingValues()),
    )
    if (!showStatusBarScrim) return
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainer
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(statusBarHeight + 16.dp)
            .background(
                Brush.verticalGradient(smoothGradient(surfaceColor, 0.8f)),
            ),
    ) {}
}
