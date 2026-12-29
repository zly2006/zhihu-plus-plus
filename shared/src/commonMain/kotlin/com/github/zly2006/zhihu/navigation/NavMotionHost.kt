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

package com.github.zly2006.zhihu.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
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
import com.github.zly2006.zhihu.platform.PlatformPredictiveBackHandler
import com.github.zly2006.zhihu.platform.platformName
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class StackTransitionKind { Push, Pop, Replace }

enum class LayerRole {
    Steady,
    UnderneathDrag,
    SettlingAfterDrag,
    PeelingDrag,
    UnderneathTransition,
    EnteringTransition,
    LeavingTransition,
}

data class PredictiveDragState(
    val peelingEntryId: String,
    val underneathEntryIds: Set<String>,
    val progress: Float,
    val swipeEdge: Int,
)

data class StackTransitionState<E : NavBackStackEntry<*>>(
    val id: Long,
    val kind: StackTransitionKind,
    val entering: Pair<String, PaneSlot>? = null,
    val leaving: Pair<E, PaneSlot>? = null,
    val underneath: Pair<E, PaneSlot>? = null,
    val settlingEntryIds: Set<String> = emptySet(),
    val extra: Any? = null,
    val predictiveStartProgress: Float = 0f,
    val predictiveCommitEdge: Int? = null,
    val progress: Animatable<Float, AnimationVector1D> = Animatable(0f),
)

data class RenderedNavLayer<E : NavBackStackEntry<*>>(
    val entry: E,
    val slot: PaneSlot,
    val zIndex: Float,
    val isActive: Boolean,
    val role: LayerRole,
)

data class LayerTransform(
    val translationX: Float = 0f,
    val translationY: Float = 0f,
    val scale: Float = 1f,
    val alpha: Float = 1f,
    val cornerRadiusDp: Float = 0f,
    val shadowElevationDp: Float = 0f,
)

/**
 * 通用单栈多栏导航运动状态机，统一托管预测性返回拖拽态与入/离场转场态，并在绘制阶段按 `entryId` 直接读取快照态。
 *
 * - 栈变化在组合外与返回栈更新处于同一 [Snapshot.withMutableSnapshot] 内同步通知，
 *   松手提交返回时 `activeDrag` 归零与 `activeTransition` 创建原子完成，避免绘制早于重组时闪回 `scale = 1.0f`；
 * - 退场动画结束 [finishTransition] 后、下帧重组卸载前，凡已不在 [currentStackIds] 中的条目一律保持 `alpha = 0f`，
 *   杜绝退场末帧闪现 0% 正常态；
 * - 组合层通过 `derivedStateOf { motion.activeDrag != null }` 仅在起止拖拽时重组，拖拽过程 0 次宿主重组。
 */
