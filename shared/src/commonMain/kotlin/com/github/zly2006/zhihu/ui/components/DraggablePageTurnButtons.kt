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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.zly2006.zhihu.platform.isPageTurnSupported
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.rememberObservedSetting
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_FAB_OPACITY
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_FAB_SIZE
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_PAGE_TURN_PERCENT
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_SHOW_CONTENT_END_MARKER
import com.github.zly2006.zhihu.ui.subscreens.DEFAULT_SHOW_PAGE_TURN_GUIDE
import com.github.zly2006.zhihu.ui.subscreens.FAB_SIZE_RANGE
import com.github.zly2006.zhihu.ui.subscreens.PREF_FAB_OPACITY
import com.github.zly2006.zhihu.ui.subscreens.PREF_FAB_SIZE
import com.github.zly2006.zhihu.ui.subscreens.PREF_PAGE_TURN_PERCENT
import com.github.zly2006.zhihu.ui.subscreens.PREF_SHOW_CONTENT_END_MARKER
import com.github.zly2006.zhihu.ui.subscreens.PREF_SHOW_PAGE_TURN_FAB
import com.github.zly2006.zhihu.ui.subscreens.PREF_SHOW_PAGE_TURN_GUIDE
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlin.math.roundToInt

enum class PageTurnCommand {
    PageUp,
    PageDown,
    JumpToTop,
    JumpToBottom,
}

/** Routes each command to the most recently registered eligible scroll surface. */
class PageTurnDispatcher {
    private val targets = mutableListOf<PageTurnTargetRegistration>()

    var hasActiveTarget by mutableStateOf(false)
        private set

    internal fun registerTarget(): PageTurnTargetRegistration {
        val registration = PageTurnTargetRegistration(this)
        targets += registration
        hasActiveTarget = true
        return registration
    }

    fun dispatch(command: PageTurnCommand): Boolean =
        targets
            .lastOrNull()
            ?.commands
            ?.trySend(command)
            ?.isSuccess == true

    internal fun unregisterTarget(registration: PageTurnTargetRegistration) {
        targets.remove(registration)
        registration.commands.close()
        hasActiveTarget = targets.isNotEmpty()
    }
}

internal class PageTurnTargetRegistration(
    private val dispatcher: PageTurnDispatcher,
) {
    val commands = Channel<PageTurnCommand>(Channel.BUFFERED)
    private var closed = false

    fun close() {
        if (closed) return
        closed = true
        dispatcher.unregisterTarget(this)
    }
}

val LocalPageTurnDispatcher = staticCompositionLocalOf(::PageTurnDispatcher)

/** Shared runtime configuration and optional guide state for targets under one dispatcher. */
internal class PageTurnRuntimeState(
    val dispatcher: PageTurnDispatcher,
    pageTurnPercent: Int,
    showGuide: Boolean,
    val guideColor: Color,
) {
    var pageTurnPercent by mutableIntStateOf(pageTurnPercent)
    var showGuide by mutableStateOf(showGuide)

    /** Distance from the visible top to the previous page's edge after the latest page turn; null hides the guide. */
    var guideLineOffset by mutableStateOf<Float?>(null)
    var pageTurnScrollInProgress by mutableStateOf(false)
}

@Composable
internal fun rememberPageTurnRuntimeState(): PageTurnRuntimeState {
    val dispatcher = LocalPageTurnDispatcher.current
    val settings = rememberSettingsStore()
    val guideColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val state = remember(dispatcher, guideColor) {
        PageTurnRuntimeState(
            dispatcher = dispatcher,
            pageTurnPercent = settings
                .getInt(PREF_PAGE_TURN_PERCENT, DEFAULT_PAGE_TURN_PERCENT)
                .coerceIn(50, 100),
            showGuide = settings.getBoolean(PREF_SHOW_PAGE_TURN_GUIDE, DEFAULT_SHOW_PAGE_TURN_GUIDE),
            guideColor = guideColor,
        )
    }
    DisposableEffect(settings, state) {
        val subscription = settings.observeKeyChanges { key ->
            when (key) {
                PREF_PAGE_TURN_PERCENT ->
                    state.pageTurnPercent = settings
                        .getInt(PREF_PAGE_TURN_PERCENT, DEFAULT_PAGE_TURN_PERCENT)
                        .coerceIn(50, 100)
                PREF_SHOW_PAGE_TURN_GUIDE ->
                    state.showGuide =
                        settings.getBoolean(PREF_SHOW_PAGE_TURN_GUIDE, DEFAULT_SHOW_PAGE_TURN_GUIDE).also { showGuide ->
                            if (!showGuide) state.guideLineOffset = null
                        }
            }
        }
        onDispose(subscription::close)
    }
    return state
}

