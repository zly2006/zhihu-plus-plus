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

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.platform.isSoftwareKeyboardVisible
import com.github.zly2006.zhihu.ui.rememberObservedSetting
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_FAB_OPACITY
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_PAGE_TURN_PERCENT
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_SHOW_CONTENT_END_MARKER
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_SHOW_PAGE_TURN_GUIDE
import com.github.zly2006.zhihu.ui.subscreens.PREF_FAB_OPACITY
import com.github.zly2006.zhihu.ui.subscreens.PREF_PAGE_TURN_PERCENT
import com.github.zly2006.zhihu.ui.subscreens.PREF_SHOW_CONTENT_END_MARKER
import com.github.zly2006.zhihu.ui.subscreens.PREF_SHOW_PAGE_TURN_FAB
import com.github.zly2006.zhihu.ui.subscreens.PREF_SHOW_PAGE_TURN_GUIDE
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

enum class PageTurnCommand {
    PageUp,
    PageDown,
    JumpToTop,
    JumpToBottom,
}

/** 浮钮和标题只控制同一访问条目的视口；硬件按键仍由窗口统一分发。 */
class PageTurnDispatcher {
    private val targets = mutableStateListOf<PageTurnTargetRegistration>()
    private val activeTarget: PageTurnTargetRegistration?
        get() = targets.lastOrNull { it.isResumed() }

    val hasActiveTarget: Boolean
        get() = activeTarget != null

    internal fun registerTarget(
        target: PageTurnTarget,
        pane: PageTurnPane?,
        showFabInViewport: Boolean,
        isResumed: () -> Boolean,
        keyboardEnabled: () -> Boolean,
    ): PageTurnTargetRegistration {
        val registration = PageTurnTargetRegistration(this, target, pane, showFabInViewport, isResumed, keyboardEnabled)
        targets += registration
        return registration
    }

    internal fun targetInPane(pane: PageTurnPane?): PageTurnTargetRegistration? = if (pane == null) {
        activeTarget?.takeIf { it.pane == null }
    } else {
        targets.lastOrNull { it.pane === pane && it.isResumed() }
    }

    /** 正文可在自己的视口内绘制按钮；栏和根窗口不重复绘制同一个目标。 */
    internal fun floatingTarget(pane: PageTurnPane?, viewportTarget: PageTurnTarget?): PageTurnTargetRegistration? = if (viewportTarget == null) {
        targetInPane(pane)?.takeUnless { it.showFabInViewport }
    } else {
        targets.lastOrNull { it.pane === pane && it.target === viewportTarget && it.showFabInViewport && it.isResumed() }
    }

    /** 键盘只交给最上层 RESUMED 目标；目标不接受键盘时不穿透到背景正文。 */
    private val keyboardTarget: PageTurnTargetRegistration?
        get() = activeTarget?.takeIf { it.keyboardEnabled() }

    internal val hasKeyboardTarget: Boolean
        get() = keyboardTarget != null

    internal fun dispatchFromKeyboard(command: PageTurnCommand): Boolean =
        keyboardTarget?.commands?.trySend(PageTurnRequest(command, fromKeyboard = true))?.isSuccess == true

    internal fun ownsKeyboard(registration: PageTurnTargetRegistration): Boolean = keyboardTarget === registration

    fun dispatch(command: PageTurnCommand): Boolean =
        activeTarget?.commands?.trySend(PageTurnRequest(command))?.isSuccess == true

    internal fun unregisterTarget(registration: PageTurnTargetRegistration) {
        targets.remove(registration)
        registration.commands.close()
    }
}

internal data class PageTurnRequest(
    val command: PageTurnCommand,
    val fromKeyboard: Boolean = false,
)

internal class PageTurnTargetRegistration(
    private val dispatcher: PageTurnDispatcher,
    val target: PageTurnTarget,
    val pane: PageTurnPane?,
    val showFabInViewport: Boolean,
    val isResumed: () -> Boolean,
    val keyboardEnabled: () -> Boolean,
) {
    val commands = Channel<PageTurnRequest>(Channel.BUFFERED)
    var isClosed = false
        private set

    fun close() {
        if (isClosed) return
        isClosed = true
        dispatcher.unregisterTarget(this)
        target.guideLineOffset = null
        target.pageTurnScrollInProgress = false
    }
}

val LocalPageTurnDispatcher = staticCompositionLocalOf(::PageTurnDispatcher)

/** 每个可摆放的导航条目持有独立作用域，包括同一个窗口中并列的条目。 */
class PageTurnPane