@Stable
class NavMotionState<E : NavBackStackEntry<*>>(
    initialStack: List<E>,
    initialIsLargeLandscape: Boolean,
    private val projectPanes: (List<E>, Boolean) -> ProjectedPanes<E>,
    private val transitionExtraProvider: () -> Any? = { null },
    private val computeTransform: (
        role: LayerRole,
        entry: E,
        widthPx: Float,
        heightPx: Float,
        dragProgress: Float,
        swipeEdge: Int,
        transition: StackTransitionState<E>?,
        transitionProgress: Float,
    ) -> LayerTransform = { role, _, widthPx, _, dragProgress, swipeEdge, transition, transitionProgress ->
        defaultNavLayerTransform(
            role = role,
            widthPx = widthPx,
            dragProgress = dragProgress,
            swipeEdge = swipeEdge,
            transition = transition,
            transitionProgress = transitionProgress,
        )
    },
) {
    private var currentStackIds: Set<String> = initialStack.mapTo(mutableSetOf()) { it.id }
    private var isLargeLandscape: Boolean = initialIsLargeLandscape
    private var nextId: Long = 0L
    private var latestSwipeEdge: Int = 0

    var activeDrag: PredictiveDragState? by mutableStateOf(null)
        private set

    var activeTransition: StackTransitionState<E>? by mutableStateOf(null)
        private set

    fun onSwipeEdge(edge: Int) {
        latestSwipeEdge = edge
    }

    fun updateLayoutMode(newIsLargeLandscape: Boolean) {
        if (isLargeLandscape != newIsLargeLandscape) {
            isLargeLandscape = newIsLargeLandscape
            activeDrag = null
            activeTransition = null
        }
    }

    fun onStackChanged(
        prevStack: List<E>,
        currStack: List<E>,
        isLargeLandscape: Boolean = this.isLargeLandscape,
    ) {
        this.isLargeLandscape = isLargeLandscape
        val drag = activeDrag
        val prevTopId = prevStack.lastOrNull()?.id
        val isPredictiveCommit = drag != null && prevTopId == drag.peelingEntryId && currStack.none { it.id == prevTopId }
        val transition = computeStackTransition(
            prevStack = prevStack,
            currStack = currStack,
            isLargeLandscape = isLargeLandscape,
            projectPanes = projectPanes,
            extra = transitionExtraProvider(),
            predictiveStartProgress = if (isPredictiveCommit) drag.progress else 0f,
            predictiveCommitEdge = if (isPredictiveCommit) drag.swipeEdge else null,
            nextId = ++nextId,
        )
        currentStackIds = currStack.mapTo(mutableSetOf()) { it.id }
        activeDrag = null
        activeTransition = transition
    }

    fun updatePredictiveDrag(
        backStack: List<E>,
        isLargeLandscape: Boolean = this.isLargeLandscape,
        progress: Float,
        swipeEdge: Int = latestSwipeEdge,
    ) {
        this.isLargeLandscape = isLargeLandscape
        val clamped = progress.coerceIn(0f, 1f)
        if (clamped <= 0f || backStack.size <= 1) {
            activeDrag = null
            return
        }
        val projected = projectPanes(backStack, isLargeLandscape)
        val underneath = projectPanes(backStack.dropLast(1), isLargeLandscape)
        activeTransition = null
        activeDrag = PredictiveDragState(
            peelingEntryId = backStack.last().id,
            underneathEntryIds = underneathDragEntryIds(projected, underneath),
            progress = clamped,
            swipeEdge = swipeEdge,
        )
    }

    fun clearDrag() {
        activeDrag = null
    }

    fun finishTransition(transitionId: Long) {
        if (activeTransition?.id == transitionId) {
            activeTransition = null
        }
    }

    fun computeTransformForEntry(
        entry: E,
        widthPx: Float,
        heightPx: Float,
    ): LayerTransform {
        val entryId = entry.id
        val drag = activeDrag
        if (drag != null) {
            val role = when {
                entryId == drag.peelingEntryId -> LayerRole.PeelingDrag
                entryId in drag.underneathEntryIds -> LayerRole.UnderneathDrag
                entryId !in currentStackIds -> return LayerTransform(alpha = 0f)
                else -> return LayerTransform()
            }
            return computeTransform(
                role,
                entry,
                widthPx,
                heightPx,
                drag.progress,
                drag.swipeEdge,
                null,
                1f,
            )
        }
        val transition = activeTransition
        if (transition != null) {
            val role = when {
                transition.leaving?.first?.id == entryId -> LayerRole.LeavingTransition
                transition.entering?.first == entryId -> LayerRole.EnteringTransition
                transition.predictiveCommitEdge != null && entryId in transition.settlingEntryIds ->
                    LayerRole.SettlingAfterDrag
                entryId !in currentStackIds -> return LayerTransform(alpha = 0f)
                else -> return LayerTransform()
            }
            return computeTransform(
                role,
                entry,
                widthPx,
                heightPx,
                0f,
                transition.predictiveCommitEdge ?: 0,
                transition,
                transition.progress.value,
            )
        }
        return if (entryId !in currentStackIds) LayerTransform(alpha = 0f) else LayerTransform()
    }

    fun computeScrimAlphaForEntry(entryId: String): Float {
        val drag = activeDrag
        if (drag != null && entryId in drag.underneathEntryIds) {
            return (1f - drag.progress).coerceIn(0f, 1f) * 0.14f
        }
        val transition = activeTransition ?: return 0f
        if (transition.predictiveCommitEdge != null && entryId in transition.settlingEntryIds) {
            val d0 = transition.predictiveStartProgress.coerceIn(0f, 1f)
            val progress = d0 + (1f - d0) * transition.progress.value.coerceIn(0f, 1f)
            return (1f - progress).coerceIn(0f, 1f) * 0.14f
        }
        return 0f
    }
}

