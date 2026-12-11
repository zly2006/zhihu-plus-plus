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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.VoteUpState
import com.github.zly2006.zhihu.export.rememberArticleExportEnvironment
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.markdown.LocalOnSegmentCommentsVisibleChange
import com.github.zly2006.zhihu.markdown.rememberMarkdownSearchState
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.platform.defaultAnswerSwitchMode
import com.github.zly2006.zhihu.platform.isAnswerSwipeSupported
import com.github.zly2006.zhihu.platform.isArticleHtmlExportSupported
import com.github.zly2006.zhihu.platform.isArticleImageExportSupported
import com.github.zly2006.zhihu.platform.isArticlePdfExportSupported
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.AnswerDoubleTapAction
import com.github.zly2006.zhihu.ui.article.AigcFlagSheet
import com.github.zly2006.zhihu.ui.article.ArticleContentSearchState
import com.github.zly2006.zhihu.ui.article.ArticleSummarySheet
import com.github.zly2006.zhihu.ui.article.CachedAnswerPreview
import com.github.zly2006.zhihu.ui.article.rememberArticleAnswerNavigationState
import com.github.zly2006.zhihu.ui.article.rememberArticleBottomBarState
import com.github.zly2006.zhihu.ui.article.rememberArticleTopBarState
import com.github.zly2006.zhihu.ui.article.rememberBottomBarAvoidingBringIntoViewSpec
import com.github.zly2006.zhihu.ui.comments.CommentPanel
import com.github.zly2006.zhihu.ui.comments.CommentPanelTarget
import com.github.zly2006.zhihu.ui.components.ANSWER_SWITCH_SENSITIVITY_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.components.AnswerHorizontalOverscroll
import com.github.zly2006.zhihu.ui.components.AnswerVerticalOverscroll
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppPullToRefreshBox
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.CollectionDialogComponent
import com.github.zly2006.zhihu.ui.components.DEFAULT_ANSWER_SWITCH_SENSITIVITY
import com.github.zly2006.zhihu.ui.components.DraggableRefreshButton
import com.github.zly2006.zhihu.ui.components.ExportDialogComponent
import com.github.zly2006.zhihu.ui.components.ListNavigationButton
import com.github.zly2006.zhihu.ui.components.PageTurnFab
import com.github.zly2006.zhihu.ui.components.RegisterRefreshShortcut
import com.github.zly2006.zhihu.ui.components.VerticalReadingProgressBar
import com.github.zly2006.zhihu.ui.components.VotersSheet
import com.github.zly2006.zhihu.ui.components.floatingControlTouchSize
import com.github.zly2006.zhihu.ui.components.listFloatingControlsEnabled
import com.github.zly2006.zhihu.ui.components.normalizedAnswerSwitchSensitivity
import com.github.zly2006.zhihu.ui.components.rememberAppPageTitleBarScrollState
import com.github.zly2006.zhihu.ui.components.rememberFloatingControlScale
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.ui.navigation.LocalAppNavEntry
import com.github.zly2006.zhihu.ui.platform.PlatformBackHandler
import com.github.zly2006.zhihu.ui.state.AccountLaunchedEffect
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_PAGE_TURN_SWITCH_ANSWER
import com.github.zly2006.zhihu.ui.subscreens.PREF_PAGE_TURN_SWITCH_ANSWER
import com.github.zly2006.zhihu.util.formatCompactCount
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import com.github.zly2006.zhihu.viewmodel.addReadHistory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val ScrollThresholdDp = 10.dp

const val ARTICLE_AUTHOR_FOLLOW_TAG = "article_author_follow"

const val ARTICLE_FULL_TITLE_TAG = "article_full_title"

const val ARTICLE_IP_INFO_TAG = "article_ip_info"

const val ARTICLE_BACK_BUTTON_TAG = "article_back_button"

const val ARTICLE_LOADING_TAG = "article_loading"

const val ARTICLE_LOAD_ERROR_TAG = "article_load_error"

const val ARTICLE_LOAD_RETRY_TAG = "article_load_retry"