val LocalPageTurnPane = staticCompositionLocalOf<PageTurnPane?> { null }

/** 标题不依赖浮钮偏好，双击只回到所属页面的起点。 */
@Composable
fun rememberPageTurnToStart(): (() -> Unit)? {
    val dispatcher = LocalPageTurnDispatcher.current
    val pane = LocalPageTurnPane.current
    if (dispatcher.targetInPane(pane) == null) return null
    return remember(dispatcher, pane) {
        {
            dispatcher.targetInPane(pane)?.commands?.trySend(PageTurnRequest(PageTurnCommand.JumpToTop))
        }
    }
}

/** 由支持硬件键盘的宿主在正文路由内启用，列表、设置和编辑页面默认不接收。 */
internal val LocalPageTurnKeyboardEnabled = staticCompositionLocalOf<() -> Boolean> { { false } }

/** 仅在所属页面活跃时注册目标，并在组合树协程作用域内消费命令。 */
@Composable
private fun PageTurnTargetRegistrationEffect(
    scrollState: ScrollableState,
    active: Boolean,
    showFabInViewport: Boolean = false,
    onCommand: suspend (PageTurnTarget, PageTurnCommand) -> Unit,
): PageTurnTarget {
    val dispatcher = LocalPageTurnDispatcher.current
    val pane = LocalPageTurnPane.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val keyboardEnabled by rememberUpdatedState(LocalPageTurnKeyboardEnabled.current)
    val settings = rememberSettingsStore()
    val guideColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val target = remember(dispatcher, scrollState, guideColor) { PageTurnTarget(settings, guideColor) }
    val currentHandler by rememberUpdatedState<suspend (PageTurnCommand) -> Unit> { command -> onCommand(target, command) }
    val scope = rememberCoroutineScope()

    DisposableEffect(settings, target) {
        val subscription = settings.observeKeyChanges { key ->
            when (key) {
                PREF_PAGE_TURN_PERCENT -> {
                    target.pageTurnPercent = settings
                        .getInt(PREF_PAGE_TURN_PERCENT, DEFAULT_PAGE_TURN_PERCENT)
                        .coerceIn(50, 100)
                }

                PREF_SHOW_PAGE_TURN_GUIDE -> {
                    target.showGuide =
                        settings.getBoolean(PREF_SHOW_PAGE_TURN_GUIDE, DEFAULT_SHOW_PAGE_TURN_GUIDE).also { showGuide ->
                            if (!showGuide) target.guideLineOffset = null
                        }
                }
            }
        }
        onDispose(subscription::close)
    }
    LaunchedEffect(target, scrollState) {
        snapshotFlow { scrollState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !target.pageTurnScrollInProgress) target.guideLineOffset = null
        }
    }
    DisposableEffect(dispatcher, target, pane, showFabInViewport, active, lifecycle) {
        val registeredTarget = if (active) {
            dispatcher.registerTarget(
                target = target,
                pane = pane,
                showFabInViewport = showFabInViewport,
                isResumed = {
                    lifecycleState == Lifecycle.State.RESUMED && lifecycle.currentState == Lifecycle.State.RESUMED
                },
                keyboardEnabled = { keyboardEnabled() },
            )
        } else {
            null
        }
        val commandJob = registeredTarget?.let { registration ->
            scope.launch {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    try {
                        for (request in registration.commands) {
                            if (registration.isClosed) break
                            if (registration.isResumed() && (!request.fromKeyboard || dispatcher.ownsKeyboard(registration))) {
                                target.guideLineOffset = null
                                target.pageTurnScrollInProgress = true
                                try {
                                    currentHandler(request.command)
                                } finally {
                                    if (!registration.isClosed) target.pageTurnScrollInProgress = false
                                }
                            }
                        }
                    } finally {
                        // 暂停不重放排队命令；已注销的旧协程不能清掉后来注册的目标状态。
                        if (!registration.isClosed) {
                            target.guideLineOffset = null
                            while (registration.commands.tryReceive().isSuccess) { }
                        }
                    }
                }
            }
        }
        onDispose {
            commandJob?.cancel()
            registeredTarget?.close()
        }
    }
    return target
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DraggablePageTurnButtons(
    onPageUp: () -> Unit,
    onPageDown: () -> Unit,
    onJumpToTop: () -> Unit,
    onJumpToBottom: () -> Unit,
    modifier: Modifier = Modifier,
    preferenceName: String = "fabPageTurn",
    defaultBottomGap: Dp = 0.dp,
) {
    val settings = rememberSettingsStore()
    val fabOpacityValue by rememberObservedSetting(settings, PREF_FAB_OPACITY) {
        getInt(PREF_FAB_OPACITY, DEFAULT_FAB_OPACITY)
    }
    val opacityFraction = fabOpacityValue.coerceIn(10, 100) / 100f
    DraggableFloatingPlacement(
        modifier = modifier,
        preferenceName = preferenceName,
        initiallyOnLeft = LocalLayoutDirection.current == LayoutDirection.Ltr,
        animateSnap = false,
        defaultBottomGap = defaultBottomGap,
        edgeMargin = AppDimens.Space16,
    ) { draggableModifier ->
        BoxWithConstraints(draggableModifier) {
            val scale = rememberFloatingControlScale()
            val size = floatingControlTouchSize(scale)
            val minimum = LocalViewConfiguration.current.minimumTouchTargetSize
            val width = maxOf(size, minimum.width)
            val height = maxOf(size, minimum.height)
            val gap = if (settingSkinIsMiuix()) AppDimens.Space12 else AppDimens.Space8
            val buttons: @Composable () -> Unit = {
                PageTurnButton(true, WidgetsStrings.pageUp, onPageUp, onJumpToTop, opacityFraction, scale)
                PageTurnButton(false, WidgetsStrings.pageDown, onPageDown, onJumpToBottom, opacityFraction, scale)
            }
            // 横屏或多行编辑器压缩视口时优先并排，放不下两个完整热区时隐藏浮钮。
            if (maxWidth >= width && maxHeight >= height * 2 + gap) {
                Column(verticalArrangement = Arrangement.spacedBy(gap)) { buttons() }
            } else if (maxHeight >= height && maxWidth >= width * 2 + gap) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) { buttons() }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PageTurnButton(
    up: Boolean,
    description: String,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    opacityFraction: Float,
    scale: Float,
) = ScaledFloatingControl(scale = scale) {
    val miuix = settingSkinIsMiuix()
    val touchTarget = Modifier.size(AppDimens.TouchTarget).combinedClickable(
        onClick = onClick,
        // 长按留给外层拖动，跳到两端改用双击。
        onDoubleClick = onDoubleClick,
        indication = if (miuix) contentClickFeedback(CircleShape) else null,
        interactionSource = if (miuix) null else remember { MutableInteractionSource() },
    )
    if (miuix) {
        MiuixPageTurnSurface(touchTarget, opacityFraction) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                AppVerticalChevron(up, contentDescription = description)
            }
        }
    } else {
        val color = FloatingActionButtonDefaults.containerColor.copy(alpha = opacityFraction)
        val shape = RoundedCornerShape(AppDimens.Space16)
        Surface(
            shape = shape,
            color = appGlassContainerColor(color),
            shadowElevation = 4.dp,
            modifier = Modifier.appGlassBlur(shape = shape, tint = color).then(touchTarget),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                AppVerticalChevron(
                    up,
                    contentDescription = description,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = opacityFraction),
                )
            }
        }
    }
}