/**
 * 零业务依赖的通用单栈多栏导航宿主。
 *
 * 所有可见页面都在同一扁平 [Box] 内按 `entry.id` 稳定挂载；窗口缩放只更新区域尺寸与坐标，不重建页面。
 * 静止态仅渲染活跃页（单栏 1 层、双栏 ≤2 层），拖拽或转场最多临时多挂紧贴下方的 1 层。
 */
@Composable
fun <E : NavBackStackEntry<*>> NavMotionHost(
    hostKey: Any,
    backStack: List<E>,
    isLargeLandscape: Boolean,
    listPaneWidth: Dp,
    dividerWidth: Dp = 0.dp,
    backgroundColor: Color,
    projectPanes: (List<E>, Boolean) -> ProjectedPanes<E>,
    onPopBack: () -> Boolean,
    registerStackChangeListener: (((List<E>, List<E>) -> Unit)?) -> Unit,
    onHostAttachedChanged: (Boolean) -> Unit = {},
    onReclaimDestroyedEntries: (Set<String>) -> List<String> = { emptyList() },
    transitionExtraProvider: () -> Any? = { null },
    computeTransform: (
        role: LayerRole,
        entry: E,
        widthPx: Float,
        heightPx: Float,
        dragProgress: Float,
        swipeEdge: Int,
        transition: StackTransitionState<E>?,
        transitionProgress: Float,
    ) -> LayerTransform = { role, _, widthPx, _, dragProgress, swipeEdge, transition, transitionProgress ->
        defaultNavLayerTransform(
            role = role,
            widthPx = widthPx,
            dragProgress = dragProgress,
            swipeEdge = swipeEdge,
            transition = transition,
            transitionProgress = transitionProgress,
        )
    },
    activePaneTag: (RenderedNavLayer<E>) -> String? = { null },
    emptyDetailContent: @Composable () -> Unit = {},
    dividerContent: @Composable (isDualActive: Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable (RenderedNavLayer<E>) -> Unit,
) {
    val saveableStateHolder = rememberSaveableStateHolder()
    val hostLifecycleState = LocalLifecycleOwner.current.lifecycle
        .currentStateAsState()
        .value
    val coroutineScope = rememberCoroutineScope()

    val currentBackStack by rememberUpdatedState(backStack)
    val currentIsLargeLandscape by rememberUpdatedState(isLargeLandscape)
    val currentOnPopBack by rememberUpdatedState(onPopBack)
    val currentProjectPanes by rememberUpdatedState(projectPanes)
    val currentTransitionExtraProvider by rememberUpdatedState(transitionExtraProvider)
    val currentComputeTransform by rememberUpdatedState(computeTransform)

    val motion = remember(hostKey) {
        NavMotionState(
            initialStack = backStack,
            initialIsLargeLandscape = isLargeLandscape,
            projectPanes = { stack, wide -> currentProjectPanes(stack, wide) },
            transitionExtraProvider = { currentTransitionExtraProvider() },
            computeTransform = { role, entry, w, h, d, edge, tr, tp ->
                currentComputeTransform(role, entry, w, h, d, edge, tr, tp)
            },
        )
    }

    DisposableEffect(hostKey, motion) {
        onHostAttachedChanged(true)
        registerStackChangeListener { prev, curr ->
            motion.onStackChanged(prev, curr, currentIsLargeLandscape)
        }
        onDispose {
            registerStackChangeListener(null)
            onHostAttachedChanged(false)
            onReclaimDestroyedEntries(emptySet()).forEach(saveableStateHolder::removeState)
        }
    }

    LaunchedEffect(isLargeLandscape) {
        motion.updateLayoutMode(isLargeLandscape)
    }

    val projected = remember(backStack, isLargeLandscape) { projectPanes(backStack, isLargeLandscape) }
    val underneathProjection = remember(backStack, isLargeLandscape) {
        if (backStack.size > 1) projectPanes(backStack.dropLast(1), isLargeLandscape) else null
    }

    var cancelBackJob by remember(hostKey) { mutableStateOf<Job?>(null) }
    val isDraggingBack by remember(motion) { derivedStateOf { motion.activeDrag != null } }
    val activeTransition = motion.activeTransition

    LaunchedEffect(activeTransition?.id) {
        val transition = activeTransition ?: return@LaunchedEffect
        val isIos = platformName == "iOS"
        val durationMs = when {
            isIos && transition.predictiveCommitEdge != null -> 260
            isIos -> 340
            transition.predictiveCommitEdge != null -> 180
            transition.kind == StackTransitionKind.Pop -> 240
            else -> 280
        }
        val easing = if (isIos) CubicBezierEasing(0.32f, 0.72f, 0f, 1f) else FastOutSlowInEasing
        transition.progress.animateTo(1f, tween(durationMillis = durationMs, easing = easing))
        motion.finishTransition(transition.id)
    }

    PlatformPredictiveBackHandler(
        enabled = backStack.size > 1,
        onSwipeEdge = motion::onSwipeEdge,
        onProgress = { progress ->
            cancelBackJob?.cancel()
            Snapshot.withMutableSnapshot {
                motion.updatePredictiveDrag(
                    backStack = currentBackStack,
                    isLargeLandscape = currentIsLargeLandscape,
                    progress = progress,
                )
            }
        },
        onCancel = {
            cancelBackJob?.cancel()
            val drag = motion.activeDrag ?: return@PlatformPredictiveBackHandler
            cancelBackJob = coroutineScope.launch {
                Animatable(drag.progress).animateTo(0f, tween(180, easing = FastOutSlowInEasing)) {
                    motion.updatePredictiveDrag(
                        backStack = currentBackStack,
                        isLargeLandscape = currentIsLargeLandscape,
                        progress = value,
                        swipeEdge = drag.swipeEdge,
                    )
                }
            }
        },
        onBack = {
            cancelBackJob?.cancel()
            if (!currentOnPopBack()) {
                motion.clearDrag()
            }
        },
    )

    val layers = remember(projected, underneathProjection, isDraggingBack, activeTransition) {
        buildRenderedLayers(projected, underneathProjection, isDraggingBack, activeTransition)
    }

    SideEffect { syncEntryLifecycles(backStack, layers, hostLifecycleState) }
    LaunchedEffect(backStack, layers) {
        onReclaimDestroyedEntries(layers.mapTo(mutableSetOf()) { it.entry.id })
            .forEach(saveableStateHolder::removeState)
    }

    val showDualDivider = projected is ProjectedPanes.DualPane ||
        (isDraggingBack && underneathProjection is ProjectedPanes.DualPane)
    val showEmptyDetail = (
        projected is ProjectedPanes.DualPane &&
            (
                projected.right == null ||
                    (isDraggingBack && projected.backTargetPane == PaneSlot.Right && projected.backRevealedEntry == null) ||
                    (activeTransition?.entering?.second == PaneSlot.Right && activeTransition.underneath == null)
            )
    ) ||
        (isDraggingBack && underneathProjection is ProjectedPanes.DualPane && underneathProjection.right == null)

    Box(modifier = modifier.fillMaxSize()) {
        if (showEmptyDetail) {
            val activeEmpty = projected is ProjectedPanes.DualPane && projected.right == null
            Box(
                modifier = Modifier
                    .paneSlotModifier(PaneSlot.Right, listPaneWidth, dividerWidth)
                    .zIndex(if (activeEmpty) 0.5f else 0f)
                    .then(
                        if (activeEmpty) {
                            Modifier.testTag("detail_pane").paneSemantics("详情栏")
                        } else {
                            Modifier.clearAndSetSemantics {}
                        },
                    ),
            ) {
                emptyDetailContent()
            }
        }

        layers.forEach { layer ->
            key(layer.entry.id) {
                val entry = layer.entry
                Box(
                    modifier = Modifier
                        .paneSlotModifier(layer.slot, listPaneWidth, dividerWidth)
                        .clipToBounds()
                        .zIndex(layer.zIndex)
                        .graphicsLayer {
                            val transform = motion.computeTransformForEntry(
                                entry = entry,
                                widthPx = size.width,
                                heightPx = size.height,
                            )
                            translationX = transform.translationX
                            translationY = transform.translationY
                            scaleX = transform.scale
                            scaleY = transform.scale
                            alpha = transform.alpha
                            shadowElevation = transform.shadowElevationDp.dp.toPx()
                            clip = transform.cornerRadiusDp > 0f
                            if (transform.cornerRadiusDp > 0f) {
                                shape = RoundedCornerShape(transform.cornerRadiusDp.dp)
                            }
                        }.then(layerAccessibilityModifier(layer))
                        .then(activePaneTag(layer)?.let(Modifier::testTag) ?: Modifier)
                        .background(backgroundColor),
                ) {
                    saveableStateHolder.SaveableStateProvider(entry.id) {
                        CompositionLocalProvider(
                            LocalViewModelStoreOwner provides entry,
                            LocalLifecycleOwner provides entry,
                        ) {
                            content(layer)
                        }
                    }

                    if (layer.role == LayerRole.UnderneathDrag || layer.role == LayerRole.SettlingAfterDrag) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = motion.computeScrimAlphaForEntry(entry.id)
                                }.background(Color.Black),
                        )
                    }
                }
            }
        }

        if (showDualDivider) {
            dividerContent(projected is ProjectedPanes.DualPane)
        }
    }
}

