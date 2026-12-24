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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.github.zly2006.zhihu.navigation.LocalIsZhihuNavEntryActive
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.LocalZhihuNavController
import com.github.zly2006.zhihu.navigation.LocalZhihuNavEntry
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.navigation.PaneSlot
import com.github.zly2006.zhihu.navigation.ProjectedZhihuPanes
import com.github.zly2006.zhihu.navigation.Search
import com.github.zly2006.zhihu.navigation.TopLevelDestination
import com.github.zly2006.zhihu.navigation.ZhihuNavController
import com.github.zly2006.zhihu.navigation.ZhihuNavEntry
import com.github.zly2006.zhihu.navigation.isAccountDetailDestination
import com.github.zly2006.zhihu.navigation.isDetailPaneDestination
import com.github.zly2006.zhihu.navigation.isListPaneDestination
import com.github.zly2006.zhihu.navigation.projectZhihuPanes
import com.github.zly2006.zhihu.platform.PlatformPredictiveBackHandler
import com.github.zly2006.zhihu.viewmodel.sharedArticleAnswerSwitchState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal data class RenderedNavLayer(
    val entry: ZhihuNavEntry,
    val slot: PaneRenderSlot,
    val zIndex: Float,
    val isActive: Boolean,
    val role: LayerRole,
)

internal enum class PaneRenderSlot {
    Full,
    Left,
    Right,
}

internal enum class StackTransitionKind {
    Push,
    Pop,
    Replace,
}

internal data class StackTransitionState(
    val id: Long,
    val kind: StackTransitionKind,
    val enteringEntryId: String?,
    val enteringSlot: PaneRenderSlot?,
    val leavingEntry: ZhihuNavEntry?,
    val leavingSlot: PaneRenderSlot?,
    val underneathEntry: ZhihuNavEntry?,
    val underneathSlot: PaneRenderSlot?,
    val answerDirection: ArticleAnswerTransitionDirection,
    val startProgress: Float,
)

internal enum class LayerRole {
    Steady,
    UnderneathDrag,
    PeelingDrag,
    UnderneathTransition,
    EnteringTransition,
    LeavingTransition,
}

private class NavHostTransitionTracker(
    var previousStack: List<ZhihuNavEntry>,
    var nextTransitionId: Long = 0L,
)

/**
 * 统一单栈导航宿主。
 *
 * 无论处于手机单栏还是大屏左右双栏，所有可见页面都在同一扁平 [Box] 内按 `entry.id` 稳定挂载，
 * 窗口缩放时只更新条目所在区域与尺寸，不会重建条目或其 ViewModel / 可保存状态。
 * 预测性返回只剥离栈顶所在区域，直接露出逻辑栈里的真实底层页面。
 */
