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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppChip
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppSegmentedControl
import com.github.zly2006.zhihu.ui.components.AppTextButton
import kotlin.math.roundToInt

private const val QUESTION_DETAIL_COLLAPSE_THRESHOLD = 100
private val QUESTION_DETAIL_COLLAPSED_MAX_HEIGHT: Dp = 180.dp
private val QUESTION_DETAIL_MASK_HEIGHT: Dp = 64.dp

@Composable
internal fun QuestionDescription(
    questionId: Long,
    questionContent: String,
    questionContentPlainText: String,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
) {
    if (questionContent.isEmpty()) return
    if (questionContentPlainText.length < QUESTION_DETAIL_COLLAPSE_THRESHOLD && !questionContent.contains("<img")) {
        Box(Modifier.fillMaxWidth().testTag(QUESTION_DETAIL_CONTENT_TAG)) {
            QuestionDetailContent(questionId = questionId, html = questionContent)
        }
        return
    }

    val collapsedViewportHeightPx = with(LocalDensity.current) { QUESTION_DETAIL_COLLAPSED_MAX_HEIGHT.roundToPx() }
    var fullViewportHeightPx by remember(questionId) { mutableIntStateOf(0) }
    var animationInitialized by remember(questionId) { mutableStateOf(false) }
    val animatedViewportHeightPx = remember(questionId) { Animatable(collapsedViewportHeightPx.toFloat()) }
    val animationSpec = remember { tween<Float>(durationMillis = 420, easing = FastOutSlowInEasing) }
    val collapsedTargetPx = minOf(collapsedViewportHeightPx, fullViewportHeightPx).toFloat()

    LaunchedEffect(questionId, isExpanded, fullViewportHeightPx, collapsedViewportHeightPx) {
        if (fullViewportHeightPx <= 0) return@LaunchedEffect
        val targetHeight = if (isExpanded) fullViewportHeightPx.toFloat() else collapsedTargetPx
        if (!animationInitialized) {
            animationInitialized = true
            animatedViewportHeightPx.snapTo(targetHeight)
        } else if (animatedViewportHeightPx.value != targetHeight) {
            animatedViewportHeightPx.animateTo(targetValue = targetHeight, animationSpec = animationSpec)
        }
    }

    val expandProgress = if (fullViewportHeightPx <= collapsedViewportHeightPx) {
        1f
    } else {
        ((animatedViewportHeightPx.value - collapsedTargetPx) / (fullViewportHeightPx - collapsedTargetPx)).coerceIn(0f, 1f)
    }
    QuestionDetailAnimatedViewport(
        questionId = questionId,
        questionContent = questionContent,
        viewportHeightPx = animatedViewportHeightPx.value.roundToInt(),
        isExpanded = isExpanded,
        overlayAlpha = 1f - expandProgress,
        onToggleExpanded = onToggleExpanded,
        onMeasuredFullHeight = { fullViewportHeightPx = it },
    )
}

@Composable
internal fun QuestionTopics(topics: List<DataHolder.Topic>, onTopicClick: (DataHolder.Topic) -> Unit) {
    if (topics.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
    ) {
        topics.forEach { topic ->
            AppChip(
                label = "# ${topic.name}",
                selected = false,
                onClick = { onTopicClick(topic) },
            )
        }
    }
}

@Composable
internal fun QuestionAnswerSort(answerCount: Int, currentSort: String, onSortChange: (String) -> Unit) {
    val skin = LocalAppSkinTokens.current
    val sortWidth = AppDimens.Space240 * LocalDensity.current.fontScale.coerceAtLeast(1f)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = ContentStrings.answerCount(answerCount),
            style = skin.title4,
            color = skin.onSurface,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(end = AppDimens.Space12).semantics { heading() },
        )
        AppSegmentedControl(
            options = listOf(ContentStrings.defaultSort, ContentStrings.latest),
            selectedIndex = if (currentSort == "updated") 1 else 0,
            onSelect = { onSortChange(if (it == 0) "default" else "updated") },
            modifier = Modifier.width(sortWidth).testTag(QUESTION_SORT_CONTROL_TAG),
            testTags = listOf(QUESTION_SORT_DEFAULT_TAG, QUESTION_SORT_UPDATED_TAG),
        )
    }
}