@Composable
fun PageTurnFab(
    dispatcher: PageTurnDispatcher = LocalPageTurnDispatcher.current,
    modifier: Modifier = Modifier,
    preferenceName: String = "fabPageTurn",
    viewportTarget: PageTurnTarget? = null,
) {
    val pane = LocalPageTurnPane.current
    val settings = rememberSettingsStore()
    val showFab by rememberObservedSetting(settings, PREF_SHOW_PAGE_TURN_FAB) {
        getBoolean(PREF_SHOW_PAGE_TURN_FAB, false)
    }
    if (!showFab || dispatcher.floatingTarget(pane, viewportTarget) == null || isSoftwareKeyboardVisible()) return

    fun dispatch(command: PageTurnCommand) {
        dispatcher.floatingTarget(pane, viewportTarget)?.commands?.trySend(PageTurnRequest(command))
    }
    DraggablePageTurnButtons(
        onPageUp = { dispatch(PageTurnCommand.PageUp) },
        onPageDown = { dispatch(PageTurnCommand.PageDown) },
        onJumpToTop = { dispatch(PageTurnCommand.JumpToTop) },
        onJumpToBottom = { dispatch(PageTurnCommand.JumpToBottom) },
        modifier = modifier,
        preferenceName = preferenceName,
        defaultBottomGap = if (pane == null && viewportTarget == null) AppDimens.Space64 else 0.dp,
    )
}