@Composable
internal fun ZhihuNavHost(
    navController: ZhihuNavController,
    isLargeLandscape: Boolean,
    listPaneWidth: Dp,
    isAccountMainTab: Boolean,
    onDragDivider: (Float) -> Unit,
    onAdjustDividerBy: (Float) -> Unit,
    onDragDividerStopped: () -> Unit,
    onNavigateTopLevel: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (ZhihuNavEntry) -> Unit,
) {
    val backStack by navController.backStack.collectAsState()
    val saveableStateHolder = rememberSaveableStateHolder()
    val hostLifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val coroutineScope = rememberCoroutineScope()

    DisposableEffect(navController) {
        navController.hostAttached = true
        onDispose {
            navController.hostAttached = false
            navController.reclaimDestroyedEntries(emptySet()).forEach(saveableStateHolder::removeState)
        }
    }

    val projected = remember(backStack, isLargeLandscape) {
        projectZhihuPanes(backStack, isLargeLandscape)
    }
    val underneathProjection = remember(backStack, isLargeLandscape) {
        if (backStack.size > 1) projectZhihuPanes(backStack.dropLast(1), isLargeLandscape) else null
    }

    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }
    var predictiveBackSwipeEdge by remember { mutableIntStateOf(0) }
    val isDraggingBack by remember { derivedStateOf { predictiveBackProgress > 0f } }
    var cancelBackJob by remember { mutableStateOf<Job?>(null) }
    var committedPredictiveProgress by remember { mutableFloatStateOf(0f) }

    val transitionTracker = remember(navController) { NavHostTransitionTracker(backStack) }
    var activeTransition by remember(navController) { mutableStateOf<StackTransitionState?>(null) }
    val transitionProgress = remember(navController) { Animatable(1f) }

    // 仅在逻辑栈真正变化时触发转场；窗口尺寸切换（单/双栏投影变化）保持零闪烁即时布局。
    LaunchedEffect(backStack) {
        val prevStack = transitionTracker.previousStack
        transitionTracker.previousStack = backStack
        if (prevStack.map { it.id } == backStack.map { it.id }) return@LaunchedEffect

        val prevProj = projectZhihuPanes(prevStack, isLargeLandscape)
        val currProj = projectZhihuPanes(backStack, isLargeLandscape)
        val prevTop = prevStack.last()
        val currTop = backStack.last()
        val prevIds = prevStack.mapTo(mutableSetOf()) { it.id }
        val currIds = backStack.mapTo(mutableSetOf()) { it.id }
        val startProgress = committedPredictiveProgress.also { committedPredictiveProgress = 0f }

        val transition = when {
            prevTop.id !in currIds && currTop.id in prevIds -> {
                val leavingSlot = slotOf(prevTop.id, prevProj)
                StackTransitionState(
                    id = ++transitionTracker.nextTransitionId,
                    kind = StackTransitionKind.Pop,
                    enteringEntryId = null,
                    enteringSlot = null,
                    leavingEntry = prevTop,
                    leavingSlot = leavingSlot,
                    underneathEntry = null,
                    underneathSlot = null,
                    answerDirection = ArticleAnswerTransitionDirection.DEFAULT,
                    startProgress = startProgress,
                )
            }
            currTop.id !in prevIds && prevTop.id in currIds -> {
                val enteringSlot = slotOf(currTop.id, currProj)
                val coveredEntry = entryAt(enteringSlot, prevProj)?.takeIf {
                    it.id != currTop.id && currProj.activeEntries.none { active -> active.id == it.id }
                }
                StackTransitionState(
                    id = ++transitionTracker.nextTransitionId,
                    kind = StackTransitionKind.Push,
                    enteringEntryId = currTop.id,
                    enteringSlot = enteringSlot,
                    leavingEntry = null,
                    leavingSlot = null,
                    underneathEntry = coveredEntry,
                    underneathSlot = enteringSlot.takeIf { coveredEntry != null },
                    answerDirection = sharedArticleAnswerSwitchState.answerTransitionDirection,
                    startProgress = 0f,
                )
            }
            currTop.id != prevTop.id -> {
                val enteringSlot = slotOf(currTop.id, currProj)
                val leavingSlot = slotOf(prevTop.id, prevProj)
                StackTransitionState(
                    id = ++transitionTracker.nextTransitionId,
                    kind = StackTransitionKind.Replace,
                    enteringEntryId = currTop.id,
                    enteringSlot = enteringSlot,
                    leavingEntry = prevTop.takeIf { it.id !in currIds },
                    leavingSlot = leavingSlot,
                    underneathEntry = null,
                    underneathSlot = null,
                    answerDirection = sharedArticleAnswerSwitchState.answerTransitionDirection,
                    startProgress = 0f,
                )
            }
            else -> null
        }

        if (transition == null) {
            activeTransition = null
            transitionProgress.snapTo(1f)
            return@LaunchedEffect
        }

        activeTransition = transition
        transitionProgress.snapTo(transition.startProgress)
        val durationMs = when (transition.kind) {
            StackTransitionKind.Pop -> ((1f - transition.startProgress) * 240f).toInt().coerceIn(80, 240)
            StackTransitionKind.Push, StackTransitionKind.Replace -> 280
        }
        transitionProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
        )
        if (activeTransition?.id == transition.id) {
            activeTransition = null
        }
    }

    LaunchedEffect(isLargeLandscape) {
        if (activeTransition != null) {
            activeTransition = null
            transitionProgress.snapTo(1f)
        }
    }

    val currentNavController by rememberUpdatedState(navController)
    PlatformPredictiveBackHandler(
        enabled = navController.canPopBack,
        onSwipeEdge = { edge -> predictiveBackSwipeEdge = edge },
        onProgress = { progress ->
            cancelBackJob?.cancel()
            activeTransition = null
            predictiveBackProgress = progress.coerceIn(0f, 1f)
        },
        onCancel = {
            cancelBackJob?.cancel()
            val start = predictiveBackProgress
            cancelBackJob = coroutineScope.launch {
                val anim = Animatable(start)
                anim.animateTo(0f, tween(durationMillis = 180, easing = FastOutSlowInEasing)) {
                    predictiveBackProgress = value
                }
            }
        },
        onBack = {
            cancelBackJob?.cancel()
            committedPredictiveProgress = predictiveBackProgress
            predictiveBackProgress = 0f
            currentNavController.popBackStack()
        },
    )

    val layers = remember(projected, underneathProjection, isDraggingBack, activeTransition) {
        buildRenderedLayers(
            projected = projected,
            underneathProjection = underneathProjection,
            isDraggingBack = isDraggingBack,
            transition = activeTransition,
        )
    }

    SideEffect {
        syncEntryLifecycles(
            backStack = backStack,
            layers = layers,
            hostLifecycleState = hostLifecycleState,
        )
    }

    LaunchedEffect(backStack, layers, hostLifecycleState) {
        syncEntryLifecycles(
            backStack = backStack,
            layers = layers,
            hostLifecycleState = hostLifecycleState,
        )
        val retainedIds = layers.mapTo(mutableSetOf()) { it.entry.id }
        navController.reclaimDestroyedEntries(retainedIds).forEach(saveableStateHolder::removeState)
    }

    val showDualDivider = projected is ProjectedZhihuPanes.DualPane ||
        (isDraggingBack && underneathProjection is ProjectedZhihuPanes.DualPane)
    val showEmptyDetailBackdrop = shouldShowEmptyDetailBackdrop(
        projected = projected,
        underneathProjection = underneathProjection,
        isDraggingBack = isDraggingBack,
        transition = activeTransition,
    )

    Box(modifier = modifier.fillMaxSize()) {
        if (showEmptyDetailBackdrop) {
            val isEmptyDetailActive = projected is ProjectedZhihuPanes.DualPane && projected.right == null
            Box(
                modifier = Modifier
                    .paneSlotModifier(PaneRenderSlot.Right, listPaneWidth)
                    .zIndex(if (isEmptyDetailActive) 0.5f else 0f)
                    .then(
                        if (isEmptyDetailActive) {
                            Modifier
                                .testTag("detail_pane")
                                .semantics {
                                    isTraversalGroup = true
                                    paneTitle = "详情栏"
                                }
                        } else {
                            Modifier.clearAndSetSemantics {}
                        },
                    ),
            ) {
                EmptyDetailPane()
            }
        }

        layers.forEach { layer ->
            key(layer.entry.id) {
                val isPeelingOrTransitioning = layer.role != LayerRole.Steady
                val paneTag = when {
                    !layer.isActive -> null
                    layer.slot == PaneRenderSlot.Left -> "list_pane"
                    layer.slot == PaneRenderSlot.Right -> "detail_pane"
                    layer.entry.destination.isListPaneDestination() -> "list_pane"
                    else -> "detail_pane"
                }
                val paneAccessibilityModifier = when {
                    !layer.isActive ->
                        Modifier
                            .clearAndSetSemantics {}
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                    }
                                }
                            }
                    layer.slot == PaneRenderSlot.Left -> Modifier.semantics {
                        isTraversalGroup = true
                        paneTitle = "列表栏"
                    }
                    layer.slot == PaneRenderSlot.Right -> Modifier.semantics {
                        isTraversalGroup = true
                        paneTitle = "详情栏"
                    }
                    else -> Modifier
                }
                val entryNavigator = remember(
                    navController,
                    layer.entry.id,
                    layer.entry.destination,
                    layer.slot,
                    isLargeLandscape,
                    isAccountMainTab,
                ) {
                    val isLeftPaneInDual = isLargeLandscape && layer.slot == PaneRenderSlot.Left
                    Navigator(
                        onNavigate = { destination ->
                            val shouldReplaceDetailTail = isLeftPaneInDual &&
                                (
                                    destination.isDetailPaneDestination() ||
                                        (
                                            layer.entry.destination == MainTabs &&
                                                isAccountMainTab &&
                                                destination.isAccountDetailDestination()
                                        )
                                )
                            navController.navigate(
                                route = destination,
                                source = layer.entry.destination,
                                replaceDetailTailFromEntryId = layer.entry.id.takeIf { shouldReplaceDetailTail },
                            )
                        },
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateTopLevel = onNavigateTopLevel,
                    )
                }

                Box(
                    modifier = Modifier
                        .paneSlotModifier(layer.slot, listPaneWidth)
                        .clipToBounds()
                        .zIndex(layer.zIndex)
                        .then(paneAccessibilityModifier)
                        .then(if (paneTag != null) Modifier.testTag(paneTag) else Modifier)
                        .then(
                            if (isPeelingOrTransitioning) {
                                Modifier.graphicsLayer {
                                    applyLayerMotion(
                                        layer = layer,
                                        dragProgress = predictiveBackProgress,
                                        swipeEdge = predictiveBackSwipeEdge,
                                        transition = activeTransition,
                                        transitionProgress = transitionProgress.value,
                                    )
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    saveableStateHolder.SaveableStateProvider(layer.entry.id) {
                        CompositionLocalProvider(
                            LocalViewModelStoreOwner provides layer.entry,
                            LocalLifecycleOwner provides layer.entry,
                            LocalZhihuNavController provides navController,
                            LocalZhihuNavEntry provides layer.entry,
                            LocalIsZhihuNavEntryActive provides layer.isActive,
                            LocalNavigator provides entryNavigator,
                        ) {
                            content(layer.entry)
                        }
                    }

                    if (layer.role == LayerRole.UnderneathDrag) {
                        val scrimAlpha = (1f - predictiveBackProgress).coerceIn(0f, 1f) * 0.14f
                        if (scrimAlpha > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = scrimAlpha)),
                            )
                        }
                    }
                }
            }
        }

        if (showDualDivider) {
            val dividerZ = if (projected is ProjectedZhihuPanes.DualPane) 3f else 0.5f
            ListDetailDivider(
                onDrag = onDragDivider,
                onAdjustBy = onAdjustDividerBy,
                onDragStopped = onDragDividerStopped,
                modifier = Modifier
                    .offset(x = listPaneWidth)
                    .zIndex(dividerZ),
            )
        }
    }
}