private fun Modifier.paneSlotModifier(
    slot: PaneSlot,
    listPaneWidth: Dp,
    dividerWidth: Dp,
): Modifier = when (slot) {
    PaneSlot.Full -> fillMaxSize()
    PaneSlot.Left -> width(listPaneWidth).fillMaxHeight()
    PaneSlot.Right -> padding(start = listPaneWidth + dividerWidth).fillMaxSize()
}

private fun Modifier.paneSemantics(title: String): Modifier = semantics {
    isTraversalGroup = true
    paneTitle = title
}

private fun <E : NavBackStackEntry<*>> layerAccessibilityModifier(layer: RenderedNavLayer<E>): Modifier = when {
    !layer.isActive ->
        Modifier
            .clearAndSetSemantics {}
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
    layer.slot == PaneSlot.Left -> Modifier.paneSemantics("列表栏")
    layer.slot == PaneSlot.Right -> Modifier.paneSemantics("详情栏")
    else -> Modifier
}

private fun <E : NavBackStackEntry<*>> computeStackTransition(
    prevStack: List<E>,
    currStack: List<E>,
    isLargeLandscape: Boolean,
    projectPanes: (List<E>, Boolean) -> ProjectedPanes<E>,
    extra: Any?,
    predictiveStartProgress: Float,
    predictiveCommitEdge: Int?,
    nextId: Long,
): StackTransitionState<E>? {
    if (prevStack.isEmpty() || currStack.isEmpty()) return null
    val prevProj = projectPanes(prevStack, isLargeLandscape)
    val currProj = projectPanes(currStack, isLargeLandscape)
    val prevTop = prevStack.last()
    val currTop = currStack.last()
    val prevIds = prevStack.mapTo(mutableSetOf()) { it.id }
    val currIds = currStack.mapTo(mutableSetOf()) { it.id }

    return when {
        prevTop.id !in currIds && currTop.id in prevIds -> StackTransitionState(
            id = nextId,
            kind = StackTransitionKind.Pop,
            leaving = slotOf(prevTop.id, prevProj)?.let { prevTop to it },
            settlingEntryIds = if (predictiveCommitEdge != null) {
                underneathDragEntryIds(prevProj, currProj)
            } else {
                emptySet()
            },
            extra = extra,
            predictiveStartProgress = predictiveStartProgress,
            predictiveCommitEdge = predictiveCommitEdge,
        )
        currTop.id !in prevIds && prevTop.id in currIds -> {
            val enteringSlot = slotOf(currTop.id, currProj)
            val covered = entryAt(enteringSlot, prevProj)?.takeIf {
                it.id != currTop.id && currProj.activeEntries.none { active -> active.id == it.id }
            }
            StackTransitionState(
                id = nextId,
                kind = StackTransitionKind.Push,
                entering = enteringSlot?.let { currTop.id to it },
                underneath = if (covered != null && enteringSlot != null) covered to enteringSlot else null,
                extra = extra,
            )
        }
        currTop.id != prevTop.id -> StackTransitionState(
            id = nextId,
            kind = StackTransitionKind.Replace,
            entering = slotOf(currTop.id, currProj)?.let { currTop.id to it },
            leaving = prevTop.takeIf { it.id !in currIds }?.let { prev -> slotOf(prev.id, prevProj)?.let { prev to it } },
            extra = extra,
        )
        prevProj is ProjectedPanes.DualPane &&
            currProj is ProjectedPanes.DualPane &&
            prevProj.right?.id != currProj.right?.id -> StackTransitionState(
            id = nextId,
            kind = StackTransitionKind.Replace,
            entering = currProj.right?.let { it.id to PaneSlot.Right },
            leaving = prevProj.right?.takeIf { it.id !in currIds }?.let { it to PaneSlot.Right },
            extra = extra,
        )
        else -> null
    }
}