@Composable
private fun QuestionDetailAnimatedViewport(
    questionId: Long,
    questionContent: String,
    viewportHeightPx: Int,
    isExpanded: Boolean,
    overlayAlpha: Float,
    onToggleExpanded: () -> Unit,
    onMeasuredFullHeight: (Int) -> Unit,
) {
    val maskHeightPx = with(LocalDensity.current) { QUESTION_DETAIL_MASK_HEIGHT.roundToPx() }
    SubcomposeLayout(
        modifier =
            Modifier
                .fillMaxWidth()
                .clipToBounds()
                .testTag(if (isExpanded) QUESTION_DETAIL_CONTENT_TAG else QUESTION_DETAIL_PREVIEW_TAG),
    ) { constraints ->
        val looseConstraints =
            constraints.copy(
                minWidth = 0,
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            )
        val contentPlaceable =
            subcompose("content") {
                Layout(
                    content = { QuestionDetailContent(questionId = questionId, html = questionContent) },
                    modifier = Modifier.fillMaxWidth().clipToBounds(),
                ) { measurables, contentConstraints ->
                    val content = measurables.single().measure(
                        contentConstraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
                    )
                    if (content.height > 0) onMeasuredFullHeight(content.height)
                    val height = viewportHeightPx.coerceIn(0, content.height)
                    layout(width = content.width, height = height) {
                        content.place(0, 0)
                    }
                }
            }.single().measure(looseConstraints)
        val layoutHeight = contentPlaceable.height
        val buttonPlaceable =
            subcompose("button") {
                QuestionDetailToggleButton(
                    isExpanded = isExpanded,
                    onClick = onToggleExpanded,
                )
            }.single().measure(looseConstraints)
        val overlayPlaceable =
            subcompose("overlay") {
                QuestionDetailOverlayMask(
                    alpha = overlayAlpha,
                    modifier = Modifier.fillMaxWidth(),
                )
            }.single().measure(
                Constraints(
                    minWidth = constraints.maxWidth,
                    maxWidth = constraints.maxWidth,
                    minHeight = 0,
                    maxHeight = layoutHeight.coerceAtLeast(0),
                ),
            )
        layout(width = constraints.maxWidth, height = layoutHeight + buttonPlaceable.height) {
            contentPlaceable.place(0, 0)
            if (overlayAlpha > 0f) {
                overlayPlaceable.place(0, (layoutHeight - minOf(maskHeightPx, overlayPlaceable.height)).coerceAtLeast(0))
            }
            buttonPlaceable.placeRelative(constraints.maxWidth - buttonPlaceable.width, layoutHeight)
        }
    }
}

@Composable
private fun QuestionDetailOverlayMask(alpha: Float, modifier: Modifier = Modifier) {
    val surfaceColor = LocalAppSkinTokens.current.background
    Box(
        modifier =
            modifier
                .height(QUESTION_DETAIL_MASK_HEIGHT)
                .graphicsLayer { this.alpha = alpha }
                .blur(12.dp)
                .background(
                    brush =
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                surfaceColor.copy(alpha = 0.7f),
                                surfaceColor,
                            ),
                        ),
                ),
    )
}

@Composable
private fun QuestionDetailToggleButton(
    isExpanded: Boolean,
    onClick: () -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    AppTextButton(
        onClick = onClick,
        modifier = Modifier
            .heightIn(min = AppDimens.TouchTarget)
            .padding(end = AppDimens.Space4)
            .testTag(QUESTION_DETAIL_TOGGLE_TAG),
    ) {
        AppIcon(
            imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(AppDimens.IconSizeCompact),
        )
        Spacer(Modifier.width(AppDimens.Space4))
        Text(if (isExpanded) ContentStrings.collapseDetails else ContentStrings.expandDetails, style = skin.footnote1)
    }
}