private fun Modifier.paneSlotModifier(
    slot: PaneRenderSlot,
    listPaneWidth: Dp,
): Modifier = when (slot) {
    PaneRenderSlot.Full -> fillMaxSize()
    PaneRenderSlot.Left -> width(listPaneWidth).fillMaxHeight()
    PaneRenderSlot.Right -> padding(start = listPaneWidth + LIST_DETAIL_DIVIDER_WIDTH).fillMaxSize()
}

private fun slotOf(
    entryId: String,
    projected: ProjectedZhihuPanes,
): PaneRenderSlot? = when (projected) {
    is ProjectedZhihuPanes.SinglePane -> PaneRenderSlot.Full.takeIf { projected.top.id == entryId }
    is ProjectedZhihuPanes.DualPane -> when (entryId) {
        projected.left.id -> PaneRenderSlot.Left
        projected.right?.id -> PaneRenderSlot.Right
        else -> null
    }
}

private fun entryAt(
    slot: PaneRenderSlot?,
    projected: ProjectedZhihuPanes,
): ZhihuNavEntry? = when (slot) {
    PaneRenderSlot.Full -> (projected as? ProjectedZhihuPanes.SinglePane)?.top
    PaneRenderSlot.Left -> (projected as? ProjectedZhihuPanes.DualPane)?.left
    PaneRenderSlot.Right -> (projected as? ProjectedZhihuPanes.DualPane)?.right
    null -> null
}