/** 末尾标记作为正文之后的独立布局项，避免覆盖最后一段内容。 */
@Composable
fun ContentEndMarker(modifier: Modifier = Modifier) {
    val settings = rememberSettingsStore()
    val visible by rememberObservedSetting(settings, PREF_SHOW_CONTENT_END_MARKER) {
        getBoolean(PREF_SHOW_CONTENT_END_MARKER, DEFAULT_SHOW_CONTENT_END_MARKER)
    }
    if (!visible) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "— · —",
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            fontSize = 14.sp,
        )
    }
}

/** 将 [ContentEndMarker] 作为独立列表项放在全部已加载内容之后。 */
fun LazyListScope.pageTurnContentEndMarker(key: Any = "page_turn_content_end_marker") {
    item(key = key) { ContentEndMarker() }
}

/** 翻页处理与实测视口共用目标，以视口高度计算单页距离。 */
@Stable
class PageTurnTarget internal constructor(
    settings: SettingsStore,
    internal val guideColor: Color,
) {
    internal var pageTurnPercent by mutableIntStateOf(
        settings.getInt(PREF_PAGE_TURN_PERCENT, DEFAULT_PAGE_TURN_PERCENT).coerceIn(50, 100),
    )
    internal var showGuide by mutableStateOf(settings.getBoolean(PREF_SHOW_PAGE_TURN_GUIDE, DEFAULT_SHOW_PAGE_TURN_GUIDE))

    /** 距可见区顶部的参考线位置；null 时不绘制。 */
    internal var guideLineOffset by mutableStateOf<Float?>(null)
    internal var pageTurnScrollInProgress by mutableStateOf(false)
    internal val nestedScrollDispatcher = NestedScrollDispatcher()
    internal var viewportHeight = 0f
}

private val NoOpNestedScrollConnection = object : NestedScrollConnection {}

/**
 * 将可见滚动区域高度写入 [target]，按设置绘制最近一次翻页留下的重叠参考线；必须包裹真实滚动视口。
 * 同时挂载嵌套滚动分派节点，让翻页通过 [dispatchPageTurnScroll] 向外层连接发送合成滚动事件。
 * 默认扣除 [LocalAppContentPadding]；已经自行应用布局内边距的视口可显式传入空值。
 */
@Composable
fun Modifier.pageTurnViewportWithGuide(
    target: PageTurnTarget,
    obscuredPadding: PaddingValues = LocalAppContentPadding.current,
): Modifier =
    nestedScroll(NoOpNestedScrollConnection, target.nestedScrollDispatcher)
        .drawWithContent {
            drawContent()
            val top = obscuredPadding.calculateTopPadding().toPx()
            target.viewportHeight = (size.height - top - obscuredPadding.calculateBottomPadding().toPx()).coerceAtLeast(0f)
            val offset = target.guideLineOffset
            if (target.showGuide && offset != null) {
                val y = top + offset
                drawLine(
                    color = target.guideColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                )
            }
        }

/** 滚动一页并记录上一页边缘落在可见区内的位置；剩余内容不足一页时也按实际滚动距离定位。 */
private suspend fun PageTurnTarget.turnPage(
    scrollState: ScrollableState,
    direction: Int,
    titleBarScrollState: AppPageTitleBarScrollState? = null,
) {
    val pageHeight = viewportHeight
    val scrolled = nestedScrollDispatcher.dispatchPageTurnScroll(
        scrollState,
        pageHeight * pageTurnPercent / 100f * direction,
        titleBarScrollState,
    )
    currentCoroutineContext().ensureActive()
    guideLineOffset = when {
        !showGuide || scrolled == 0f -> null
        scrolled > 0f -> pageHeight - scrolled
        else -> -scrolled
    }
}

/**
 * 程序化翻页也向外层发送嵌套滚动事件，让自动隐藏栏和折叠工具栏与触摸滚动保持一致。
 * 使用 [NestedScrollSource.SideEffect]，只响应直接用户输入的连接（如回答切换）会忽略这些事件。
 *
 * 外层先在 `onPreScroll` 消费距离，剩余距离用于滚动正文；返回正文实际滚动量，未移动时不绘制参考线。
 * 折叠标题栏只要高度发生变化就整段消费 available，一页距离一次发出会全部耗在收起标题上；
 * 因此按 [PAGE_TURN_SCROLL_STEPS] 分段派发，标题最多多吃一段，其余交给正文，与逐帧触摸一致。
 * 以零速度结束，让祖先沿既有吸附行为归位，避免探测或重复消耗翻页距离。
 * 若提供标题栏，向下翻页被消费后先收起标题，避免随后吸附重新展开长标题。
 * [deltaPx] 沿用 [ScrollableState] 的符号约定（向内容末尾为正），嵌套滚动事件取相反符号以匹配手势。
 */