private fun <E : NavBackStackEntry<*>> slotOf(entryId: String, projected: ProjectedPanes<E>): PaneSlot? = when (projected) {
    is ProjectedPanes.SinglePane -> PaneSlot.Full.takeIf { projected.top.id == entryId }
    is ProjectedPanes.DualPane -> when (entryId) {
        projected.left.id -> PaneSlot.Left
        projected.right?.id -> PaneSlot.Right
        else -> null
    }
}

private fun <E : NavBackStackEntry<*>> entryAt(slot: PaneSlot?, projected: ProjectedPanes<E>): E? = when (slot) {
    PaneSlot.Full -> (projected as? ProjectedPanes.SinglePane)?.top
    PaneSlot.Left -> (projected as? ProjectedPanes.DualPane)?.left
    PaneSlot.Right -> (projected as? ProjectedPanes.DualPane)?.right
    null -> null
}

private fun <E : NavBackStackEntry<*>> underneathDragEntryIds(
    projected: ProjectedPanes<E>,
    underneathProjection: ProjectedPanes<E>?,
): Set<String> = when (projected) {
    is ProjectedPanes.SinglePane ->
        underneathProjection?.activeEntries?.mapTo(mutableSetOf()) { it.id }.orEmpty()
    is ProjectedPanes.DualPane ->
        listOfNotNull(projected.backRevealedEntry?.id).toSet()
}