private fun shouldShowEmptyDetailBackdrop(
    projected: ProjectedZhihuPanes,
    underneathProjection: ProjectedZhihuPanes?,
    isDraggingBack: Boolean,
    transition: StackTransitionState?,
): Boolean {
    if (projected is ProjectedZhihuPanes.DualPane) {
        if (projected.right == null) return true
        if (isDraggingBack && projected.backTargetPane == PaneSlot.Right && projected.backRevealedEntry == null) {
            return true
        }
        if (transition?.enteringSlot == PaneRenderSlot.Right && transition.underneathEntry == null) {
            return true
        }
    }
    if (isDraggingBack && underneathProjection is ProjectedZhihuPanes.DualPane && underneathProjection.right == null) {
        return true
    }
    return false
}

internal fun buildRenderedLayers(
    projected: ProjectedZhihuPanes,
    underneathProjection: ProjectedZhihuPanes?,
    isDraggingBack: Boolean,
    transition: StackTransitionState?,
): List<RenderedNavLayer> {
    val map = LinkedHashMap<String, RenderedNavLayer>()

    fun putIfAbsent(layer: RenderedNavLayer) {
        if (layer.entry.id !in map) {
            map[layer.entry.id] = layer
        }
    }

    if (isDraggingBack && underneathProjection != null) {
        when (projected) {
            is ProjectedZhihuPanes.SinglePane -> {
                when (underneathProjection) {
                    is ProjectedZhihuPanes.SinglePane -> {
                        putIfAbsent(
                            RenderedNavLayer(
                                entry = underneathProjection.top,
                                slot = PaneRenderSlot.Full,
                                zIndex = 0f,
                                isActive = false,
                                role = LayerRole.UnderneathDrag,
                            ),
                        )
                    }
                    is ProjectedZhihuPanes.DualPane -> {
                        putIfAbsent(
                            RenderedNavLayer(
                                entry = underneathProjection.left,
                                slot = PaneRenderSlot.Left,
                                zIndex = 0f,
                                isActive = false,
                                role = LayerRole.UnderneathDrag,
                            ),
                        )
                        underneathProjection.right?.let { rightEntry ->
                            putIfAbsent(
                                RenderedNavLayer(
                                    entry = rightEntry,
                                    slot = PaneRenderSlot.Right,
                                    zIndex = 0f,
                                    isActive = false,
                                    role = LayerRole.UnderneathDrag,
                                ),
                            )
                        }
                    }
                }
            }
            is ProjectedZhihuPanes.DualPane -> {
                val revealed = projected.backRevealedEntry
                val targetSlot = when (projected.backTargetPane) {
                    PaneSlot.Left -> PaneRenderSlot.Left
                    PaneSlot.Right -> PaneRenderSlot.Right
                    null -> null
                }
                if (revealed != null && targetSlot != null) {
                    putIfAbsent(
                        RenderedNavLayer(
                            entry = revealed,
                            slot = targetSlot,
                            zIndex = 0f,
                            isActive = false,
                            role = LayerRole.UnderneathDrag,
                        ),
                    )
                }
            }
        }
    } else if (transition?.underneathEntry != null && transition.underneathSlot != null) {
        putIfAbsent(
            RenderedNavLayer(
                entry = transition.underneathEntry,
                slot = transition.underneathSlot,
                zIndex = 0f,
                isActive = false,
                role = LayerRole.UnderneathTransition,
            ),
        )
    }

    when (projected) {
        is ProjectedZhihuPanes.SinglePane -> {
            val role = when {
                isDraggingBack -> LayerRole.PeelingDrag
                transition?.enteringEntryId == projected.top.id -> LayerRole.EnteringTransition
                else -> LayerRole.Steady
            }
            map[projected.top.id] = RenderedNavLayer(
                entry = projected.top,
                slot = PaneRenderSlot.Full,
                zIndex = if (role == LayerRole.PeelingDrag || role == LayerRole.EnteringTransition) 2f else 1f,
                isActive = true,
                role = role,
            )
        }
        is ProjectedZhihuPanes.DualPane -> {
            val leftRole = when {
                isDraggingBack && projected.backTargetPane == PaneSlot.Left -> LayerRole.PeelingDrag
                transition?.enteringEntryId == projected.left.id -> LayerRole.EnteringTransition
                else -> LayerRole.Steady
            }
            map[projected.left.id] = RenderedNavLayer(
                entry = projected.left,
                slot = PaneRenderSlot.Left,
                zIndex = if (leftRole == LayerRole.PeelingDrag || leftRole == LayerRole.EnteringTransition) 2f else 1f,
                isActive = true,
                role = leftRole,
            )
            projected.right?.let { rightEntry ->
                val rightRole = when {
                    isDraggingBack && projected.backTargetPane == PaneSlot.Right -> LayerRole.PeelingDrag
                    transition?.enteringEntryId == rightEntry.id -> LayerRole.EnteringTransition
                    else -> LayerRole.Steady
                }
                map[rightEntry.id] = RenderedNavLayer(
                    entry = rightEntry,
                    slot = PaneRenderSlot.Right,
                    zIndex = if (rightRole == LayerRole.PeelingDrag || rightRole == LayerRole.EnteringTransition) 2f else 1f,
                    isActive = true,
                    role = rightRole,
                )
            }
        }
    }

    if (!isDraggingBack && transition?.leavingEntry != null && transition.leavingSlot != null) {
        putIfAbsent(
            RenderedNavLayer(
                entry = transition.leavingEntry,
                slot = transition.leavingSlot,
                zIndex = 2f,
                isActive = false,
                role = LayerRole.LeavingTransition,
            ),
        )
    }

    return map.values.toList()
}

