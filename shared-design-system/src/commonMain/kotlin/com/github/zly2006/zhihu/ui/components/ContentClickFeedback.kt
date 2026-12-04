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

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import kotlinx.coroutines.launch

/** 内容链接只在自己的轮廓内反馈；点击和取消仍由 Compose 处理。 */
@Composable
fun Modifier.contentClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    shape: Shape = RoundedCornerShape(AppDimens.SmallCornerRadius),
    onClick: () -> Unit,
): Modifier = clip(shape).clickable(
    interactionSource = null,
    indication = contentClickFeedback(shape),
    enabled = enabled,
    onClickLabel = onClickLabel,
    role = Role.Button,
    onClick = onClick,
)

@Composable
fun contentClickFeedback(shape: Shape = RectangleShape): IndicationNodeFactory {
    val skin = LocalAppSkinTokens.current
    return ContentClickFeedback(skin.onSurface, skin.primary, shape)
}

private data class ContentClickFeedback(
    val ink: Color,
    val focusColor: Color,
    val shape: Shape,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node(), DrawModifierNode {
        private var presses = 0
        private var hovered = false
        private var focused = false

        override fun onAttach() {
            coroutineScope.launch {
                interactionSource.interactions.collect { interaction ->
                    when (interaction) {
                        is PressInteraction.Press -> presses++
                        is PressInteraction.Release, is PressInteraction.Cancel -> presses = (presses - 1).coerceAtLeast(0)
                        is HoverInteraction.Enter -> hovered = true
                        is HoverInteraction.Exit -> hovered = false
                        is FocusInteraction.Focus -> focused = true
                        is FocusInteraction.Unfocus -> focused = false
                    }
                    invalidateDraw()
                }
            }
        }

        override fun onDetach() {
            presses = 0
            hovered = false
            focused = false
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (presses == 0 && !hovered && !focused) return
            val outline = shape.createOutline(size, layoutDirection, this)
            drawOutline(outline, ink.copy(alpha = if (presses > 0) 0.075f else 0.04f))
            if (focused) drawOutline(outline, focusColor, style = Stroke(width = 3.dp.toPx()))
        }
    }
}