private suspend fun NestedScrollDispatcher.dispatchPageTurnScroll(
    scrollState: ScrollableState,
    deltaPx: Float,
    titleBarScrollState: AppPageTitleBarScrollState? = null,
): Float {
    val step = deltaPx / PAGE_TURN_SCROLL_STEPS
    var consumed = 0f
    var titleCollapsing = false
    repeat(PAGE_TURN_SCROLL_STEPS) {
        val preConsumed = dispatchPreScroll(Offset(0f, -step), NestedScrollSource.SideEffect).y
        val childDelta = step + preConsumed
        val stepConsumed = if (childDelta != 0f) scrollState.scrollBy(childDelta) else 0f
        dispatchPostScroll(
            Offset(0f, -stepConsumed),
            Offset(0f, -(childDelta - stepConsumed)),
            NestedScrollSource.SideEffect,
        )
        consumed += stepConsumed
        if (deltaPx > 0f && preConsumed < 0f) titleCollapsing = true
    }
    if (titleCollapsing) titleBarScrollState?.collapse()
    dispatchPostFling(Velocity.Zero, Velocity.Zero)
    return consumed
}

private const val PAGE_TURN_SCROLL_STEPS = 24

/** 为连续 [ScrollState] 创建翻页目标；到达首尾后的额外翻页命令可由边界回调导航到相邻内容。 */
@Composable
fun rememberPageTurnTarget(
    scrollState: ScrollState,
    enabled: Boolean,
    maxScrollValue: Int = scrollState.maxValue,
    onPageUpAtStart: (() -> Unit)? = null,
    onPageDownAtEnd: (() -> Unit)? = null,
    titleBarScrollState: AppPageTitleBarScrollState? = null,
    showFabInViewport: Boolean = false,
): PageTurnTarget {
    val currentOnPageUpAtStart by rememberUpdatedState(onPageUpAtStart)
    val currentOnPageDownAtEnd by rememberUpdatedState(onPageDownAtEnd)
    val currentMaxScrollValue by rememberUpdatedState(maxScrollValue)
    return PageTurnTargetRegistrationEffect(scrollState, enabled, showFabInViewport) { target, command ->
        when (command) {
            PageTurnCommand.JumpToTop -> {
                scrollState.scrollTo(0)
            }

            PageTurnCommand.JumpToBottom -> {
                scrollState.scrollTo(currentMaxScrollValue)
            }

            PageTurnCommand.PageUp,
            PageTurnCommand.PageDown,
            -> {
                val reachedStart = command == PageTurnCommand.PageUp && scrollState.value <= 0
                val reachedEnd = command == PageTurnCommand.PageDown &&
                    currentMaxScrollValue != Int.MAX_VALUE &&
                    scrollState.value >= currentMaxScrollValue
                when {
                    reachedStart && currentOnPageUpAtStart != null -> currentOnPageUpAtStart?.invoke()
                    reachedEnd && currentOnPageDownAtEnd != null -> currentOnPageDownAtEnd?.invoke()
                    target.viewportHeight > 0f -> target.turnPage(scrollState, command.scrollDirection, titleBarScrollState)
                }
            }
        }
    }
}

/** 为惰性列表创建翻页目标，[listState] 仍由调用页面持有。 */
@Composable
fun rememberPageTurnTarget(
    listState: LazyListState,
    enabled: Boolean,
    showFabInViewport: Boolean = false,
): PageTurnTarget =
    PageTurnTargetRegistrationEffect(listState, enabled, showFabInViewport) { target, command ->
        when (command) {
            PageTurnCommand.JumpToTop -> {
                listState.scrollToItem(0)
            }

            PageTurnCommand.JumpToBottom -> {
                val lastIndex = listState.layoutInfo.totalItemsCount - 1
                if (lastIndex >= 0) listState.scrollToItem(lastIndex)
            }

            PageTurnCommand.PageUp,
            PageTurnCommand.PageDown,
            -> {
                if (target.viewportHeight > 0f) target.turnPage(listState, command.scrollDirection)
            }
        }
    }

private val PageTurnCommand.scrollDirection: Int
    get() = when (this) {
        PageTurnCommand.PageUp -> -1

        PageTurnCommand.PageDown -> 1

        PageTurnCommand.JumpToTop,
        PageTurnCommand.JumpToBottom,
        -> 0
    }
