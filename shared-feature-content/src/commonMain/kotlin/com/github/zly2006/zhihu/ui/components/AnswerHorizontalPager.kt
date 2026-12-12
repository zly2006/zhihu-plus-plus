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

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 左右 overscroll 切换回答容器。
 *
 * 主内容水平偏移，相邻回答的预览内容由调用方通过 [previousContent] / [nextContent] 提供，并从侧边露出。
 * 使用 tanh 阻尼、震动反馈、spring 回弹。
 */
@Composable
fun AnswerHorizontalOverscroll(
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onNavigatePrevious: () -> Unit,
    onNavigateNext: () -> Unit,
    previousContent: (@Composable () -> Unit)?,
    nextContent: (@Composable () -> Unit)?,
    answerSwitchSensitivity: Float = DEFAULT_ANSWER_SWITCH_SENSITIVITY,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val window = LocalWindowInfo.current
    val tokens = LocalAppSkinTokens.current

    val maxOverscrollPx = with(density) { MAX_HORIZONTAL_OVERSCROLL_DP.dp.toPx() }
    val triggerThresholdPx = with(density) {
        (HORIZONTAL_TRIGGER_THRESHOLD_DP / normalizedAnswerSwitchSensitivity(answerSwitchSensitivity)).dp.toPx()
    }

    val overscrollOffset = rememberAnswerOverscroll(maxOverscrollPx, triggerThresholdPx)
    val currentNavigatePrevious by rememberUpdatedState(onNavigatePrevious)
    val currentNavigateNext by rememberUpdatedState(onNavigateNext)
    var containerWidthPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("answer_horizontal_overscroll")
            .clipToBounds()
            .onSizeChanged { containerWidthPx = it.width.toFloat() }
            .pointerInput(canGoPrevious, canGoNext, overscrollOffset, window.isWindowFocused) {
                if (!window.isWindowFocused) return@pointerInput
                detectAnswerSwipe(
                    orientation = Orientation.Horizontal,
                    pass = PointerEventPass.Main,
                    onDrag = { delta -> overscrollOffset.dragBy(delta, canGoPrevious, canGoNext) },
                    onFinish = { released ->
                        val offset = overscrollOffset.finish(released && window.isWindowFocused)
                        if (offset > 0 && canGoPrevious) currentNavigatePrevious()
                        if (offset < 0 && canGoNext) currentNavigateNext()
                    },
                )
            },
    ) {
        // 左侧相邻回答（上一个），始终存活以避免预览重建闪动。
        if (previousContent != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clearAndSetSemantics { }
                    .offset {
                        IntOffset(
                            (overscrollOffset.value - containerWidthPx).roundToInt(),
                            0,
                        )
                    },
            ) {
                previousContent()
            }
        }

        // 右侧相邻回答（下一个），始终存活以避免预览重建闪动。
        if (nextContent != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clearAndSetSemantics { }
                    .offset {
                        IntOffset(
                            (overscrollOffset.value + containerWidthPx).roundToInt(),
                            0,
                        )
                    },
            ) {
                nextContent()
            }
        }

        // 主内容，跟随水平 overscroll 偏移。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(overscrollOffset.value.roundToInt(), 0) },
        ) {
            content()
        }

        val direction by remember(overscrollOffset) {
            derivedStateOf {
                when {
                    overscrollOffset.value > 0.5f -> AnswerPreviewDirection.Previous
                    overscrollOffset.value < -0.5f -> AnswerPreviewDirection.Next
                    else -> null
                }
            }
        }
        if (direction != null) {
            val previous = direction == AnswerPreviewDirection.Previous
            val readyToSwitch = overscrollOffset.isDragging && overscrollOffset.atThreshold
            val directionCaption = if (previous) ContentStrings.previousAnswer else ContentStrings.nextAnswer
            val gestureCaption = if (readyToSwitch) ContentStrings.releaseToSwitchAnswer else ContentStrings.swipeFurther
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + AppDimens.Space16)
                    .background(tokens.secondaryVariant, MaterialTheme.shapes.extraLarge)
                    .testTag("answer_horizontal_preview_caption")
                    .semantics(mergeDescendants = true) {
                        stateDescription = "$directionCaption，$gestureCaption"
                    }.padding(horizontal = AppDimens.Space16, vertical = AppDimens.Space12),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(
                    if (previous) Icons.AutoMirrored.Filled.ArrowBack else Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = tokens.onSecondaryVariant,
                    modifier = Modifier.size(AppDimens.IconSizeMedium),
                )
                Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space2)) {
                    Text(
                        text = directionCaption,
                        color = tokens.onSecondaryVariant,
                        style = tokens.footnote1,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(text = gestureCaption, color = tokens.onSecondaryVariant, style = tokens.footnote2)
                }
            }
            Box(
                modifier = Modifier
                    .align(if (previous) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(
                        top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + AppDimens.Space96,
                        bottom = AppDimens.Space96,
                        start = AppDimens.Space4,
                        end = AppDimens.Space4,
                    ).fillMaxHeight()
                    .width(AppDimens.Space4)
                    .testTag("answer_horizontal_edge_progress")
                    .semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            (abs(overscrollOffset.value) / triggerThresholdPx).coerceIn(0f, 1f),
                            0f..1f,
                        )
                    }.drawBehind {
                        val fraction = (abs(overscrollOffset.value) / triggerThresholdPx).coerceIn(0f, 1f)
                        val radius = CornerRadius(size.width / 2f)
                        drawRoundRect(tokens.outline.copy(alpha = 0.2f), cornerRadius = radius)
                        drawRoundRect(
                            color = tokens.primary,
                            size = Size(size.width, size.height * fraction),
                            cornerRadius = radius,
                        )
                    },
            )
        }
    }
}

private const val MAX_HORIZONTAL_OVERSCROLL_DP = 300f
private const val HORIZONTAL_TRIGGER_THRESHOLD_DP = 46f
