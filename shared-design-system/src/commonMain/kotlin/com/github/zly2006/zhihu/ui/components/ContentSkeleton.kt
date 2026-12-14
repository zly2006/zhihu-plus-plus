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

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens

enum class SkeletonLayout { Comment, Feed, HotList, Paragraph }

@Composable
fun ContentSkeleton(
    layout: SkeletonLayout,
    modifier: Modifier = Modifier,
    description: String = WidgetsStrings.loading,
) {
    val transition = rememberInfiniteTransition(label = "skeletonPulse")
    val alpha by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.16f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    val fill = LocalAppSkinTokens.current.onSurface.copy(alpha = alpha)
    val strongFill = LocalAppSkinTokens.current.onSurface.copy(alpha = alpha + 0.04f)
    val inset = when (layout) {
        SkeletonLayout.Comment -> {
            AppDimens.PageHorizontalPadding
        }

        SkeletonLayout.Feed, SkeletonLayout.HotList -> {
            AppDimens.FeedCardContentHorizontalPadding +
                if (settingSkinIsMiuix()) AppDimens.FeedCardHorizontalPaddingMiuix else AppDimens.FeedCardHorizontalPaddingM3e
        }

        SkeletonLayout.Paragraph -> {
            0.dp
        }
    }
    Column(
        modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            }.padding(horizontal = inset, vertical = AppDimens.Space12),
        verticalArrangement = Arrangement.spacedBy(if (layout == SkeletonLayout.Paragraph) AppDimens.Space12 else AppDimens.Space24),
    ) {
        when (layout) {
            SkeletonLayout.Paragraph -> ParagraphSkeleton(fill, strongFill)
            SkeletonLayout.Feed -> FeedSkeleton(fill, strongFill)
            SkeletonLayout.HotList -> HotListSkeleton(fill, strongFill)
            SkeletonLayout.Comment -> CommentSkeleton(fill, strongFill)
        }
    }
}

@Composable
private fun ParagraphSkeleton(fill: Color, strongFill: Color) {
    SkeletonLine(strongFill, 0.88f, AppDimens.Space16)
    repeat(3) { line -> SkeletonLine(fill, if (line == 2) 0.64f else 1f) }
    Spacer(Modifier.fillMaxWidth().height(132.dp).background(fill, RoundedCornerShape(12.dp)))
    repeat(3) { line -> SkeletonLine(fill, if (line == 2) 0.52f else 0.96f) }
}

@Composable
private fun FeedSkeleton(fill: Color, strongFill: Color) {
    repeat(3) { row ->
        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space10)) {
            SkeletonLine(strongFill, if (row == 1) 0.68f else 0.84f, AppDimens.Space16)
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppDimens.Space8)) {
                    SkeletonLine(fill, 0.96f)
                    SkeletonLine(fill, if (row == 0) 0.72f else 0.6f)
                }
                if (row == 1) {
                    Spacer(Modifier.size(width = 88.dp, height = 56.dp).background(fill, RoundedCornerShape(10.dp)))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(20.dp).background(strongFill, CircleShape))
                SkeletonLine(fill, 0.24f, AppDimens.Space10)
                Spacer(Modifier.width(AppDimens.Space8))
                SkeletonLine(fill, 0.32f, AppDimens.Space10)
            }
        }
    }
}

@Composable
private fun HotListSkeleton(fill: Color, strongFill: Color) {
    repeat(5) { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12), verticalAlignment = Alignment.Top) {
            Spacer(Modifier.size(width = 20.dp, height = 20.dp).background(strongFill, RoundedCornerShape(6.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppDimens.Space8)) {
                SkeletonLine(strongFill, if (row % 2 == 0) 0.92f else 0.78f, AppDimens.Space16)
                SkeletonLine(fill, 0.36f, AppDimens.Space10)
            }
            if (row % 2 == 0) {
                Spacer(Modifier.size(width = 84.dp, height = 54.dp).background(fill, RoundedCornerShape(10.dp)))
            }
        }
    }
}

@Composable
private fun CommentSkeleton(fill: Color, strongFill: Color) {
    repeat(3) { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12), verticalAlignment = Alignment.Top) {
            Spacer(Modifier.size(AppDimens.AvatarSizeMedium).background(strongFill, CircleShape))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppDimens.Space8)) {
                SkeletonLine(strongFill, 0.3f, AppDimens.Space10)
                SkeletonLine(fill, 0.94f)
                SkeletonLine(fill, if (row == 1) 0.56f else 0.72f)
                if (row == 1) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(fill.copy(alpha = fill.alpha * 0.6f), RoundedCornerShape(10.dp))
                            .padding(AppDimens.Space10),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.Space6),
                    ) {
                        SkeletonLine(strongFill, 0.26f, AppDimens.Space10)
                        SkeletonLine(fill, 0.78f, AppDimens.Space10)
                    }
                }
            }
        }
    }
}

@Composable
private fun SkeletonLine(
    fill: Color,
    fraction: Float,
    height: Dp = AppDimens.Space12,
    shape: Shape = CircleShape,
) {
    Spacer(Modifier.fillMaxWidth(fraction).height(height).background(fill, shape))
}