const val ARTICLE_EMPTY_TAG = "article_empty"

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun ArticleScreen(
    article: Article,
    viewModel: ArticleViewModel,
    scrollState: ScrollState,
) {
    val navigator = LocalNavigator.current
    val readingPlayerOverlayPadding = LocalReadingPlayerOverlayPadding.current
    val isDualPaneReading = LocalIsDualPaneReading.current
    val readingPlayerOverlayOffsetState = LocalReadingPlayerOverlayOffsetState.current
    val environment = rememberPageEnvironment(allowGuestAccess = false)
    val exportEnvironment = rememberArticleExportEnvironment()
    val accountStore = rememberZhihuAccountStore()
    val onVote: ((VoteUpState) -> Unit)? = { state -> viewModel.toggleVoteUp(environment, state) }
    val articleNavHost = LocalArticleNavHost.current
    val articleEntryId = LocalAppNavEntry.current?.id
    val skin = LocalAppSkinTokens.current
    val displayTitle = viewModel.title.ifBlank { article.title.takeUnless { it == "loading..." }.orEmpty() }
    val hasBody = viewModel.content.isNotBlank() || viewModel.attachment != null
    val awaitingDetail = viewModel.isLoading || (!viewModel.hasLoaded && viewModel.loadError == null)

    val visit = viewModel.visit
    val coroutineScope = rememberCoroutineScope()
    val settings = rememberSettingsStore()
    val isTitleAutoHide by rememberObservedSetting(settings, "titleAutoHide") { getBoolean("titleAutoHide", false) }
    val autoHideArticleBottomBar by rememberObservedSetting(settings, "autoHideArticleBottomBar") {
        getBoolean("autoHideArticleBottomBar", true)
    }
    val configuredAnswerSwitchMode by rememberObservedSetting(settings, "answerSwitchMode") {
        getString("answerSwitchMode", defaultAnswerSwitchMode)
    }
    val answerSwitchMode = configuredAnswerSwitchMode.takeIf { isAnswerSwipeSupported } ?: "off"
    val answerSwitchSensitivity by rememberObservedSetting(settings, ANSWER_SWITCH_SENSITIVITY_PREFERENCE_KEY) {
        normalizedAnswerSwitchSensitivity(getFloat(ANSWER_SWITCH_SENSITIVITY_PREFERENCE_KEY, DEFAULT_ANSWER_SWITCH_SENSITIVITY))
    }
    val pinAnswerDate by rememberObservedSetting(settings, "pinAnswerDate") { getBoolean("pinAnswerDate", false) }
    val buttonSkipAnswer by rememberObservedSetting(settings, "buttonSkipAnswer") { getBoolean("buttonSkipAnswer", true) }
    val autoHideSkipAnswerButton by rememberObservedSetting(settings, "autoHideSkipAnswerButton") {
        getBoolean("autoHideSkipAnswerButton", true)
    }
    var answerDoubleTapAction by rememberObservedSetting(settings, ANSWER_DOUBLE_TAP_ACTION_PREFERENCE_KEY) {
        AnswerDoubleTapAction.fromPreference(
            getString(ANSWER_DOUBLE_TAP_ACTION_PREFERENCE_KEY, AnswerDoubleTapAction.None.preferenceValue),
        )
    }
    val useWebView by rememberObservedSetting(settings, ARTICLE_USE_WEBVIEW_PREFERENCE_KEY) {
        getBoolean(ARTICLE_USE_WEBVIEW_PREFERENCE_KEY, false)
    }
    val legacyWebViewActive = useWebView && isLegacyWebViewSupported
    var contentReady by remember(viewModel.content, legacyWebViewActive) { mutableStateOf(false) }
    val latestScrollContentReady by rememberUpdatedState(legacyWebViewActive || contentReady)
    val pageTurnSwitchAnswer by rememberObservedSetting(settings, PREF_PAGE_TURN_SWITCH_ANSWER) {
        getBoolean(PREF_PAGE_TURN_SWITCH_ANSWER, DEFAULT_PAGE_TURN_SWITCH_ANSWER)
    }

    fun saveAnswerDoubleTapAction(action: AnswerDoubleTapAction) {
        answerDoubleTapAction = action
        settings.putString(ANSWER_DOUBLE_TAP_ACTION_PREFERENCE_KEY, action.preferenceValue)
    }
    val userMessages = rememberUserMessageSink()
    val density = LocalDensity.current
    val readingPlayerOverlayPaddingPx = with(density) { readingPlayerOverlayPadding.roundToPx() }
    val effectiveScrollMaxValue by remember(scrollState, readingPlayerOverlayPaddingPx) {
        derivedStateOf {
            if (scrollState.maxValue == Int.MAX_VALUE) {
                Int.MAX_VALUE
            } else {
                (scrollState.maxValue - readingPlayerOverlayPaddingPx).coerceAtLeast(0)
            }
        }
    }
    val latestEffectiveScrollMaxValue by rememberUpdatedState(effectiveScrollMaxValue)
    var showComments by rememberSaveable(article.type, article.id) { mutableStateOf(false) }
    var showCollectionDialog by remember(viewModel) { mutableStateOf(false) }
    var showActionsMenu by remember(viewModel) { mutableStateOf(false) }
    var showWebViewLimits by remember { mutableStateOf(false) }
    var showSummaryDialog by remember(viewModel) { mutableStateOf(false) }
    var showAigcFlagSheet by remember(viewModel) { mutableStateOf(false) }
    var showExportDialog by remember(viewModel) { mutableStateOf(false) }
    var showDoubleTapActionDialog by remember { mutableStateOf(false) }
    var showVoters by rememberSaveable(article.type, article.id, viewModel) { mutableStateOf(false) }
    val markdownSearch = rememberMarkdownSearchState(viewModel.content)
    val contentSearch = remember(article.type, article.id, markdownSearch) { ArticleContentSearchState(markdownSearch) }
    LaunchedEffect(contentSearch) { contentSearch.observeQuery() }
    val topBarState = rememberArticleTopBarState(
        scrollState = scrollState,
        autoHide = isTitleAutoHide && !contentSearch.visible,
    )
    LaunchedEffect(legacyWebViewActive, contentSearch.visible, contentSearch.requestId, contentSearch.matchCount) {
        if (legacyWebViewActive) {
            if (contentSearch.visible) contentSearch.hide()
        } else {
            contentSearch.revealCurrent()
        }
    }
    val bottomBarState = rememberArticleBottomBarState(
        scrollState = scrollState,
        autoHide = autoHideArticleBottomBar,
        scrollDeltaThreshold = with(density) { ScrollThresholdDp.toPx() },
        showSlot = articleNavHost == null || articleNavHost.top is Article,
        navigationBarHeightPx = density.run {
            WindowInsets.navigationBars
                .asPaddingValues()
                .calculateBottomPadding()
                .toPx()
                .coerceAtLeast(0f)
        },
    )
    val sharedData = environment.answerSwitchState.takeIf { article.type == ArticleType.Answer }
    var isImmersiveMode by remember(sharedData) {
        mutableStateOf(sharedData?.isImmersiveMode ?: false)
    }
    val answerNavigationState = key(viewModel) {
        rememberArticleAnswerNavigationState(
            switchState = sharedData,
            environment = environment,
            viewModel = viewModel,
            navigator = navigator,
            navHost = articleNavHost,
            entryId = articleEntryId,
            article = article,
        )
    }
    val isAnswer = article.type == ArticleType.Answer
    val usesVerticalAnswerSwitch = isAnswer && answerSwitchMode == "vertical"
    var showSegmentComments by remember { mutableStateOf(false) }
    val pageTurnActive = !legacyWebViewActive &&
        !showComments &&
        !showSegmentComments &&
        !showCollectionDialog &&
        !showActionsMenu &&
        !showSummaryDialog &&
        !showAigcFlagSheet &&
        !showExportDialog &&
        !showDoubleTapActionDialog &&
        !showVoters
    val scrollBehavior = rememberAppPageTitleBarScrollState()
    val pageTurnTarget = rememberPageTurnTarget(
        scrollState = scrollState,
        enabled = pageTurnActive,
        maxScrollValue = effectiveScrollMaxValue,
        onPageUpAtStart = (answerNavigationState::navigateToPrevious)
            .takeIf { article.type == ArticleType.Answer && pageTurnSwitchAnswer },
        onPageDownAtEnd = (answerNavigationState::navigateToNext)
            .takeIf { article.type == ArticleType.Answer && pageTurnSwitchAnswer },
        titleBarScrollState = if (isImmersiveMode) null else scrollBehavior,
        showFabInViewport = true,
    )
    val hapticFeedback = LocalHapticFeedback.current
    val readingPlayerOverlayRouteId = articleEntryId
        ?: article.readingQueueSourceId
        ?: "${article.type}:${article.id}"
    DisposableEffect(readingPlayerOverlayOffsetState, readingPlayerOverlayRouteId, usesVerticalAnswerSwitch) {
        if (usesVerticalAnswerSwitch) {
            readingPlayerOverlayOffsetState?.beginRoute(readingPlayerOverlayRouteId)
        }
        onDispose {
            if (usesVerticalAnswerSwitch) {
                readingPlayerOverlayOffsetState?.endRoute(readingPlayerOverlayRouteId)
            }
        }
    }
    val answerPreviewVisible = remember(viewModel, usesVerticalAnswerSwitch) { mutableStateOf(false) }
    val updateAnswerOverscroll = remember(answerPreviewVisible, readingPlayerOverlayOffsetState, readingPlayerOverlayRouteId) {
        { offsetPx: Float ->
            answerPreviewVisible.value = offsetPx != 0f
            readingPlayerOverlayOffsetState?.update(readingPlayerOverlayRouteId, offsetPx)
            Unit
        }
    }

    LaunchedEffect(sharedData, isImmersiveMode) {
        if (sharedData != null) sharedData.isImmersiveMode = isImmersiveMode
    }
    ArticleImmersiveModeEffect(isImmersiveMode)

    AccountLaunchedEffect(viewModel, article.type, article.id, environment) {
        environment.addReadHistory(
            contentToken = article.id.toString(),
            contentTypeName = article.type.name.lowercase(),
        )
    }

    fun upVoteFromDoubleTap() {
        if (onVote == null) {
            userMessages.showShortMessage(ContentStrings.webVotingReadOnly)
            return
        }
        hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
        if (viewModel.voteUpState != VoteUpState.Up) onVote(VoteUpState.Up)
    }

    fun performAnswerDoubleTapAction(action: AnswerDoubleTapAction) {
        when (action) {
            AnswerDoubleTapAction.None -> Unit
            AnswerDoubleTapAction.Ask -> showDoubleTapActionDialog = true
            AnswerDoubleTapAction.VoteUp -> upVoteFromDoubleTap()
            AnswerDoubleTapAction.OpenComments -> {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                showComments = true
            }
            AnswerDoubleTapAction.ToggleImmersive -> {
                isImmersiveMode = !isImmersiveMode
            }
            AnswerDoubleTapAction.JumpToTop -> coroutineScope.launch {
                scrollState.scrollTo(0)
            }
            AnswerDoubleTapAction.JumpToBottom -> coroutineScope.launch {
                if (latestEffectiveScrollMaxValue != Int.MAX_VALUE) {
                    scrollState.scrollTo(latestEffectiveScrollMaxValue)
                }
            }
        }
    }

    fun handleAnswerDoubleTap() {
        if (article.type != ArticleType.Answer) return
        performAnswerDoubleTapAction(answerDoubleTapAction)
    }

    val onBodyDoubleTap by rememberUpdatedState(::handleAnswerDoubleTap)
    val answerDoubleTapModifier = if (isAnswer && !legacyWebViewActive && answerDoubleTapAction != AnswerDoubleTapAction.None) {
        Modifier.pointerInput(Unit) { detectTapGestures(onDoubleTap = { onBodyDoubleTap() }) }
    } else {
        Modifier
    }

    DisposableEffect(visit) {
        onDispose { visit.scrollSynchronized = false }
    }
    LaunchedEffect(viewModel, scrollState, contentReady, legacyWebViewActive, visit.scrollSynchronized) {
        if (!legacyWebViewActive && hasBody && contentReady && !visit.scrollSynchronized) {
            scrollState.scrollTo(visit.scrollY)
            visit.scrollY = scrollState.value
            visit.scrollSynchronized = true
        }
    }
    LaunchedEffect(scrollState, viewModel, environment) {
        snapshotFlow { scrollState.value }.collectLatest { currentScroll ->
            viewModel.updateAigcReadProgress(currentScroll, latestEffectiveScrollMaxValue)
            viewModel.syncAigcReadEventIfEligible(environment)
            if (visit.scrollSynchronized && latestScrollContentReady && (viewModel.content.isNotBlank() || viewModel.attachment != null)) {
                visit.scrollY = currentScroll
            }
        }
    }

    val obscuredBottomPx = bottomBarState.obscuredHeightPx + readingPlayerOverlayPaddingPx
    val obscuredTopPx = if (contentSearch.visible) topBarState.heightPx else null
    val articleBringIntoViewSpec = contentSearch.renderer.rememberBringIntoViewSpec(
        obscuredTopPx = obscuredTopPx ?: 0f,
        obscuredBottomPx = obscuredBottomPx,
        fallback = rememberBottomBarAvoidingBringIntoViewSpec(obscuredBottomPx, obscuredTopPx),
    )
    AccountLaunchedEffect(article.type, article.id, viewModel, environment, answerNavigationState) {
        val needsLoad = !viewModel.hasLoaded || viewModel.loadError != null
        if (!viewModel.hasLoaded || sharedData?.pendingNavigator != null) answerNavigationState.prepareArticle(environment)
        if (needsLoad) {
            viewModel.loadArticle(environment)
            viewModel.loadCollections(environment)
            viewModel.loadAigcFlagStatus(environment)
        }
    }

    AccountLaunchedEffect(viewModel, article.type, article.id, viewModel.content, environment) {
        if (viewModel.content.isNotBlank()) {
            viewModel.updateAigcReadProgress(scrollState.value, latestEffectiveScrollMaxValue)
            delay(15_000)
            viewModel.updateAigcReadProgress(scrollState.value, latestEffectiveScrollMaxValue)
            viewModel.syncAigcReadEventIfEligible(environment)
        }
    }
    LaunchedEffect(viewModel, scrollState, viewModel.content) {
        snapshotFlow { effectiveScrollMaxValue }.collectLatest { maxValue ->
            if (viewModel.content.isNotBlank()) {
                viewModel.updateAigcReadProgress(scrollState.value, maxValue)
            }
        }
    }

    val surface = if (settingSkinIsMiuix()) skin.surface else MaterialTheme.colorScheme.background

    @Composable
    fun MainContent(bodyViewport: (@Composable (PaddingValues, @Composable () -> Unit) -> Unit)? = null) {
        CompositionLocalProvider(LocalOnSegmentCommentsVisibleChange provides { showSegmentComments = it }) {
            ArticleMainContent(
                article = article,
                viewModel = viewModel,
                navigator = navigator,
                readingPlayerOverlayPadding = readingPlayerOverlayPadding,
                environment = environment,
                accountStore = accountStore,
                onVote = onVote,
                skin = skin,
                displayTitle = displayTitle,
                hasBody = hasBody,
                awaitingDetail = awaitingDetail,
                scrollState = scrollState,
                pinAnswerDate = pinAnswerDate,
                legacyWebViewActive = legacyWebViewActive,
                userMessages = userMessages,
                onTitleDoubleClick = {
                    coroutineScope.launch {
                        scrollState.scrollTo(0)
                        scrollBehavior.expand()
                    }
                },
                onShowComments = { showComments = true },
                onShowCollectionDialog = { showCollectionDialog = true },
                showActionsMenu = showActionsMenu,
                onActionsMenuVisibilityChange = { showActionsMenu = it },
                showWebViewLimits = showWebViewLimits,
                onWebViewLimitsVisibilityChange = { showWebViewLimits = it },
                onShowSummaryDialog = { showSummaryDialog = true },
                onShowAigcFlagSheet = { showAigcFlagSheet = true },
                onShowExportDialog = { showExportDialog = true },
                onShowVoters = { showVoters = true },
                markdownSearch = markdownSearch,
                contentSearch = contentSearch,
                topBarState = topBarState,
                bottomBarState = bottomBarState,
                sharedData = sharedData,
                isImmersiveMode = isImmersiveMode,
                onToggleImmersiveMode = { isImmersiveMode = !isImmersiveMode },
                scrollBehavior = scrollBehavior,
                pageTurnTarget = pageTurnTarget,
                articleBringIntoViewSpec = articleBringIntoViewSpec,
                onRememberedScrollYSyncChange = { visit.scrollSynchronized = it },
                onContentReadyChange = { ready ->
                    contentReady = ready
                    if (!ready) visit.scrollSynchronized = false
                },
                answerDoubleTapModifier = answerDoubleTapModifier,
                onAnswerDoubleTap = ::handleAnswerDoubleTap,
                bodyViewport = bodyViewport,
            )
        }
    }

    val nav = answerNavigationState.answerNavigator
    val canRefreshArticle = viewModel.httpClient != null && !legacyWebViewActive
    val refreshArticleEnabled = !viewModel.isLoading && !viewModel.isLoadingFullContent
    val refreshArticle = {
        if (!viewModel.isLoading && !viewModel.isLoadingFullContent) viewModel.loadArticle(environment)
    }
    if (canRefreshArticle && !showActionsMenu) RegisterRefreshShortcut(refreshArticle)

    @Composable
    fun RefreshableContent() {
        if (!canRefreshArticle) {
            MainContent()
        } else {
            AppPullToRefreshBox(
                isRefreshing = viewModel.isLoading && hasBody,
                refreshEnabled = refreshArticleEnabled,
                onRefresh = refreshArticle,
                showRefreshButton = false,
                registerKeyboardRefresh = false,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = if (isImmersiveMode) {
                        WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
                    } else {
                        with(density) { topBarState.heightPx.toDp() }
                    },
                ),
            ) { MainContent() }
        }
    }
    val direction = LocalLayoutDirection.current
    val safeDrawing = WindowInsets.safeDrawing.asPaddingValues()
    val floatingBottomBase = maxOf(safeDrawing.calculateBottomPadding(), WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()) +
        readingPlayerOverlayPadding

    fun floatingInsets(bottomBarHeightPx: Float) = PaddingValues(
        start = safeDrawing.calculateStartPadding(direction),
        top = maxOf(safeDrawing.calculateTopPadding(), with(density) { topBarState.heightPx.toDp() }),
        end = safeDrawing.calculateEndPadding(direction),
        bottom = floatingBottomBase + if (isImmersiveMode) 0.dp else with(density) { bottomBarHeightPx.toDp() },
    )

    val floatingInsets = floatingInsets(bottomBarState.visibleHeightPx)
    // 翻页按钮按完整底栏高度避让，底栏自动隐藏时位置保持不变。
    val pageTurnInsets = floatingInsets(bottomBarState.heightPx)
    val hasNextAnswerButton = isAnswer && buttonSkipAnswer && !isImmersiveMode
    val hasListNavigationButton = !legacyWebViewActive && !isImmersiveMode && listFloatingControlsEnabled()
    val floatingTouchSize = floatingControlTouchSize(rememberFloatingControlScale())
    val navigationBottomGap = if (hasNextAnswerButton) floatingTouchSize + AppDimens.Space8 else 0.dp
    // 右侧进度条结束在默认浮钮槽上方，保留整个滑块的拖动热区。
    val trailingControlsHeight = when {
        hasListNavigationButton -> floatingTouchSize + navigationBottomGap
        hasNextAnswerButton -> floatingTouchSize
        else -> 0.dp
    }
    val progressBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp
    val progressBarBottomPadding = maxOf(
        WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 96.dp,
        if (trailingControlsHeight > 0.dp) floatingInsets.calculateBottomPadding() + AppDimens.Space16 + trailingControlsHeight + AppDimens.Space8 else 0.dp,
    )

    Box(
        modifier = Modifier.fillMaxSize().background(surface),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = (if (isAnswer || isDualPaneReading) Modifier else Modifier.widthIn(max = AppDimens.ArticleReadingMaxWidth))
                .fillMaxSize()
                .testTag("article_screen_root"),
        ) {
            if (usesVerticalAnswerSwitch) {
                MainContent { padding, body ->
                    AnswerVerticalOverscroll(
                        previousAnswer = nav?.previousAnswer?.takeIf { !showActionsMenu },
                        nextAnswer = nav?.nextAnswer?.takeIf { !showActionsMenu },
                        onNavigatePrevious = answerNavigationState::navigateToPrevious,
                        onNavigateNext = answerNavigationState::navigateToNext,
                        isAtTop = { scrollState.value == 0 },
                        isAtBottom = { scrollState.value >= effectiveScrollMaxValue },
                        scrollState = scrollState,
                        viewportPadding = padding,
                        containerColor = surface,
                        answerSwitchSensitivity = answerSwitchSensitivity,
                        onOverscrollOffsetChange = updateAnswerOverscroll,
                        content = body,
                    )
                }
            } else if (isAnswer && answerSwitchMode == "horizontal") {
                AnswerHorizontalOverscroll(
                    canGoPrevious = nav?.previousAnswer != null,
                    canGoNext = nav?.nextAnswer != null,
                    onNavigatePrevious = answerNavigationState::navigateToPrevious,
                    onNavigateNext = answerNavigationState::navigateToNext,
                    previousContent = nav?.previousAnswer?.let { cached ->
                        { CachedAnswerPreview(cached, previous = true) }
                    },
                    nextContent = nav?.nextAnswer?.let { cached ->
                        { CachedAnswerPreview(cached) }
                    },
                    answerSwitchSensitivity = answerSwitchSensitivity,
                ) {
                    RefreshableContent()
                }
            } else {
                RefreshableContent()
            }

            // 页尾预览与悬浮按钮占用同一块区域，拖动和回弹时先让出预览。
            val showReaderFloatingControls = !answerPreviewVisible.value
            ListNavigationButton(
                scrollState = scrollState,
                // 详情加载也涵盖初始化，不能当作浮钮的手动刷新状态。
                isRefreshing = false,
                refreshEnabled = canRefreshArticle && refreshArticleEnabled,
                showRefreshButton = canRefreshArticle,
                onRefresh = refreshArticle,
                modifier = Modifier.padding(floatingInsets),
                floatingControlsEnabled = hasListNavigationButton && showReaderFloatingControls,
                defaultBottomGap = navigationBottomGap,
            )

            VerticalReadingProgressBar(
                scrollState = scrollState,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(
                        top = progressBarTopPadding,
                        bottom = progressBarBottomPadding,
                        end = floatingInsets.calculateEndPadding(direction) + AppDimens.Space2,
                    ),
            )

            if (showReaderFloatingControls) {
                Box(Modifier.matchParentSize().padding(pageTurnInsets)) {
                    PageTurnFab(viewportTarget = pageTurnTarget)
                }
            }
            if (hasNextAnswerButton) {
                val showSkipButton = !autoHideSkipAnswerButton || !bottomBarState.isScrollingUp
                val skipButtonAlpha by animateFloatAsState(
                    targetValue = if (showSkipButton) 1f else 0f,
                    animationSpec = tween(200),
                    label = "skipButtonAlpha",
                )
                var fabClickCount by remember(answerNavigationState) { mutableIntStateOf(0) }
                LaunchedEffect(answerNavigationState, fabClickCount) {
                    if (fabClickCount > 0) {
                        delay(350)
                        if (fabClickCount >= 2) {
                            isImmersiveMode = !isImmersiveMode
                        } else {
                            if (showSkipButton) {
                                answerNavigationState.navigateToNext()
                            }
                        }
                        fabClickCount = 0
                    }
                }
                if (showReaderFloatingControls) {
                    val miuix = settingSkinIsMiuix()
                    Box(Modifier.matchParentSize().padding(floatingInsets)) {
                        DraggableRefreshButton(
                            modifier = Modifier.graphicsLayer { alpha = skipButtonAlpha },
                            onClick = { fabClickCount++ },
                            preferenceName = "buttonSkipAnswer",
                            initiallyOnLeft = direction == LayoutDirection.Rtl,
                            shape = if (miuix) CircleShape else null,
                        ) {
                            if (answerNavigationState.navigatingToNextAnswer) {
                                AppSpinner(size = 30.dp)
                            } else {
                                AppIcon(
                                    if (miuix) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.SkipNext,
                                    contentDescription = ContentStrings.nextAnswer,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    ArticleSummarySheet(
        showDialog = showSummaryDialog,
        summaryText = viewModel.aiSummaryText,
        loading = viewModel.aiSummaryLoading,
        errorMessage = viewModel.aiSummaryError,
        onDismissRequest = {
            showSummaryDialog = false
            viewModel.cancelAiSummary()
        },
        onRetryRequest = {
            viewModel.requestAiSummary(environment)
        },
    )

    PlatformBackHandler(enabled = isImmersiveMode) {
        isImmersiveMode = false
    }

    AigcFlagSheet(
        showDialog = showAigcFlagSheet,
        viewModel = viewModel,
        onDismissRequest = { showAigcFlagSheet = false },
        onSubmitRequest = { viewModel.submitAigcFlag(environment) },
    )

    key(viewModel) {
        CollectionDialogComponent(
            showDialog = showCollectionDialog,
            onDismiss = { showCollectionDialog = false },
            collections = viewModel.collections,
            onLoadCollections = { viewModel.loadCollections(environment) },
            onToggleFavorite = { collection ->
                viewModel.toggleFavorite(collection.id, collection.isFavorited, environment)
            },
            onCreateCollection = { title, description, isPublic ->
                viewModel.createNewCollection(environment, title, description, isPublic)
            },
        )
    }

    CommentPanel(
        showComments = showComments,
        onDismiss = { showComments = false },
        target = CommentPanelTarget(
            content = article,
            isZhPlusAuthorContent = article.type == ArticleType.Answer &&
                viewModel.authorId == DataHolder.ZH_PLUS_AUTHOR_USER_ID,
            commentSegments = viewModel.commentSegments,
        ),
    )
    VotersSheet(
        show = showVoters && viewModel.httpClient != null,
        title = ContentStrings.answerUpvotes(viewModel.votersTotal, formatCompactCount(viewModel.votersTotal)),
        voters = viewModel.voters,
        isLoading = viewModel.votersLoading,
        isRefreshing = viewModel.votersLoading && viewModel.lastVotersRequestWasFirst && viewModel.voters.isNotEmpty(),
        errorMessage = viewModel.votersError,
        canLoadMore = viewModel.votersNextUrl != null,
        onDismissRequest = { showVoters = false },
        onRefresh = { viewModel.loadMoreVoters(environment, reset = true) },
        onLoadMore = { viewModel.loadMoreVoters(environment) },
        onRetry = { viewModel.loadMoreVoters(environment, reset = viewModel.lastVotersRequestWasFirst) },
        onNavigate = { person ->
            showVoters = false
            navigator.onNavigate(person)
        },
    )
    if (showDoubleTapActionDialog) {
        ArticleDoubleTapActionSheet(
            votingEnabled = onVote != null,
            onDismissRequest = { showDoubleTapActionDialog = false },
            onSelect = { action ->
                showDoubleTapActionDialog = false
                saveAnswerDoubleTapAction(action)
                when (action) {
                    AnswerDoubleTapAction.None, AnswerDoubleTapAction.Ask -> Unit
                    AnswerDoubleTapAction.VoteUp -> upVoteFromDoubleTap()
                    AnswerDoubleTapAction.OpenComments -> showComments = true
                    AnswerDoubleTapAction.ToggleImmersive -> isImmersiveMode = !isImmersiveMode
                    AnswerDoubleTapAction.JumpToTop, AnswerDoubleTapAction.JumpToBottom -> performAnswerDoubleTapAction(action)
                }
                userMessages.showMessage(ContentStrings.doubleTapActionSaved(action.label))
            },
        )
    }
    ExportDialogComponent(
        showDialog = showExportDialog,
        isHtmlExportSupported = isArticleHtmlExportSupported,
        isImageExportSupported = isArticleImageExportSupported,
        isPdfExportSupported = isArticlePdfExportSupported,
        onDismiss = { showExportDialog = false },
        onExportPdf = { includeAppAttribution, onComplete ->
            viewModel.exportToPdf(exportEnvironment, includeAppAttribution, onComplete)
        },
        onExportHtml = { includeAppAttribution, onComplete ->
            viewModel.exportToHtml(exportEnvironment, includeAppAttribution, onComplete)
        },
        onExportImage = { includeAppAttribution, width, onComplete ->
            viewModel.exportToImage(exportEnvironment, includeAppAttribution, width, onComplete)
        },
        onExportMarkdown = {
            viewModel.exportToClipboard(environment)
        },
        onExportImageWithComments = { commentCount, includeAppAttribution, width, onComplete ->
            viewModel.exportToImageWithComments(exportEnvironment, commentCount, includeAppAttribution, width, onComplete)
        },
    )
}
