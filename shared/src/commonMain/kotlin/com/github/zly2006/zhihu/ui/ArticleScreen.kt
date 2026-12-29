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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.VoteUpState
import com.github.zly2006.zhihu.markdown.RenderMarkdown
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalIsZhihuNavEntryActive
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.LocalZhihuNavController
import com.github.zly2006.zhihu.navigation.LocalZhihuNavEntry
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.Topic
import com.github.zly2006.zhihu.platform.PlatformBackHandler
import com.github.zly2006.zhihu.platform.isAnswerSwipeSupported
import com.github.zly2006.zhihu.platform.isArticleHtmlExportSupported
import com.github.zly2006.zhihu.platform.isArticleImageExportSupported
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalLiquidGlassFloating
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.ui.AnswerDoubleTapAction
import com.github.zly2006.zhihu.ui.article.AigcFlagSheet
import com.github.zly2006.zhihu.ui.article.ArticleActionsMenu
import com.github.zly2006.zhihu.ui.article.ArticleLoadingPlaceholder
import com.github.zly2006.zhihu.ui.article.ArticleSummarySheet
import com.github.zly2006.zhihu.ui.article.ArticleVideoAttachmentContent
import com.github.zly2006.zhihu.ui.article.CachedAnswerPreview
import com.github.zly2006.zhihu.ui.article.rememberArticleAnswerNavigationState
import com.github.zly2006.zhihu.ui.article.rememberArticleBottomBarState
import com.github.zly2006.zhihu.ui.article.rememberArticleTopBarState
import com.github.zly2006.zhihu.ui.article.rememberBottomBarAvoidingBringIntoViewSpec
import com.github.zly2006.zhihu.ui.article.voteUpActiveButtonColors
import com.github.zly2006.zhihu.ui.article.voteUpNeutralButtonColors
import com.github.zly2006.zhihu.ui.article.voteUpNeutralContent
import com.github.zly2006.zhihu.ui.article.voteUpNeutralContentDuo3
import com.github.zly2006.zhihu.ui.components.ANSWER_SWITCH_SENSITIVITY_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.components.AnswerHorizontalOverscroll
import com.github.zly2006.zhihu.ui.components.AnswerVerticalOverscroll
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppCircularProgressIndicator
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AuthorBadge
import com.github.zly2006.zhihu.ui.components.CollectionDialogComponent
import com.github.zly2006.zhihu.ui.components.CommentScreenComponent
import com.github.zly2006.zhihu.ui.components.ContentEndMarker
import com.github.zly2006.zhihu.ui.components.DEFAULT_ANSWER_SWITCH_SENSITIVITY
import com.github.zly2006.zhihu.ui.components.DraggableRefreshButton
import com.github.zly2006.zhihu.ui.components.ExportDialogComponent
import com.github.zly2006.zhihu.ui.components.LiquidButton
import com.github.zly2006.zhihu.ui.components.LiquidToolbar
import com.github.zly2006.zhihu.ui.components.MyModalBottomSheet
import com.github.zly2006.zhihu.ui.components.VerticalReadingProgressBar
import com.github.zly2006.zhihu.ui.components.VotersSheet
import com.github.zly2006.zhihu.ui.components.ZhihuTwoRowsTopAppBar
import com.github.zly2006.zhihu.ui.components.normalizedAnswerSwitchSensitivity
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.components.rememberPreferCollapsedExitUntilCollapsedScrollBehavior
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_PAGE_TURN_SWITCH_ANSWER
import com.github.zly2006.zhihu.ui.subscreens.PREF_PAGE_TURN_SWITCH_ANSWER
import com.github.zly2006.zhihu.util.formatCompactCount
import com.github.zly2006.zhihu.util.formatFullDateTime
import com.github.zly2006.zhihu.util.parseEmphasizedHtmlTextWithTheme
import com.github.zly2006.zhihu.util.smoothGradient
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import com.github.zly2006.zhihu.viewmodel.addReadHistory
import com.github.zly2006.zhihu.viewmodel.rememberPaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.sharedArticleAnswerSwitchState
import com.materialkolor.ktx.harmonize
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import zhihu.shared.generated.resources.Res
import zhihu.shared.generated.resources.ic_vote_down_24dp
import zhihu.shared.generated.resources.ic_vote_up_24dp
import kotlin.math.max

private const val SCROLL_THRESHOLD = 10 // 滑动阈值，单位为dp
private val ScrollThresholdDp = SCROLL_THRESHOLD.dp