private fun GraphicsLayerScope.applyLayerMotion(
    layer: RenderedNavLayer,
    dragProgress: Float,
    swipeEdge: Int,
    transition: StackTransitionState?,
    transitionProgress: Float,
) {
    val p = transitionProgress.coerceIn(0f, 1f)
    when (layer.role) {
        LayerRole.Steady, LayerRole.UnderneathTransition -> Unit
        LayerRole.UnderneathDrag -> {
            val remaining = (1f - dragProgress).coerceIn(0f, 1f)
            val direction = if (swipeEdge == 1) 1f else -1f
            translationX = direction * size.width * 0.06f * remaining
            val scale = 0.97f + 0.03f * dragProgress.coerceIn(0f, 1f)
            scaleX = scale
            scaleY = scale
        }
        LayerRole.PeelingDrag -> {
            val d = dragProgress.coerceIn(0f, 1f)
            // 边缘方向感知：左边缘右滑向右偏移，右边缘左滑向左偏移（对齐 Android M3 预测性返回规范）。
            val direction = if (swipeEdge == 1) -1f else 1f
            translationX = direction * size.width * 0.14f * d
            val scale = 1f - 0.10f * d
            scaleX = scale
            scaleY = scale
            alpha = 1f - 0.08f * d
            shadowElevation = (16f * d).dp.toPx()
            clip = d > 0f
            shape = RoundedCornerShape((28f * d).dp)
        }
        LayerRole.EnteringTransition -> {
            applyEnterMotion(
                destination = layer.entry.destination,
                answerDirection = transition?.answerDirection ?: ArticleAnswerTransitionDirection.DEFAULT,
                progress = p,
            )
        }
        LayerRole.LeavingTransition -> {
            applyExitMotion(
                destination = layer.entry.destination,
                kind = transition?.kind ?: StackTransitionKind.Pop,
                answerDirection = transition?.answerDirection ?: ArticleAnswerTransitionDirection.DEFAULT,
                progress = p,
            )
        }
    }
}

