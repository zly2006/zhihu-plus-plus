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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import top.yukonga.miuix.kmp.layout.BottomSheetDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet

@Composable
internal actual fun MiuixAppBottomSheet(
    show: Boolean,
    modifier: Modifier,
    title: String?,
    containerColor: Color,
    allowDismiss: Boolean,
    dismissOnBackPress: Boolean,
    contentWindowInsets: WindowInsets,
    showCloseButton: Boolean,
    onDismissRequest: () -> Unit,
    onDismissFinished: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val maxHeight = LocalWindowInfo.current.containerDpSize.height - topInset - AppDimens.Space8
    // 上方空隙在面板外，原生把手、内容内距和拖拽不变。
    WindowBottomSheet(
        show = show,
        modifier = if (maxHeight > 0.dp) Modifier.heightIn(max = maxHeight).then(modifier) else modifier,
        title = title,
        backgroundColor = containerColor.takeOrElse { BottomSheetDefaults.backgroundColor() },
        insideMargin = DpSize(0.dp, 0.dp),
        allowDismiss = allowDismiss,
        enableNestedScroll = allowDismiss,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
        endAction = if (showCloseButton) {
            {
                AppIconButton(
                    onClick = onDismissRequest,
                    enabled = allowDismiss,
                    modifier = Modifier.padding(end = AppDimens.PageHorizontalPadding).size(AppDimens.TouchTarget),
                ) { AppIcon(Icons.Default.Close, WidgetsStrings.close) }
            }
        } else {
            null
        },
    ) {
        if (!dismissOnBackPress || !allowDismiss) {
            // 子编辑器随后注册的处理器优先收表情/IME；其余禁用情形仍消费窗口返回。
            NavigationBackHandler(
                state = rememberNavigationEventState(NavigationEventInfo.None),
                isBackEnabled = show,
                onBackCompleted = { if (dismissOnBackPress && allowDismiss) onDismissRequest() },
            )
        }
        CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onSurface) {
            ProvideTextStyle(MiuixTheme.textStyles.main) {
                Column(
                    Modifier.fillMaxWidth().windowInsetsPadding(
                        contentWindowInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    ),
                    content = content,
                )
            }
        }
    }
}