/**
 * 文章/回答详情页。
 *
 * 页面负责加载知乎回答或专栏文章，展示标题、作者、正文、附件视频、评论入口、分享/复制/朗读/浏览器打开等底部操作，
 * 正文主路径使用 Compose Markdown 渲染。回答页还承载同题回答切换手势和对应转场状态，因此改动时要同时关注
 * `answerSwitchMode`、`buttonSkipAnswer`、`autoHideArticleBottomBar`、`titleAutoHide`、`answerDoubleTapAction` 和
 * `ARTICLE_USE_WEBVIEW_PREFERENCE_KEY`。
 */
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
) {
    val navigator = LocalNavigator.current
    val readingPlayerOverlayPadding = LocalReadingPlayerOverlayPadding.current
    val readingPlayerOverlayOffsetState = LocalReadingPlayerOverlayOffsetState.current
    val environment = rememberPaginationEnvironment(allowGuestAccess = false)
    val articleNavController = LocalZhihuNavController.current
    val isNavEntryActive = LocalIsZhihuNavEntryActive.current

    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val settings = rememberSettingsStore()
    val isTitleAutoHide by rememberObservedSetting(settings, "titleAutoHide") { getBoolean("titleAutoHide", false) }
    val autoHideArticleBottomBar by rememberObservedSetting(settings, "autoHideArticleBottomBar") {
        getBoolean("autoHideArticleBottomBar", false)
    }
    val configuredAnswerSwitchMode by rememberObservedSetting(settings, "answerSwitchMode") {
        getString("answerSwitchMode", "vertical")
    }
    val answerSwitchMode = configuredAnswerSwitchMode.takeIf { isAnswerSwipeSupported } ?: "off"
    val answerSwitchSensitivity by rememberObservedSetting(settings, ANSWER_SWITCH_SENSITIVITY_PREFERENCE_KEY) {
        normalizedAnswerSwitchSensitivity(getFloat(ANSWER_SWITCH_SENSITIVITY_PREFERENCE_KEY, DEFAULT_ANSWER_SWITCH_SENSITIVITY))
    }
    val pinAnswerDate by rememberObservedSetting(settings, "pinAnswerDate") { getBoolean("pinAnswerDate", false) }
    val useDuo3ArticleActions by rememberObservedSetting(settings, "duo3_article_actions") {
        getBoolean("duo3_article_actions", false)
    }
    val buttonSkipAnswer by rememberObservedSetting(settings, "buttonSkipAnswer") { getBoolean("buttonSkipAnswer", true) }
    val autoHideSkipAnswerButton by rememberObservedSetting(settings, "autoHideSkipAnswerButton") {
        getBoolean("autoHideSkipAnswerButton", true)
    }
    var answerDoubleTapAction by rememberObservedSetting(settings, ANSWER_DOUBLE_TAP_ACTION_PREFERENCE_KEY) {
        AnswerDoubleTapAction.fromPreference(
            getString(ANSWER_DOUBLE_TAP_ACTION_PREFERENCE_KEY, AnswerDoubleTapAction.Ask.preferenceValue),
        )
    }
    val useWebView by rememberObservedSetting(settings, ARTICLE_USE_WEBVIEW_PREFERENCE_KEY) {
        getBoolean(ARTICLE_USE_WEBVIEW_PREFERENCE_KEY, false)
    }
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
    val effectiveScrollMaxValue by remember(readingPlayerOverlayPaddingPx) {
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
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showActionsMenu by remember { mutableStateOf(false) }
    var showSummaryDialog by remember { mutableStateOf(false) }
    var showAigcFlagSheet by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showDoubleTapActionDialog by remember { mutableStateOf(false) }
    var showVoters by rememberSaveable(article.type, article.id) { mutableStateOf(false) }
    val topBarState = rememberArticleTopBarState(
        scrollState = scrollState,
        autoHide = isTitleAutoHide,
    )
    val bottomBarState = rememberArticleBottomBarState(
        scrollState = scrollState,
        autoHide = autoHideArticleBottomBar,
        scrollDeltaThreshold = with(density) { ScrollThresholdDp.toPx() },
        showSlot = isNavEntryActive || articleNavController == null,
        navigationBarHeightPx = density.run {
            WindowInsets.navigationBars
                .asPaddingValues()
                .calculateBottomPadding()
                .toPx()
                .coerceAtLeast(0f)
        },
    )
    val sharedData = sharedArticleAnswerSwitchState.takeIf { article.type == ArticleType.Answer }
    var isImmersiveMode by remember(sharedData) {
        mutableStateOf(sharedData?.isImmersiveMode ?: false)
    }
    val answerNavigationState = rememberArticleAnswerNavigationState(
        switchState = sharedData,
        viewModel = viewModel,
        navigator = navigator,
        navController = articleNavController,
        answerSwitchMode = answerSwitchMode,
        readingQueueSourceId = article.readingQueueSourceId,
    )
    val usesVerticalAnswerSwitch = article.type == ArticleType.Answer && answerSwitchMode == "vertical"
    var showSegmentComments by remember { mutableStateOf(false) }
    val pageTurnActive = !(useWebView && isLegacyWebViewSupported) &&
        !showComments &&
        !showSegmentComments &&
        !showCollectionDialog &&
        !showActionsMenu &&
        !showSummaryDialog &&
        !showAigcFlagSheet &&
        !showExportDialog &&
        !showDoubleTapActionDialog &&
        !showVoters
    val pageTurnTarget = rememberPageTurnTarget(
        scrollState = scrollState,
        enabled = pageTurnActive,
        maxScrollValue = effectiveScrollMaxValue,
        onPageUpAtStart = (answerNavigationState::navigateToPrevious)
            .takeIf { article.type == ArticleType.Answer && pageTurnSwitchAnswer },
        onPageDownAtEnd = (answerNavigationState::navigateToNext)
            .takeIf { article.type == ArticleType.Answer && pageTurnSwitchAnswer },
    )
    val hapticFeedback = LocalHapticFeedback.current
    val readingPlayerOverlayRouteId = LocalZhihuNavEntry.current?.id
        ?: articleNavController?.currentEntry?.id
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
    val updateReadingPlayerOverlayOffset = remember(readingPlayerOverlayOffsetState, readingPlayerOverlayRouteId) {
        { offsetPx: Float ->
            readingPlayerOverlayOffsetState?.update(readingPlayerOverlayRouteId, offsetPx)
            Unit
        }
    }

    LaunchedEffect(sharedData, isImmersiveMode) {
        if (sharedData != null) sharedData.isImmersiveMode = isImmersiveMode
    }
    ArticleImmersiveModeEffect(isImmersiveMode)

    LaunchedEffect(Unit) {
        environment.addReadHistory(
            contentToken = article.id.toString(),
            contentTypeName = article.type.name.lowercase(),
        )
    }

    fun upVoteFromDoubleTap() {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
        if (viewModel.voteUpState != VoteUpState.Up) {
            viewModel.toggleVoteUp(environment, VoteUpState.Up)
        }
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

    val answerDoubleTapModifier = if (
        article.type == ArticleType.Answer &&
        answerDoubleTapAction != AnswerDoubleTapAction.None
    ) {
        Modifier.pointerInput(answerDoubleTapAction) {
            detectTapGestures(
                onDoubleTap = { handleAnswerDoubleTap() },
            )
        }
    } else {
        Modifier
    }

    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value }.collectLatest { currentScroll ->
            viewModel.updateAigcReadProgress(currentScroll, effectiveScrollMaxValue)
            viewModel.syncAigcReadEventIfEligible(environment)

            if (viewModel.rememberedScrollYSync) {
                viewModel.rememberedScrollY = currentScroll
            }
            if (currentScroll == viewModel.rememberedScrollY && scrollState.maxValue != Int.MAX_VALUE) {
                viewModel.rememberedScrollYSync = true
            }
        }
    }

    val articleBringIntoViewSpec = rememberBottomBarAvoidingBringIntoViewSpec(
        bottomBarState.obscuredHeightPx + readingPlayerOverlayPaddingPx,
    )
    LaunchedEffect(article.id) {
        answerNavigationState.prepareArticle()
        viewModel.loadArticle(environment)
        viewModel.loadCollections(environment)
        viewModel.loadAigcFlagStatus(environment)
    }

    LaunchedEffect(article.type, article.id, viewModel.content) {
        if (viewModel.content.isNotBlank()) {
            viewModel.updateAigcReadProgress(scrollState.value, latestEffectiveScrollMaxValue)
            delay(15_000)
            viewModel.updateAigcReadProgress(scrollState.value, latestEffectiveScrollMaxValue)
            viewModel.syncAigcReadEventIfEligible(environment)
        }
    }
    LaunchedEffect(scrollState, viewModel.content) {
        snapshotFlow { effectiveScrollMaxValue }.collectLatest { maxValue ->
            if (viewModel.content.isNotBlank()) {
                viewModel.updateAigcReadProgress(scrollState.value, maxValue)
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun MainContent() {
        val scrollBehavior = rememberPreferCollapsedExitUntilCollapsedScrollBehavior()
        // 记录历史最大滚动范围，避免顶栏展开/收起时 maxValue 短暂变化导致 scrollBehavior 抖动。
        var scrollStateMaxValue by remember { mutableIntStateOf(0) }
        LaunchedEffect(scrollState) {
            snapshotFlow { scrollState.maxValue }.collectLatest { maxValue ->
                if (maxValue != Int.MAX_VALUE) {
                    scrollStateMaxValue = max(maxValue, scrollStateMaxValue)
                }
            }
        }
        AppScaffold(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isImmersiveMode) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier),
            topBar = if (isImmersiveMode) {
                {}
            } else {
                {
                    Box(
                        modifier = Modifier
                            .onSizeChanged {
                                topBarState.heightPx = it.height.toFloat()
                            }.graphicsLayer {
                                translationY = topBarState.offset.value
                                alpha = if (topBarState.heightPx > 0f) 1f + (topBarState.offset.value / topBarState.heightPx) else 1f
                            },
                    ) {
                        ZhihuTwoRowsTopAppBar(
                            navigationIcon = {
                                AppIconButton(
                                    onClick = {
                                        if (articleNavController != null) {
                                            articleNavController.popBackStack()
                                        } else {
                                            navigator.onNavigateBack()
                                        }
                                    },
                                    colors = IconButtonDefaults.iconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                                }
                            },
                            actions = {
                                if (useDuo3ArticleActions) {
                                    AppIconButton(
                                        onClick = { showActionsMenu = true },
                                    ) {
                                        Icon(
                                            Icons.Filled.MoreVert,
                                            contentDescription = "更多选项",
                                        )
                                    }
                                }
                            },
                            title = { expanded ->
                                if (viewModel.title.isBlank() && viewModel.isLoading) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(end = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        ArticleLoadingPlaceholder(Modifier.fillMaxWidth().height(24.dp))
                                        if (expanded) {
                                            ArticleLoadingPlaceholder(Modifier.fillMaxWidth(0.7f).height(24.dp))
                                        }
                                    }
                                } else {
                                    Text(
                                        text = viewModel.title,
                                        modifier = Modifier
                                            .padding(if (expanded) PaddingValues(end = 16.dp) else PaddingValues())
                                            .let {
                                                if (article.type == ArticleType.Answer && viewModel.questionId != 0L) {
                                                    it.clickable {
                                                        navigator.onNavigate(Question(viewModel.questionId, viewModel.title))
                                                    }
                                                } else {
                                                    it
                                                }
                                            },
                                        maxLines = if (expanded) Int.MAX_VALUE else 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            },
                            subtitle = { expanded ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .padding(if (expanded) PaddingValues(vertical = 16.dp) else PaddingValues(top = 2.dp, bottom = 8.dp))
                                        .padding(end = 16.dp)
                                        .fillMaxWidth()
                                        .clickable(enabled = viewModel.authorId.isNotBlank() || viewModel.authorUrlToken.isNotBlank()) {
                                            navigator.onNavigate(
                                                com.github.zly2006.zhihu.navigation.Person(
                                                    id = viewModel.authorId,
                                                    urlToken = viewModel.authorUrlToken,
                                                    name = viewModel.authorName,
                                                ),
                                            )
                                        },
                                ) {
                                    if (viewModel.authorAvatarSrc.isNotEmpty()) {
                                        AsyncImage(
                                            model = viewModel.authorAvatarSrc,
                                            contentDescription = "作者头像",
                                            modifier = Modifier
                                                .size(if (expanded) 40.dp else 20.dp)
                                                .clip(CircleShape),
                                        )
                                    } else {
                                        if (viewModel.isLoading) {
                                            ArticleLoadingPlaceholder(
                                                Modifier.size(if (expanded) 40.dp else 20.dp).clip(CircleShape),
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(if (expanded) 40.dp else 20.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(if (expanded) 8.dp else 4.dp))

                                    Column(
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (viewModel.authorName.isBlank() && viewModel.isLoading) {
                                                ArticleLoadingPlaceholder(
                                                    Modifier
                                                        .width(96.dp)
                                                        .height(
                                                            with(density) {
                                                                (if (expanded) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium).lineHeight.toDp()
                                                            },
                                                        ).padding(vertical = 4.dp),
                                                )
                                            } else {
                                                Text(
                                                    text = viewModel.authorName,
                                                    style = if (expanded) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
                                                    color = if (expanded) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                            }
                                            if (viewModel.authorBadge != null) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                AuthorBadge(
                                                    badge = viewModel.authorBadge,
                                                    compact = !expanded,
                                                )
                                            }
                                        }
                                        if (expanded && viewModel.authorBio.isBlank() && viewModel.isLoading) {
                                            ArticleLoadingPlaceholder(
                                                Modifier
                                                    .fillMaxWidth(0.65f)
                                                    .height(
                                                        with(density) {
                                                            MaterialTheme.typography.bodyMedium.lineHeight
                                                                .toDp()
                                                        },
                                                    ).padding(vertical = 4.dp)
                                                    .testTag("article_author_bio_skeleton"),
                                            )
                                        } else if (viewModel.authorBio.isNotEmpty() && expanded) {
                                            Text(
                                                text = viewModel.authorBio,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            },
                            scrollBehavior = if (scrollStateMaxValue > 0) scrollBehavior else null,
                            colors = TopAppBarDefaults.topAppBarColors().copy(
                                scrolledContainerColor = if (MaterialTheme.colorScheme.surfaceContainer != MaterialTheme.colorScheme.background) {
                                    MaterialTheme.colorScheme.surfaceContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                            ),
                        )
                    }
                }
            },
            bottomBar = if (isImmersiveMode) {
                {}
            } else {
                @Composable {
                    // 防止在导航动画和预测性返回手势过程中，底部操作栏闪烁。
                    // 操作栏内容的共享组合，按 useDuo3ArticleActions 切换两套视觉。
                    @Composable
                    fun ActionBarContent() {
                        if (LocalUiStyle.current == UiStyle.LiquidGlass) {
                            val isUpvoted = viewModel.voteUpState == VoteUpState.Up
                            val isDownvoted = viewModel.voteUpState == VoteUpState.Down
                            val voteScale by animateFloatAsState(
                                targetValue = if (isUpvoted) 1.12f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                                label = "articleVoteScale",
                            )
                            val ttsState = rememberArticleTtsState()
                            val toggleSpeech = rememberArticleSpeechToggler()

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                // 左岛：投票胶囊 [ ▲ 7524 | ▼ ]（零二次套娃）
                                LiquidToolbar {
                                    Row(
                                        modifier = Modifier
                                            .padding(start = 2.dp)
                                            .height(36.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isUpvoted) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            ).clickable(role = Role.Button) {
                                                viewModel.toggleVoteUp(
                                                    environment,
                                                    if (isUpvoted) VoteUpState.Neutral else VoteUpState.Up,
                                                )
                                            }.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        val tint = if (isUpvoted) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_vote_up_24dp),
                                            contentDescription = "赞同",
                                            tint = tint,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .graphicsLayer {
                                                    scaleX = voteScale
                                                    scaleY = voteScale
                                                },
                                        )
                                        Text(
                                            text = viewModel.voteUpCount.toString(),
                                            color = tint,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 2.dp)
                                            .width(0.5.dp)
                                            .height(18.dp)
                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(width = 36.dp, height = 44.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) {
                                                viewModel.toggleVoteUp(
                                                    environment,
                                                    if (isDownvoted) VoteUpState.Neutral else VoteUpState.Down,
                                                )
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_vote_down_24dp),
                                            contentDescription = "反对",
                                            tint = if (isDownvoted) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                                            },
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }

                                // 中间自然呼吸留白，让正文与配图在岛间透出
                                Spacer(Modifier.weight(1f))

                                // 右岛：阅读互动胶囊 [ 🔖  💬 1154 ]
                                LiquidToolbar {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 40.dp, height = 44.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) { showCollectionDialog = true },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (viewModel.isFavorited) {
                                                Icons.Filled.Bookmark
                                            } else {
                                                Icons.Filled.BookmarkBorder
                                            },
                                            contentDescription = "收藏",
                                            tint = if (viewModel.isFavorited) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    if (ttsState.isSpeaking) {
                                        val canStop = ttsState !in listOf(
                                            TtsState.Error,
                                            TtsState.Uninitialized,
                                            TtsState.Initializing,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(width = 38.dp, height = 44.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = canStop, role = Role.Button) {
                                                    toggleSpeech("", "")
                                                    userMessages.showMessage("已停止朗读")
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                                                contentDescription = "停止朗读",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .height(44.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) { showComments = true }
                                            .padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Comment,
                                            contentDescription = "评论",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(19.dp),
                                        )
                                        Text(
                                            text = viewModel.commentCount.toString(),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                // 最右独立圆形玻璃钮 ( ··· )，复刻原生 Safari 节奏
                                if (!useDuo3ArticleActions) {
                                    CompositionLocalProvider(LocalLiquidGlassFloating provides true) {
                                        LiquidButton(
                                            onClick = { showActionsMenu = true },
                                            modifier = Modifier.size(48.dp),
                                            containerColor = Color.Unspecified,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            contentPadding = PaddingValues(0.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MoreHoriz,
                                                contentDescription = "更多选项",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (!useDuo3ArticleActions) {
                            // ── 主视觉：按钮式投票与操作区 ────────────────────────
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 8.dp)
                                    .height(36.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            color = if (viewModel.voteUpState == VoteUpState.Neutral) {
                                                voteUpNeutralContent().copy(alpha = 0.1f)
                                            } else {
                                                voteUpNeutralContent()
                                            },
                                        ),
                                    horizontalArrangement = Arrangement.Start,
                                ) {
                                    when (viewModel.voteUpState) {
                                        VoteUpState.Neutral -> {
                                            AppButton(
                                                onClick = { viewModel.toggleVoteUp(environment, VoteUpState.Up) },
                                                colors = voteUpNeutralButtonColors(),
                                                shape = RectangleShape,
                                                contentPadding = PaddingValues(horizontal = 0.dp),
                                            ) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(painterResource(Res.drawable.ic_vote_up_24dp), "赞同")
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(text = viewModel.voteUpCount.toString())
                                            }
                                            AppButton(
                                                onClick = { viewModel.toggleVoteUp(environment, VoteUpState.Down) },
                                                colors = voteUpNeutralButtonColors(),
                                                shape = RectangleShape,
                                                modifier = Modifier.height(ButtonDefaults.MinHeight).width(ButtonDefaults.MinHeight),
                                                contentPadding = PaddingValues(horizontal = 0.dp),
                                            ) {
                                                Icon(painterResource(Res.drawable.ic_vote_down_24dp), "反对")
                                            }
                                        }

                                        VoteUpState.Up -> {
                                            AppButton(
                                                onClick = { viewModel.toggleVoteUp(environment, VoteUpState.Neutral) },
                                                colors = voteUpActiveButtonColors(),
                                                shape = RectangleShape,
                                                contentPadding = PaddingValues(horizontal = 0.dp),
                                            ) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(painterResource(Res.drawable.ic_vote_up_24dp), "赞同")
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(text = viewModel.voteUpCount.toString())
                                                Spacer(modifier = Modifier.width(8.dp))
                                            }
                                        }

                                        VoteUpState.Down -> {
                                            AppButton(
                                                onClick = { viewModel.toggleVoteUp(environment, VoteUpState.Neutral) },
                                                colors = voteUpActiveButtonColors(),
                                                shape = RectangleShape,
                                                modifier = Modifier.height(ButtonDefaults.MinHeight),
                                                contentPadding = PaddingValues(horizontal = 0.dp),
                                            ) {
                                                Icon(painterResource(Res.drawable.ic_vote_down_24dp), "反对")
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("反对")
                                                Spacer(modifier = Modifier.width(8.dp))
                                            }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.End) {
                                    AppIconButton(
                                        onClick = { showCollectionDialog = true },
                                        colors = IconButtonDefaults.iconButtonColors(
                                            containerColor = if (viewModel.isFavorited) Color(0xFFF57C00) else MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = if (viewModel.isFavorited) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                    ) {
                                        Icon(if (viewModel.isFavorited) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, contentDescription = "收藏")
                                    }
                                    AppButton(
                                        onClick = { showComments = true },
                                        contentPadding = PaddingValues(start = 8.dp, end = 12.dp),
                                        colors = voteUpNeutralButtonColors(),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Comment, contentDescription = "评论")
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(text = "${viewModel.commentCount}")
                                    }

                                    AppIconButton(
                                        onClick = { showActionsMenu = true },
                                        colors = IconButtonDefaults.iconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    ) {
                                        Icon(
                                            Icons.Filled.MoreVert,
                                            contentDescription = "更多选项",
                                        )
                                    }
                                }
                            }
                        } else {
                            // ── duo3：药丸式动画投票与操作区 ────────────────────
                            Row(
                                modifier = Modifier
                                    .padding(bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 16.dp)
                                    .padding(horizontal = 16.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .padding(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AnimatedVisibility(
                                        visible = viewModel.voteUpState == VoteUpState.Neutral || viewModel.voteUpState == VoteUpState.Up,
                                    ) {
                                        val upBgColor by animateColorAsState(
                                            targetValue = if (viewModel.voteUpState == VoteUpState.Up) voteUpNeutralContentDuo3() else MaterialTheme.colorScheme.surfaceContainer,
                                        )
                                        val upContentColor by animateColorAsState(
                                            targetValue = if (viewModel.voteUpState == VoteUpState.Up) Color.White else MaterialTheme.colorScheme.onSurface,
                                        )
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(upBgColor)
                                                .clickable {
                                                    viewModel.toggleVoteUp(
                                                        environment,
                                                        if (viewModel.voteUpState == VoteUpState.Up) VoteUpState.Neutral else VoteUpState.Up,
                                                    )
                                                }.padding(6.dp, 8.dp, 12.dp, 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                painter = painterResource(Res.drawable.ic_vote_up_24dp),
                                                contentDescription = "赞同",
                                                tint = upContentColor,
                                                modifier = Modifier.size(24.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = viewModel.voteUpCount.toString(),
                                                color = upContentColor,
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                        }
                                    }

                                    AnimatedVisibility(visible = viewModel.voteUpState == VoteUpState.Neutral) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }

                                    AnimatedVisibility(
                                        visible = viewModel.voteUpState == VoteUpState.Neutral || viewModel.voteUpState == VoteUpState.Down,
                                    ) {
                                        val downBgColor by animateColorAsState(
                                            targetValue = if (viewModel.voteUpState == VoteUpState.Down) voteUpNeutralContentDuo3() else MaterialTheme.colorScheme.surfaceContainer,
                                        )
                                        val downContentColor by animateColorAsState(
                                            targetValue = if (viewModel.voteUpState == VoteUpState.Down) Color.White else MaterialTheme.colorScheme.onSurface,
                                        )
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(downBgColor)
                                                .clickable {
                                                    viewModel.toggleVoteUp(
                                                        environment,
                                                        if (viewModel.voteUpState == VoteUpState.Down) VoteUpState.Neutral else VoteUpState.Down,
                                                    )
                                                }.padding(6.dp, 8.dp, 8.dp, 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            AnimatedVisibility(visible = viewModel.voteUpState != VoteUpState.Down) {
                                                Spacer(modifier = Modifier.width(2.dp))
                                            }
                                            Icon(
                                                painter = painterResource(Res.drawable.ic_vote_down_24dp),
                                                contentDescription = "反对",
                                                tint = downContentColor,
                                                modifier = Modifier.size(24.dp),
                                            )
                                            AnimatedVisibility(visible = viewModel.voteUpState == VoteUpState.Down) {
                                                Row {
                                                    Text(
                                                        text = "反对",
                                                        color = downContentColor,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        modifier = Modifier.padding(horizontal = 4.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .padding(end = 4.dp),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    AppIconButton(
                                        onClick = { showCollectionDialog = true },
                                        colors = IconButtonDefaults.iconButtonColors(
                                            containerColor = if (viewModel.isFavorited) {
                                                Color(0xFFF57C00).harmonize(MaterialTheme.colorScheme.primary)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainer
                                            },
                                            contentColor = if (viewModel.isFavorited) {
                                                Color.White.copy(alpha = 0.87f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        ),
                                    ) {
                                        Icon(
                                            if (viewModel.isFavorited) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                            contentDescription = "收藏",
                                        )
                                    }

                                    val ttsState = rememberArticleTtsState()
                                    val toggleArticleSpeech = rememberArticleSpeechToggler()
                                    AnimatedVisibility(visible = ttsState.isSpeaking) {
                                        AppIconButton(
                                            onClick = {
                                                toggleArticleSpeech("", "")
                                                userMessages.showMessage("已停止朗读")
                                            },
                                            enabled = ttsState !in listOf(TtsState.Error, TtsState.Uninitialized, TtsState.Initializing),
                                            colors = IconButtonDefaults.iconButtonColors(
                                                containerColor = Color(0xFF4CAF50).harmonize(MaterialTheme.colorScheme.primary),
                                                contentColor = Color.White,
                                            ),
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = "停止朗读")
                                        }
                                    }

                                    AppButton(
                                        onClick = { showComments = true },
                                        contentPadding = PaddingValues(start = 8.dp, end = 12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                        ),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Comment, contentDescription = "评论")
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(text = "${viewModel.commentCount}", style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                            }
                        }
                    }

                    Column {
                        if (bottomBarState.showSlot) {
                            Box(
                                modifier = Modifier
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
                                ActionBarContent()
                            }
                        }
                        Spacer(modifier = Modifier.height(readingPlayerOverlayPadding))
                    }
                }
            },
        ) { innerPadding ->
            CompositionLocalProvider(LocalBringIntoViewSpec provides articleBringIntoViewSpec) {
                Box {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .verticalScroll(scrollState)
                            .padding(innerPadding)
                            .padding(top = 8.dp),
                    ) {
                        if (isImmersiveMode && viewModel.authorName.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = viewModel.authorId.isNotBlank() || viewModel.authorUrlToken.isNotBlank()) {
                                        navigator.onNavigate(
                                            com.github.zly2006.zhihu.navigation.Person(
                                                id = viewModel.authorId,
                                                urlToken = viewModel.authorUrlToken,
                                                name = viewModel.authorName,
                                            ),
                                        )
                                    }.padding(vertical = 8.dp),
                            ) {
                                if (viewModel.authorAvatarSrc.isNotBlank()) {
                                    AsyncImage(
                                        model = viewModel.authorAvatarSrc,
                                        contentDescription = "作者头像",
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = viewModel.authorName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        @Suppress("UnusedReceiverParameter") // 确保竖式布局
                        @Composable
                        fun ColumnScope.DateTexts() {
                            Text(
                                "发布于 " + formatFullDateTime(viewModel.createdAt),
                                color = Color.Gray,
                                fontSize = 11.sp,
                            )
                            if (viewModel.createdAt != viewModel.updatedAt) {
                                Text(
                                    "编辑于 " + formatFullDateTime(viewModel.updatedAt),
                                    color = Color.Gray,
                                    fontSize = 11.sp,
                                )
                            }
                        }

                        @Composable
                        fun ColumnScope.ArticleVotersSocialCredit() {
                            val contentLabel = when (article.type) {
                                ArticleType.Answer -> "回答"
                                ArticleType.Article -> "文章"
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            // 切换回答时正文先从缓存恢复，赞同信息稍后加载；先预留一行，避免正文跳动。
                            Box(
                                modifier = Modifier.fillMaxWidth().height(
                                    with(density) {
                                        MaterialTheme.typography.bodySmall.lineHeight
                                            .toDp()
                                    },
                                ),
                            ) {
                                val text = viewModel.votersSocialText.ifBlank {
                                    "${formatCompactCount(viewModel.votersTotal)} 人赞同了该$contentLabel"
                                }
                                val votersTextModifier = if (article.type == ArticleType.Answer) {
                                    Modifier.clickable {
                                        showVoters = true
                                        if (viewModel.voters.isEmpty()) {
                                            viewModel.loadMoreVoters(environment, reset = true)
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = votersTextModifier,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (viewModel.aigcSupportVoterCount > 0) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "有 ${formatCompactCount(viewModel.aigcSupportVoterCount)} 人认为此${contentLabel}包含AIGC内容",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }

                        if (viewModel.content.isEmpty() && viewModel.attachment == null) {
                            if (viewModel.previewContent.isNotBlank() && !(useWebView && isLegacyWebViewSupported)) {
                                RenderMarkdown(
                                    html = viewModel.previewContent,
                                    modifier = Modifier.testTag("article_preview").platformTextSelectionWorkaround(),
                                    scrollState = scrollState,
                                    selectable = true,
                                    enableScroll = false,
                                    onSegmentCommentsVisibleChange = { showSegmentComments = it },
                                )
                                Spacer(Modifier.height(16.dp))
                            } else if (viewModel.previewExcerpt.isNotBlank()) {
                                Text(
                                    text = parseEmphasizedHtmlTextWithTheme(viewModel.previewExcerpt),
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.fillMaxWidth().testTag("article_preview"),
                                )
                                Spacer(Modifier.height(16.dp))
                            }
                            if (viewModel.isLoading) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("article_body_skeleton")
                                        .semantics {
                                            contentDescription = "正在加载全文"
                                            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                                        },
                                    verticalArrangement = Arrangement.spacedBy(24.dp),
                                ) {
                                    repeat(2) {
                                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            repeat(3) {
                                                ArticleLoadingPlaceholder(Modifier.fillMaxWidth().height(16.dp))
                                            }
                                            ArticleLoadingPlaceholder(Modifier.fillMaxWidth(0.6f).height(16.dp))
                                        }
                                    }
                                }
                            }
                        }

                        if (viewModel.content.isNotEmpty() || viewModel.attachment != null) {
                            if (article.type == ArticleType.Article && viewModel.topics.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    viewModel.topics.forEach { topic ->
                                        com.github.zly2006.zhihu.ui.components.AppFilterChip(
                                            selected = false,
                                            onClick = { navigator.onNavigate(Topic(topic.id, topic.name)) },
                                            label = { Text("# ${topic.name}") },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                            val endorsements = viewModel.endorsements
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                horizontalAlignment = Alignment.Start,
                            ) {
                                if (pinAnswerDate) {
                                    DateTexts()
                                }
                                ArticleVotersSocialCredit()
                                if (endorsements.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        endorsements.forEach { endorsement ->
                                            AnswerEndorsementChip(endorsement)
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            if (useWebView && isLegacyWebViewSupported) {
                                // WebView 正文渲染已经废弃，只保留为紧急回退路径；正文外 UI 不再为它单独分支。
                                ArticleWebViewContent(
                                    article = article,
                                    html = viewModel.content,
                                    title = viewModel.title,
                                    scrollState = scrollState,
                                    rememberedScrollY = viewModel.rememberedScrollY,
                                    rememberedScrollYSync = viewModel.rememberedScrollYSync,
                                    onRememberedScrollYSyncChange = { viewModel.rememberedScrollYSync = it },
                                    onImageLoadFailed = { userMessages.showMessage("图片加载失败，请向开发者反馈") },
                                    onDoubleTap = ::handleAnswerDoubleTap,
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.End,
                                ) {
                                    if (!pinAnswerDate) {
                                        DateTexts()
                                    }
                                    if (viewModel.ipInfo != null) {
                                        Text(
                                            "IP属地：${viewModel.ipInfo}",
                                            color = Color.Gray,
                                            fontSize = 11.sp,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height((16 + 36).dp))
                            } else {
                                RenderMarkdown(
                                    html = viewModel.content,
                                    modifier = Modifier
                                        .testTag("article_content")
                                        .platformTextSelectionWorkaround(),
                                    scrollState = scrollState,
                                    selectable = true,
                                    enableScroll = false,
                                    onSegmentCommentsVisibleChange = { showSegmentComments = it },
                                    header = {},
                                    footer = {
                                        ArticleVideoAttachmentContent(viewModel.attachment)
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.End,
                                        ) {
                                            if (!pinAnswerDate) {
                                                DateTexts()
                                            }
                                            if (viewModel.ipInfo != null) {
                                                Text(
                                                    "IP属地：${viewModel.ipInfo}",
                                                    color = Color.Gray,
                                                    fontSize = 11.sp,
                                                )
                                            }
                                        }
                                        ContentEndMarker()
                                        Spacer(modifier = Modifier.height((16 + 36).dp))
                                    },
                                )
                            }
                        }
                    }
                    Spacer(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .pageTurnViewportWithGuide(pageTurnTarget),
                    )
                    // 状态栏渐变遮罩，仅 duo3 路径需要；主视觉路径不绘制。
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
            }
        }
    }

    val nav = answerNavigationState.answerNavigator
    val progressBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp
    val progressBarBottomPadding = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 96.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("article_screen_root")
            .then(answerDoubleTapModifier),
    ) {
        // 根据模式渲染
        if (article.type == ArticleType.Answer && answerSwitchMode == "vertical") {
            AnswerVerticalOverscroll(
                previousAnswer = nav?.previousAnswer,
                nextAnswer = nav?.nextAnswer,
                onNavigatePrevious = answerNavigationState::navigateToPrevious,
                onNavigateNext = answerNavigationState::navigateToNext,
                isAtTop = { scrollState.value == 0 },
                isAtBottom = { scrollState.value >= effectiveScrollMaxValue },
                scrollState = scrollState,
                answerSwitchSensitivity = answerSwitchSensitivity,
                onOverscrollOffsetChange = updateReadingPlayerOverlayOffset,
            ) {
                MainContent()
            }
        } else if (article.type == ArticleType.Answer && answerSwitchMode == "horizontal") {
            AnswerHorizontalOverscroll(
                canGoPrevious = nav?.previousAnswer != null,
                canGoNext = nav?.nextAnswer != null,
                onNavigatePrevious = answerNavigationState::navigateToPrevious,
                onNavigateNext = answerNavigationState::navigateToNext,
                previousContent = nav?.previousAnswer?.let { cached ->
                    { CachedAnswerPreview(cached) }
                },
                nextContent = nav?.nextAnswer?.let { cached ->
                    { CachedAnswerPreview(cached) }
                },
                answerSwitchSensitivity = answerSwitchSensitivity,
            ) {
                MainContent()
            }
        } else {
            MainContent()
        }

        VerticalReadingProgressBar(
            scrollState = scrollState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(
                    top = progressBarTopPadding,
                    bottom = progressBarBottomPadding,
                    end = 2.dp,
                ),
        )

        // 跳转按钮需要压在问题区和回答区之上。
        if (article.type == ArticleType.Answer && buttonSkipAnswer && !isImmersiveMode) {
            val isAtTop by remember(scrollState) {
                derivedStateOf { scrollState.value == 0 }
            }
            val showSkipButton = !autoHideSkipAnswerButton || bottomBarState.isScrollingUp || isAtTop
            val skipButtonAlpha by animateFloatAsState(
                targetValue = if (showSkipButton) 1f else 0f,
                animationSpec = tween(200),
                label = "skipButtonAlpha",
            )
            var fabClickCount by remember { mutableIntStateOf(0) }
            LaunchedEffect(fabClickCount) {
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
            DraggableRefreshButton(
                modifier = Modifier.graphicsLayer { alpha = skipButtonAlpha },
                onClick = { fabClickCount++ },
                preferenceName = "buttonSkipAnswer",
            ) {
                if (answerNavigationState.navigatingToNextAnswer) {
                    AppCircularProgressIndicator(modifier = Modifier.size(30.dp))
                } else {
                    Icon(Icons.Filled.SkipNext, contentDescription = "下一个回答")
                }
            }
        }
    }

    // 全屏菜单
    ArticleActionsMenu(
        article = article,
        viewModel = viewModel,
        answerQueueFallbackProvider = sharedData?.navigator?.let { answerNavigator ->
            { limit -> answerNavigator.remainingAnswersSnapshot(article.id, limit) }
        },
        showMenu = showActionsMenu,
        onDismissRequest = { showActionsMenu = false },
        onSummaryRequest = {
            showSummaryDialog = true
            viewModel.requestAiSummary(environment)
        },
        onAigcFlagRequest = {
            showAigcFlagSheet = true
            viewModel.loadAigcFlagStatus(environment)
        },
        onExportRequest = { showExportDialog = true },
        onSetImmersiveDoubleTap = {
            showActionsMenu = false
            // 沉浸式模式下，按返回键优先退出沉浸式，不会直接退出回答
            isImmersiveMode = !isImmersiveMode
            userMessages.showMessage("已进入沉浸式，按返回键即可退出")
        },
    )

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

    // 沉浸式模式下，返回键优先退出沉浸式
    PlatformBackHandler(enabled = isImmersiveMode) {
        isImmersiveMode = false
    }

    PlatformBackHandler(showActionsMenu) {
        showActionsMenu = false
    }

    AigcFlagSheet(
        showDialog = showAigcFlagSheet,
        viewModel = viewModel,
        onDismissRequest = { showAigcFlagSheet = false },
        onSubmitRequest = { viewModel.submitAigcFlag(environment) },
    )

    // 使用新的收藏夹对话框组件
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

    CommentScreenComponent(
        showComments = showComments,
        onDismiss = { showComments = false },
        content = article,
        isZhPlusAuthorContent = article.type == ArticleType.Answer &&
            viewModel.authorId == DataHolder.ZH_PLUS_AUTHOR_USER_ID,
    )
    VotersSheet(
        show = showVoters,
        title = "${formatCompactCount(viewModel.votersTotal)} 人赞同了该回答",
        voters = viewModel.voters,
        isLoading = viewModel.votersLoading,
        errorMessage = viewModel.votersError,
        canLoadMore = viewModel.votersNextUrl != null,
        onDismissRequest = { showVoters = false },
        onLoadMore = { viewModel.loadMoreVoters(environment) },
        onRetry = { viewModel.loadMoreVoters(environment, reset = viewModel.voters.isEmpty()) },
        onNavigate = { person ->
            showVoters = false
            navigator.onNavigate(person)
        },
    )
    if (showDoubleTapActionDialog) {
        MyModalBottomSheet(
            onDismissRequest = { showDoubleTapActionDialog = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "设置双击回答动作",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "选择以后双击回答时默认执行的动作。选择后会立即保存到设置，你也可以稍后在设置中修改。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AppButton(
                    onClick = {
                        showDoubleTapActionDialog = false
                        saveAnswerDoubleTapAction(AnswerDoubleTapAction.None)
                        userMessages.showMessage("已将双击回答动作设为：${AnswerDoubleTapAction.None.label}")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("设为无操作")
                }
                AppButton(
                    onClick = {
                        showDoubleTapActionDialog = false
                        saveAnswerDoubleTapAction(AnswerDoubleTapAction.VoteUp)
                        upVoteFromDoubleTap()
                        userMessages.showMessage("已将双击回答动作设为：${AnswerDoubleTapAction.VoteUp.label}")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("设为点赞")
                }
                AppButton(
                    onClick = {
                        showDoubleTapActionDialog = false
                        saveAnswerDoubleTapAction(AnswerDoubleTapAction.OpenComments)
                        showComments = true
                        userMessages.showMessage("已将双击回答动作设为：${AnswerDoubleTapAction.OpenComments.label}")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("设为打开评论区")
                }
                AppButton(
                    onClick = {
                        showDoubleTapActionDialog = false
                        saveAnswerDoubleTapAction(AnswerDoubleTapAction.ToggleImmersive)
                        isImmersiveMode = !isImmersiveMode
                        userMessages.showMessage("已将双击回答动作设为：${AnswerDoubleTapAction.ToggleImmersive.label}")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("设为开关沉浸式")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    listOf(AnswerDoubleTapAction.JumpToTop, AnswerDoubleTapAction.JumpToBottom).forEach { action ->
                        AppButton(
                            onClick = {
                                showDoubleTapActionDialog = false
                                saveAnswerDoubleTapAction(action)
                                performAnswerDoubleTapAction(action)
                                userMessages.showMessage("已将双击回答动作设为：${action.label}")
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(action.label)
                        }
                    }
                }
            }
        }
    }
    // 导出对话框
    ExportDialogComponent(
        showDialog = showExportDialog,
        isHtmlExportSupported = isArticleHtmlExportSupported,
        isImageExportSupported = isArticleImageExportSupported,
        onDismiss = { showExportDialog = false },
        onExportHtml = { includeAppAttribution, onComplete ->
            viewModel.exportToHtml(environment, includeAppAttribution, onComplete)
        },
        onExportImage = { includeAppAttribution, onComplete ->
            viewModel.exportToImage(environment, includeAppAttribution, onComplete)
        },
        onExportMarkdown = {
            viewModel.exportToClipboard(environment)
        },
        onExportImageWithComments = { commentCount, includeAppAttribution, onComplete ->
            viewModel.exportToImageWithComments(environment, commentCount, includeAppAttribution, onComplete)
        },
    )
}