fun <E : NavBackStackEntry<*>> buildRenderedLayers(
    projected: ProjectedPanes<E>,
    underneathProjection: ProjectedPanes<E>?,
    isDraggingBack: Boolean,
    transition: StackTransitionState<E>?,
): List<RenderedNavLayer<E>> {
    val map = LinkedHashMap<String, RenderedNavLayer<E>>()

    fun put(entry: E, slot: PaneSlot, role: LayerRole, active: Boolean, overwrite: Boolean = false) {
        if (!overwrite && entry.id in map) return
        val z = when (role) {
            LayerRole.UnderneathDrag, LayerRole.UnderneathTransition -> 0f
            LayerRole.Steady, LayerRole.SettlingAfterDrag -> 1f
            LayerRole.PeelingDrag, LayerRole.EnteringTransition, LayerRole.LeavingTransition -> 2f
        }
        map[entry.id] = RenderedNavLayer(entry, slot, z, active, role)
    }

    fun activeRole(entryId: String, slot: PaneSlot): LayerRole = when {
        isDraggingBack && (projected is ProjectedPanes.SinglePane || (projected as ProjectedPanes.DualPane).backTargetPane == slot) ->
            LayerRole.PeelingDrag
        transition?.entering?.first == entryId -> LayerRole.EnteringTransition
        transition?.predictiveCommitEdge != null && entryId in transition.settlingEntryIds ->
            LayerRole.SettlingAfterDrag
        else -> LayerRole.Steady
    }

    if (isDraggingBack && underneathProjection != null) {
        when (projected) {
            is ProjectedPanes.SinglePane -> when (underneathProjection) {
                is ProjectedPanes.SinglePane -> put(underneathProjection.top, PaneSlot.Full, LayerRole.UnderneathDrag, false)
                is ProjectedPanes.DualPane -> {
                    put(underneathProjection.left, PaneSlot.Left, LayerRole.UnderneathDrag, false)
                    underneathProjection.right?.let { put(it, PaneSlot.Right, LayerRole.UnderneathDrag, false) }
                }
            }
            is ProjectedPanes.DualPane -> {
                val revealed = projected.backRevealedEntry
                val targetSlot = projected.backTargetPane
                if (revealed != null && targetSlot != null) put(revealed, targetSlot, LayerRole.UnderneathDrag, false)
            }
        }
    } else {
        transition?.underneath?.let { (entry, slot) -> put(entry, slot, LayerRole.UnderneathTransition, false) }
    }

    when (projected) {
        is ProjectedPanes.SinglePane ->
            put(projected.top, PaneSlot.Full, activeRole(projected.top.id, PaneSlot.Full), active = true, overwrite = true)
        is ProjectedPanes.DualPane -> {
            put(projected.left, PaneSlot.Left, activeRole(projected.left.id, PaneSlot.Left), active = true, overwrite = true)
            projected.right?.let { put(it, PaneSlot.Right, activeRole(it.id, PaneSlot.Right), active = true, overwrite = true) }
        }
    }

    if (!isDraggingBack) {
        transition?.leaving?.let { (entry, slot) -> put(entry, slot, LayerRole.LeavingTransition, false) }
    }
    return map.values.toList()
}

