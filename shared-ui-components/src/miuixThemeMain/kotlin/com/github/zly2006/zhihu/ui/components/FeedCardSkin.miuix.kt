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

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.utils.SinkFeedback
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor

@Composable
internal actual fun MiuixFeedCard(
    modifier: Modifier,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
    onClickLabel: String?,
    onLongClickLabel: String?,
    containerTint: Color,
    content: @Composable () -> Unit,
) {
    val colors = CardDefaults.defaultColors()
    val fill = containerTint.compositeOver(colors.color)
    val interaction = if (onClick != null || onLongClick != null) remember { MutableInteractionSource() } else null
    // 沿用原生 Card 的轮廓及下沉；子动作独立处理自己的反馈。
    val surface = if (interaction == null) {
        modifier.squircleSurface(fill, CardDefaults.CornerRadius)
    } else {
        modifier
            .indication(interaction, remember { SinkFeedback() })
            .squircleSurface(fill, CardDefaults.CornerRadius)
            .combinedClickable(
                interactionSource = interaction,
                indication = contentClickFeedback(),
                role = Role.Button,
                onClickLabel = onClickLabel,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = { onClick?.invoke() },
            )
    }
    CompositionLocalProvider(LocalFeedItemSurfaceColor provides fill, LocalContentColor provides colors.contentColor, MiuixContentColor provides colors.contentColor) {
        Column(
            surface.padding(
                start = AppDimens.FeedCardContentHorizontalPadding,
                top = AppDimens.FeedCardContentTopPadding,
                end = AppDimens.FeedCardContentHorizontalPadding,
                bottom = AppDimens.FeedCardContentBottomPadding,
            ),
        ) { content() }
    }
}
