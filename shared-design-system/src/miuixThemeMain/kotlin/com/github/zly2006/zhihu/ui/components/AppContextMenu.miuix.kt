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

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.ListPopupContent
import top.yukonga.miuix.kmp.basic.ListPopupDefaults
import top.yukonga.miuix.kmp.basic.PopupLayoutPosition
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 原生菜单的测量、滚动和内容色在普通下拉与选区菜单间共用。 */
@Composable
internal fun MiuixMenuColumn(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onSurfaceContainer) {
        ProvideTextStyle(MiuixTheme.textStyles.body1) {
            ListPopupColumn {
                Column(modifier.padding(vertical = AppDimens.Space8), content = content)
            }
        }
    }
}

/** 独立 Popup 直接使用上游菜单容器，不用 Material Surface 仿制外观。 */
@Composable
internal fun MiuixMenuContent(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val fraction = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { fraction.animateTo(1f, ListPopupDefaults.FractionAnimationSpec) }
        alpha.animateTo(1f, ListPopupDefaults.AlphaEnterAnimationSpec)
    }
    ListPopupContent(
        popupContentSize = size,
        onPopupContentSizeChange = { size = it },
        fractionProgress = { fraction.value },
        alphaProgress = { alpha.value },
        popupLayoutPosition = PopupLayoutPosition(showBelow = false, showAbove = false, isRightAligned = false),
        localTransformOrigin = TransformOrigin.Center,
    ) {
        MiuixMenuColumn(modifier, content)
    }
}

/** 保留所在窗口、像素坐标和选区焦点；全屏 OverlayListPopup 会覆盖选区手柄的触摸区。 */
@Composable
internal fun MiuixContextMenu(
    popupPositionProvider: PopupPositionProvider,
    onDismissRequest: () -> Unit,
    properties: PopupProperties,
    content: @Composable () -> Unit,
) {
    Popup(
        popupPositionProvider = popupPositionProvider,
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        val focusManager = LocalFocusManager.current
        val inputModeManager = LocalInputModeManager.current
        val focusRequester = remember { FocusRequester() }
        Box(
            modifier = if (properties.focusable) {
                Modifier
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val direction = when (event.key) {
                            Key.DirectionDown, Key.NumPadDirectionDown -> FocusDirection.Next
                            Key.DirectionUp, Key.NumPadDirectionUp -> FocusDirection.Previous
                            else -> return@onPreviewKeyEvent false
                        }
                        inputModeManager.requestInputMode(InputMode.Keyboard)
                        focusManager.moveFocus(direction)
                        true
                    }.focusable()
            } else {
                Modifier
            },
        ) {
            content()
        }
        LaunchedEffect(properties.focusable) {
            if (properties.focusable) focusRequester.requestFocus()
        }
    }
}