fun <E : NavBackStackEntry<*>> defaultNavLayerTransform(
    role: LayerRole,
    widthPx: Float,
    dragProgress: Float,
    swipeEdge: Int,
    transition: StackTransitionState<E>?,
    transitionProgress: Float,
): LayerTransform {
    val p = transitionProgress.coerceIn(0f, 1f)
    val d = dragProgress.coerceIn(0f, 1f)
    if (platformName == "iOS") {
        return cupertinoNavLayerTransform(role, widthPx, d, transition, p)
    }
    return when (role) {
        LayerRole.Steady, LayerRole.UnderneathTransition -> LayerTransform()
        LayerRole.UnderneathDrag -> computeUnderneathDragTransform(d, swipeEdge, widthPx)
        LayerRole.SettlingAfterDrag -> {
            val d0 = transition?.predictiveStartProgress ?: 1f
            computeUnderneathDragTransform(d0 + (1f - d0) * p, transition?.predictiveCommitEdge ?: swipeEdge, widthPx)
        }
        LayerRole.PeelingDrag -> {
            val dir = if (swipeEdge == 1) -1f else 1f
            LayerTransform(
                translationX = dir * widthPx * 0.14f * d,
                scale = 1f - 0.10f * d,
                alpha = 1f - 0.08f * d,
                cornerRadiusDp = 28f * d,
                shadowElevationDp = 16f * d,
            )
        }
        LayerRole.EnteringTransition -> LayerTransform(translationX = widthPx * (1f - p))
        LayerRole.LeavingTransition -> {
            val isReplace = transition?.kind == StackTransitionKind.Replace
            val commitEdge = transition?.predictiveCommitEdge
            when {
                commitEdge != null -> {
                    val d0 = transition.predictiveStartProgress.coerceIn(0f, 1f)
                    val dir = if (commitEdge == 1) -1f else 1f
                    LayerTransform(
                        translationX = dir * widthPx * (0.14f * d0 + (0.60f - 0.14f * d0) * p),
                        scale = 1f - 0.10f * d0,
                        alpha = (1f - 0.08f * d0) * (1f - p),
                        cornerRadiusDp = 28f * d0,
                        shadowElevationDp = 16f * d0 * (1f - p),
                    )
                }
                isReplace -> LayerTransform(alpha = 1f - p)
                else -> LayerTransform(
                    translationX = widthPx * p,
                    alpha = 1f - p,
                )
            }
        }
    }
}