/** Registers the target only while its owning page is active and consumes commands in composition scope. */
@Composable
private fun PageTurnTargetRegistrationEffect(
    dispatcher: PageTurnDispatcher,
    active: Boolean,
    onCommand: suspend (PageTurnCommand) -> Unit,
) {
    val currentHandler by rememberUpdatedState(onCommand)
    var registration by remember(dispatcher) { mutableStateOf<PageTurnTargetRegistration?>(null) }

    DisposableEffect(dispatcher, active) {
        if (active) registration = dispatcher.registerTarget()
        onDispose {
            registration?.close()
            registration = null
        }
    }
    registration?.let { target ->
        LaunchedEffect(target) {
            for (command in target.commands) currentHandler(command)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DraggablePageTurnButtons(
    onPageUp: () -> Unit,
    onPageDown: () -> Unit,
    onLongPressUp: () -> Unit,
    onLongPressDown: () -> Unit,
    modifier: Modifier = Modifier,
    preferenceName: String = "fabPageTurn",
) {
    val density = LocalDensity.current
    val screenSize = LocalWindowInfo.current.containerSize
    val settings = rememberSettingsStore()
    val fabSizeValue by rememberObservedSetting(settings, PREF_FAB_SIZE) {
        getInt(PREF_FAB_SIZE, DEFAULT_FAB_SIZE)
    }
    val buttonSize = 56.dp * fabSizeValue.coerceIn(FAB_SIZE_RANGE) / 100
    val gap = 4.dp
    val columnHeight = buttonSize * 2 + gap
    val defaultY = with(density) { screenSize.height - columnHeight.toPx() - 80.dp.toPx() }
    var offsetX by remember(preferenceName) { mutableFloatStateOf(settings.getFloat("$preferenceName-x", 0f)) }
    var offsetY by remember(preferenceName) { mutableFloatStateOf(settings.getFloat("$preferenceName-y", defaultY)) }

    var dragging by remember { mutableStateOf(false) }

    fun clampPositionToViewport() {
        with(density) {
            val maxX = (screenSize.width - buttonSize.toPx()).coerceAtLeast(0f)
            val maxY = (screenSize.height - columnHeight.toPx()).coerceAtLeast(0f)
            offsetX = when {
                dragging -> offsetX.coerceIn(0f, maxX)
                // 松手后只停靠左右两侧；按当前尺寸重新贴边，按钮大小改变后不会离开右边缘。
                offsetX < screenSize.width / 2f -> 0f
                else -> maxX
            }
            offsetY = offsetY.coerceIn(0f, maxY)
        }
    }

    LaunchedEffect(screenSize, density, preferenceName, buttonSize) {
        clampPositionToViewport()
    }
    val hapticFeedback = LocalHapticFeedback.current
    val fabOpacityValue by rememberObservedSetting(settings, PREF_FAB_OPACITY) {
        getInt(PREF_FAB_OPACITY, DEFAULT_FAB_OPACITY)
    }
    val opacityFraction = fabOpacityValue.coerceIn(10, 100) / 100f
    val fabColor = FloatingActionButtonDefaults.containerColor.copy(alpha = opacityFraction)
    val iconTint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = opacityFraction)

    Column(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .pointerInput(screenSize, density, preferenceName, buttonSize) {
                detectDragGestures(
                    onDragStart = {
                        dragging = true
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragEnd = {
                        dragging = false
                        clampPositionToViewport()
                        settings.putFloat("$preferenceName-x", offsetX)
                        settings.putFloat("$preferenceName-y", offsetY)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (dragging) {
                            offsetX += dragAmount.x
                            offsetY += dragAmount.y
                            clampPositionToViewport()
                        }
                    },
                )
            },
    ) {
        PageTurnButton(Icons.Default.KeyboardArrowUp, "上翻页", onPageUp, onLongPressUp, buttonSize, fabColor, iconTint)
        Spacer(modifier = Modifier.height(gap))
        PageTurnButton(
            Icons.Default.KeyboardArrowDown,
            "下翻页",
            onPageDown,
            onLongPressDown,
            buttonSize,
            fabColor,
            iconTint,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PageTurnButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    size: Dp,
    color: Color,
    iconTint: Color,
) {
    Surface(
        shape = CircleShape,
        color = color,
        modifier = Modifier.size(size).combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
            indication = null,
            interactionSource = remember { MutableInteractionSource() },
        ),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(icon, contentDescription = description, tint = iconTint, modifier = Modifier.size(size * 24 / 56))
        }
    }
}

@Composable
fun PageTurnFab(
    dispatcher: PageTurnDispatcher = LocalPageTurnDispatcher.current,
    modifier: Modifier = Modifier,
    preferenceName: String = "fabPageTurn",
) {
    val settings = rememberSettingsStore()
    val showFab by rememberObservedSetting(settings, PREF_SHOW_PAGE_TURN_FAB) {
        getBoolean(PREF_SHOW_PAGE_TURN_FAB, false)
    }
    if (!isPageTurnSupported || !showFab || !dispatcher.hasActiveTarget) return
    DraggablePageTurnButtons(
        onPageUp = { dispatcher.dispatch(PageTurnCommand.PageUp) },
        onPageDown = { dispatcher.dispatch(PageTurnCommand.PageDown) },
        onLongPressUp = { dispatcher.dispatch(PageTurnCommand.JumpToTop) },
        onLongPressDown = { dispatcher.dispatch(PageTurnCommand.JumpToBottom) },
        modifier = modifier,
        preferenceName = preferenceName,
    )
}

/** A real layout item placed after the final piece of content, so the marker never overlaps it. */
@Composable
fun ContentEndMarker(modifier: Modifier = Modifier) {
    val settings = rememberSettingsStore()
    val visible by rememberObservedSetting(settings, PREF_SHOW_CONTENT_END_MARKER) {
        getBoolean(PREF_SHOW_CONTENT_END_MARKER, DEFAULT_SHOW_CONTENT_END_MARKER)
    }
    if (!isPageTurnSupported || !visible) return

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

/** Appends [ContentEndMarker] as a real lazy-list item after all loaded content. */
fun LazyListScope.pageTurnContentEndMarker(key: Any = "page_turn_content_end_marker") {
    item(key = key) { ContentEndMarker() }
}

/** Couples a page-turn command handler with the measured viewport used to calculate one-page distance. */
@Stable
class PageTurnTarget internal constructor(
    internal val state: PageTurnRuntimeState,
) {
    internal val nestedScrollDispatcher = NestedScrollDispatcher()

    /** Height of the unobscured part of the viewport; one page turn scrolls a fraction of it. */
    internal var viewportHeight = 0f
}

private val NoOpNestedScrollConnection = object : NestedScrollConnection {}

/**
 * Reports this scroll surface's visible region to [target] and, when enabled in settings, draws the
 * overlap guide left by the latest page turn. This modifier must wrap the actual scrolling viewport.
 * It also attaches the nested scroll dispatch node through which page turns emit synthetic scroll
 * events to outer connections (see [dispatchPageTurnScroll]).
 *
 * When the viewport extends under bars that overlay it (typically the Scaffold padding that is also
 * passed as the list's content padding), pass their heights as [obscuredPadding] so page distance and
 * the guide only use the part the reader can see.
 */
fun Modifier.pageTurnViewportWithGuide(
    target: PageTurnTarget,
    obscuredPadding: PaddingValues = PaddingValues(),
): Modifier =
    nestedScroll(NoOpNestedScrollConnection, target.nestedScrollDispatcher)
        .drawWithContent {
            drawContent()
            val top = obscuredPadding.calculateTopPadding().toPx()
            target.viewportHeight = (size.height - top - obscuredPadding.calculateBottomPadding().toPx()).coerceAtLeast(0f)
            val state = target.state
            val offset = state.guideLineOffset
            if (state.showGuide && offset != null) {
                val y = top + offset
                drawLine(
                    color = state.guideColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                )
            }
        }

/**
 * Performs a programmatic page scroll while emitting nested scroll events to outer connections,
 * so UI that reacts to scroll direction (auto-hiding bars, collapsing toolbars) also responds to
 * page turns, matching touch scrolling. Events use [NestedScrollSource.SideEffect], so connections
 * that only react to direct user input (e.g. the answer switch overscroll) ignore them.
 *
 * Outer connections consume in `onPreScroll` first. Any remaining distance scrolls the content.
 * Returns the amount the content actually scrolled, so callers can skip drawing the page guide
 * when nothing moved. The zero-velocity completion lets ancestors settle using their existing
 * snap behavior without probing or repeatedly spending the page's scroll distance.
 * [deltaPx] follows the [ScrollableState] convention (positive towards the content end); nested
 * scroll events use the opposite sign, matching gestures.
 */
private suspend fun NestedScrollDispatcher.dispatchPageTurnScroll(
    scrollState: ScrollableState,
    deltaPx: Float,
): Float {
    val preConsumed = dispatchPreScroll(Offset(0f, -deltaPx), NestedScrollSource.SideEffect).y
    val childDelta = deltaPx + preConsumed
    val consumed = if (childDelta != 0f) scrollState.scrollBy(childDelta) else 0f
    dispatchPostScroll(
        Offset(0f, -consumed),
        Offset(0f, -(childDelta - consumed)),
        NestedScrollSource.SideEffect,
    )
    dispatchPostFling(Velocity.Zero, Velocity.Zero)
    return consumed
}

/**
 * Creates a target for a continuous [ScrollState]. Boundary callbacks optionally turn an extra page command at the
 * start or end into navigation to adjacent content.
 */
@Composable
fun rememberPageTurnTarget(
    scrollState: ScrollState,
    enabled: Boolean,
    maxScrollValue: Int = scrollState.maxValue,
    onPageUpAtStart: (() -> Unit)? = null,
    onPageDownAtEnd: (() -> Unit)? = null,
): PageTurnTarget {
    val state = rememberPageTurnRuntimeState()
    val target = remember(state) { PageTurnTarget(state) }
    val currentOnPageUpAtStart by rememberUpdatedState(onPageUpAtStart)
    val currentOnPageDownAtEnd by rememberUpdatedState(onPageDownAtEnd)
    val currentMaxScrollValue by rememberUpdatedState(maxScrollValue)
    LaunchedEffect(state, scrollState) {
        snapshotFlow { scrollState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !state.pageTurnScrollInProgress) state.guideLineOffset = null
        }
    }
    PageTurnTargetRegistrationEffect(state.dispatcher, enabled && isPageTurnSupported) { command ->
        state.guideLineOffset = null
        state.pageTurnScrollInProgress = true
        try {
            when (command) {
                PageTurnCommand.JumpToTop -> scrollState.scrollTo(0)
                PageTurnCommand.JumpToBottom -> scrollState.scrollTo(currentMaxScrollValue)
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
                        target.viewportHeight > 0f -> target.turnPage(scrollState, command.scrollDirection)
                    }
                }
            }
        } finally {
            state.pageTurnScrollInProgress = false
        }
    }
    return target
}

/** Creates a target for a lazy list while preserving ownership of [listState] in the calling page. */
@Composable
fun rememberPageTurnTarget(
    listState: LazyListState,
    enabled: Boolean,
): PageTurnTarget {
    val state = rememberPageTurnRuntimeState()
    val target = remember(state) { PageTurnTarget(state) }
    LaunchedEffect(state, listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !state.pageTurnScrollInProgress) state.guideLineOffset = null
        }
    }
    PageTurnTargetRegistrationEffect(state.dispatcher, enabled && isPageTurnSupported) { command ->
        state.guideLineOffset = null
        state.pageTurnScrollInProgress = true
        try {
            when (command) {
                PageTurnCommand.JumpToTop -> listState.scrollToItem(0)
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
        } finally {
            state.pageTurnScrollInProgress = false
        }
    }
    return target
}

/**
 * Scrolls one page of the visible region and records where the previous page's edge ended up, measured
 * from the visible top. The actual scrolled distance is used because the content may stop early at an
 * end or outer connections (collapsing bars) may consume part of the delta; offsets measured from the
 * visible top stay valid while those bars change the viewport afterwards.
 */
private suspend fun PageTurnTarget.turnPage(scrollState: ScrollableState, direction: Int) {
    val pageHeight = viewportHeight
    val scrolled = nestedScrollDispatcher.dispatchPageTurnScroll(
        scrollState,
        pageHeight * state.pageTurnPercent / 100f * direction,
    )
    state.guideLineOffset = when {
        !state.showGuide || scrolled == 0f -> null
        scrolled > 0f -> pageHeight - scrolled
        else -> -scrolled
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
