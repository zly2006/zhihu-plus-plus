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

import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import com.github.zly2006.zhihu.navigation.LayerRole
import com.github.zly2006.zhihu.navigation.LayerTransform
import com.github.zly2006.zhihu.navigation.LocalIsZhihuNavEntryActive
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.LocalZhihuNavController
import com.github.zly2006.zhihu.navigation.LocalZhihuNavEntry
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.NavMotionHost
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.navigation.PaneSlot
import com.github.zly2006.zhihu.navigation.RenderedNavLayer
import com.github.zly2006.zhihu.navigation.Search
import com.github.zly2006.zhihu.navigation.StackTransitionKind
import com.github.zly2006.zhihu.navigation.StackTransitionState
import com.github.zly2006.zhihu.navigation.TopLevelDestination
import com.github.zly2006.zhihu.navigation.ZhihuNavController
import com.github.zly2006.zhihu.navigation.ZhihuNavEntry
import com.github.zly2006.zhihu.navigation.defaultNavLayerTransform
import com.github.zly2006.zhihu.navigation.isAccountDetailDestination
import com.github.zly2006.zhihu.navigation.isDetailPaneDestination
import com.github.zly2006.zhihu.navigation.isListPaneDestination
import com.github.zly2006.zhihu.navigation.projectZhihuPanes
import com.github.zly2006.zhihu.viewmodel.sharedArticleAnswerSwitchState

/**
 * 知乎业务统一单栈导航宿主，底层复用 `:shared-navigation` 的 [NavMotionHost]。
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
    NavMotionHost(
        hostKey = navController,
        backStack = navController.currentBackStack,
        isLargeLandscape = isLargeLandscape,
        listPaneWidth = listPaneWidth,
        dividerWidth = LIST_DETAIL_DIVIDER_WIDTH,
        backgroundColor = MaterialTheme.colorScheme.background,
        projectPanes = ::projectZhihuPanes,
        onPopBack = navController::popBackStack,
        registerStackChangeListener = { listener -> navController.onBackStackChanged = listener },
        onHostAttachedChanged = { attached -> navController.hostAttached = attached },
        onReclaimDestroyedEntries = navController::reclaimDestroyedEntries,
        transitionExtraProvider = { sharedArticleAnswerSwitchState.answerTransitionDirection },
        computeTransform = { role, entry, widthPx, heightPx, dragProgress, swipeEdge, transition, transitionProgress ->
            computeLayerTransform(
                role = role,
                destination = entry.destination,
                widthPx = widthPx,
                heightPx = heightPx,
                dragProgress = dragProgress,
                swipeEdge = swipeEdge,
                transition = transition,
                transitionProgress = transitionProgress,
            )
        },
        activePaneTag = ::activePaneTag,
        emptyDetailContent = { EmptyDetailPane() },
        dividerContent = { isDualActive ->
            ListDetailDivider(
                onDrag = onDragDivider,
                onAdjustBy = onAdjustDividerBy,
                onDragStopped = onDragDividerStopped,
                modifier = Modifier
                    .offset(x = listPaneWidth - (LIST_DETAIL_DIVIDER_DRAG_WIDTH - LIST_DETAIL_DIVIDER_WIDTH) / 2)
                    .zIndex(if (isDualActive) 3f else 0.5f),
            )
        },
        modifier = modifier,
    ) { layer ->
        val entryNavigator = remember(
            navController,
            layer.entry.id,
            layer.entry.destination,
            layer.slot,
            isLargeLandscape,
            isAccountMainTab,
        ) {
            val isLeftInDual = isLargeLandscape && layer.slot == PaneSlot.Left
            Navigator(
                onNavigate = { destination ->
                    val replaceTail = isLeftInDual &&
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
                        replaceDetailTailFromEntryId = layer.entry.id.takeIf { replaceTail },
                    )
                },
                onNavigateBack = { navController.popBackStack() },
                onNavigateTopLevel = onNavigateTopLevel,
            )
        }

        CompositionLocalProvider(
            LocalZhihuNavController provides navController,
            LocalZhihuNavEntry provides layer.entry,
            LocalIsZhihuNavEntryActive provides layer.isActive,
            LocalNavigator provides entryNavigator,
        ) {
            content(layer.entry)
        }
    }
}

private fun activePaneTag(layer: RenderedNavLayer<ZhihuNavEntry>): String? = when {
    !layer.isActive -> null
    layer.slot == PaneSlot.Left -> "list_pane"
    layer.slot == PaneSlot.Right -> "detail_pane"
    layer.entry.destination.isListPaneDestination() -> "list_pane"
    else -> "detail_pane"
}

internal fun computeLayerTransform(
    role: LayerRole,
    destination: NavDestination,
    widthPx: Float,
    heightPx: Float,
    dragProgress: Float,
    swipeEdge: Int,
    transition: StackTransitionState<ZhihuNavEntry>?,
    transitionProgress: Float,
): LayerTransform {
    val p = transitionProgress.coerceIn(0f, 1f)
    val answerDir = (transition?.extra as? ArticleAnswerTransitionDirection) ?: ArticleAnswerTransitionDirection.DEFAULT
    return when (role) {
        LayerRole.EnteringTransition ->
            computeAnswerSlideTransform(answerDir, widthPx, heightPx, factor = 1f - p, alphaValue = p)
                ?: if (destination is Search) {
                    LayerTransform(
                        translationY = (heightPx / 16f) * (1f - p),
                        scale = 0.985f + 0.015f * p,
                        alpha = p,
                    )
                } else {
                    defaultNavLayerTransform(role, widthPx, dragProgress, swipeEdge, transition, p)
                }
        LayerRole.LeavingTransition -> {
            val isReplace = transition?.kind == StackTransitionKind.Replace
            when {
                transition?.predictiveCommitEdge != null ->
                    defaultNavLayerTransform(role, widthPx, dragProgress, swipeEdge, transition, p)
                isReplace ->
                    computeAnswerSlideTransform(answerDir, widthPx, heightPx, factor = -p, alphaValue = 1f - p)
                        ?: defaultNavLayerTransform(role, widthPx, dragProgress, swipeEdge, transition, p)
                destination is Search -> LayerTransform(
                    translationY = (heightPx / 20f) * p,
                    scale = 1f - 0.015f * p,
                    alpha = 1f - p,
                )
                else -> defaultNavLayerTransform(role, widthPx, dragProgress, swipeEdge, transition, p)
            }
        }
        else -> defaultNavLayerTransform(role, widthPx, dragProgress, swipeEdge, transition, p)
    }
}

private fun computeAnswerSlideTransform(
    direction: ArticleAnswerTransitionDirection,
    widthPx: Float,
    heightPx: Float,
    factor: Float,
    alphaValue: Float,
): LayerTransform? = when (direction) {
    ArticleAnswerTransitionDirection.VERTICAL_NEXT -> LayerTransform(translationY = heightPx * factor, alpha = alphaValue)
    ArticleAnswerTransitionDirection.VERTICAL_PREVIOUS -> LayerTransform(translationY = -heightPx * factor, alpha = alphaValue)
    ArticleAnswerTransitionDirection.HORIZONTAL_NEXT -> LayerTransform(translationX = widthPx * factor, alpha = alphaValue)
    ArticleAnswerTransitionDirection.HORIZONTAL_PREVIOUS -> LayerTransform(translationX = -widthPx * factor, alpha = alphaValue)
    ArticleAnswerTransitionDirection.DEFAULT -> null
}