private fun <E : NavBackStackEntry<*>> cupertinoNavLayerTransform(
    role: LayerRole,
    widthPx: Float,
    d: Float,
    transition: StackTransitionState<E>?,
    p: Float,
): LayerTransform = when (role) {
    LayerRole.Steady -> LayerTransform()
    LayerRole.UnderneathTransition -> when (transition?.kind) {
        StackTransitionKind.Push -> LayerTransform(translationX = -widthPx * 0.30f * p)
        StackTransitionKind.Pop -> LayerTransform(translationX = -widthPx * 0.30f * (1f - p))
        else -> LayerTransform()
    }
    LayerRole.UnderneathDrag -> LayerTransform(translationX = -widthPx * 0.30f * (1f - d))
    LayerRole.SettlingAfterDrag -> {
        val d0 = transition?.predictiveStartProgress ?: 1f
        val progress = d0 + (1f - d0) * p
        LayerTransform(translationX = -widthPx * 0.30f * (1f - progress))
    }
    LayerRole.PeelingDrag -> LayerTransform(
        translationX = widthPx * d,
        shadowElevationDp = 12f * (1f - d),
    )
    LayerRole.EnteringTransition -> LayerTransform(
        translationX = widthPx * (1f - p),
        shadowElevationDp = 12f * (1f - p),
    )
    LayerRole.LeavingTransition -> {
        val isReplace = transition?.kind == StackTransitionKind.Replace
        val commitEdge = transition?.predictiveCommitEdge
        when {
            commitEdge != null -> {
                val d0 = transition.predictiveStartProgress.coerceIn(0f, 1f)
                LayerTransform(
                    translationX = widthPx * (d0 + (1f - d0) * p),
                    shadowElevationDp = 12f * (1f - p),
                )
            }
            isReplace -> LayerTransform(alpha = 1f - p)
            else -> LayerTransform(
                translationX = widthPx * p,
                shadowElevationDp = 12f * (1f - p),
            )
        }
    }
}

private fun computeUnderneathDragTransform(
    progress: Float,
    swipeEdge: Int,
    widthPx: Float,
): LayerTransform {
    val d = progress.coerceIn(0f, 1f)
    return LayerTransform(
        translationX = (if (swipeEdge == 1) 1f else -1f) * widthPx * 0.04f * (1f - d),
        scale = 1f,
    )
}

private fun <E : NavBackStackEntry<*>> syncEntryLifecycles(
    backStack: List<E>,
    layers: List<RenderedNavLayer<E>>,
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