private fun GraphicsLayerScope.applyEnterMotion(
    destination: NavDestination,
    answerDirection: ArticleAnswerTransitionDirection,
    progress: Float,
) {
    val remaining = 1f - progress
    when {
        answerDirection == ArticleAnswerTransitionDirection.VERTICAL_NEXT -> {
            translationY = size.height * remaining
            alpha = progress
        }
        answerDirection == ArticleAnswerTransitionDirection.VERTICAL_PREVIOUS -> {
            translationY = -size.height * remaining
            alpha = progress
        }
        answerDirection == ArticleAnswerTransitionDirection.HORIZONTAL_NEXT -> {
            translationX = size.width * remaining
            alpha = progress
        }
        answerDirection == ArticleAnswerTransitionDirection.HORIZONTAL_PREVIOUS -> {
            translationX = -size.width * remaining
            alpha = progress
        }
        destination is Search -> {
            alpha = progress
            translationY = (size.height / 16f) * remaining
            val scale = 0.985f + 0.015f * progress
            scaleX = scale
            scaleY = scale
        }
        else -> {
            translationX = size.width * remaining
        }
    }
}

private fun GraphicsLayerScope.applyExitMotion(
    destination: NavDestination,
    kind: StackTransitionKind,
    answerDirection: ArticleAnswerTransitionDirection,
    progress: Float,
) {
    when {
        kind == StackTransitionKind.Replace && answerDirection == ArticleAnswerTransitionDirection.VERTICAL_NEXT -> {
            translationY = -size.height * progress
            alpha = 1f - progress
        }
        kind == StackTransitionKind.Replace && answerDirection == ArticleAnswerTransitionDirection.VERTICAL_PREVIOUS -> {
            translationY = size.height * progress
            alpha = 1f - progress
        }
        kind == StackTransitionKind.Replace && answerDirection == ArticleAnswerTransitionDirection.HORIZONTAL_NEXT -> {
            translationX = -size.width * progress
            alpha = 1f - progress
        }
        kind == StackTransitionKind.Replace && answerDirection == ArticleAnswerTransitionDirection.HORIZONTAL_PREVIOUS -> {
            translationX = size.width * progress
            alpha = 1f - progress
        }
        kind == StackTransitionKind.Replace -> {
            alpha = 1f - progress
        }
        destination is Search -> {
            alpha = 1f - progress
            translationY = (size.height / 20f) * progress
            val scale = 1f - 0.015f * progress
            scaleX = scale
            scaleY = scale
        }
        else -> {
            translationX = size.width * progress
            alpha = 1f - progress
        }
    }
}

private fun syncEntryLifecycles(
    backStack: List<ZhihuNavEntry>,
    layers: List<RenderedNavLayer>,
    hostLifecycleState: Lifecycle.State,
) {
    val maxHost = hostLifecycleState.coerceAtLeast(Lifecycle.State.CREATED)
    val layerById = layers.associateBy { it.entry.id }
    backStack.forEach { entry ->
        val layer = layerById[entry.id]
        val desired = when {
            layer?.isActive == true -> Lifecycle.State.RESUMED
            layer != null -> Lifecycle.State.STARTED
            else -> Lifecycle.State.CREATED
        }
        entry.setLifecycleState(minOf(maxHost, desired))
    }
    layers.forEach { layer ->
        if (backStack.none { it.id == layer.entry.id }) {
            layer.entry.setLifecycleState(minOf(maxHost, Lifecycle.State.CREATED))
        }
    }
}
