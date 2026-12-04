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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens

/** 任意内容窗口和确认框共用活动消息层，焦点及关闭行为仍交给官方 Dialog。 */
@Composable
fun AppWindowDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        AppWindowMenuScope {
            Box(propagateMinConstraints = true) {
                content()
                WindowUserMessageLayer()
            }
        }
    }
}

/** 独立窗口不能沿用页面的根菜单宿主或跨窗口采样；子 Scaffold 可再登记自己的宿主。 */
@Composable
internal fun AppWindowMenuScope(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppMenuLayer provides AppMenuLayer.SeparateWindow) { AppTextContextMenuSkin(content) }
}

/** 无 Scaffold 时用窗口宿主接收焦点和返回事件。 */
@Composable
fun AppHostlessAlertDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    if (settingSkinIsMiuix()) {
        RegisterOverlayBlur()
        MiuixHostlessAlertDialog(onDismissRequest, modifier, title, text, confirmButton, dismissButton)
    } else {
        AppAlertDialog(onDismissRequest, modifier, title, text, confirmButton, dismissButton)
    }
}

@Composable
internal expect fun MiuixHostlessAlertDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier,
    title: (@Composable () -> Unit)?,
    text: (@Composable () -> Unit)?,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)?,
)

/** 优先测量操作区，避免长正文挤掉确认按钮。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppModalContent(
    title: (@Composable () -> Unit)?,
    text: (@Composable () -> Unit)?,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)?,
) = AppWindowMenuScope {
    val tokens = LocalAppSkinTokens.current
    Layout(
        content = {
            if (title != null) {
                Box(Modifier.fillMaxWidth().layoutId("title")) {
                    CompositionLocalProvider(LocalContentColor provides tokens.onSurface) {
                        ProvideTextStyle(tokens.title2, content = title)
                    }
                }
            }
            if (text != null) {
                Column(
                    Modifier.fillMaxWidth().layoutId("body").verticalScroll(rememberScrollState()),
                ) {
                    CompositionLocalProvider(LocalContentColor provides tokens.onSurface) {
                        ProvideTextStyle(tokens.main, content = text)
                    }
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth().layoutId("actions"),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.DialogActionSpacing, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(AppDimens.DialogActionSpacing),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                dismissButton?.invoke()
                confirmButton()
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val actions = measurables.first { it.layoutId == "actions" }.measure(loose)
        val titleMeasurable = measurables.firstOrNull { it.layoutId == "title" }
        val bodyMeasurable = measurables.firstOrNull { it.layoutId == "body" }
        val sectionGap = AppDimens.DialogSectionSpacing.roundToPx()
        val titleGap = if (titleMeasurable != null) sectionGap else 0
        val bodyGap = if (bodyMeasurable != null) sectionGap else 0
        val titlePlaceable = titleMeasurable?.measure(
            loose.copy(maxHeight = (constraints.maxHeight - actions.height - titleGap - bodyGap).coerceAtLeast(0)),
        )
        val body = bodyMeasurable?.measure(
            loose.copy(maxHeight = (constraints.maxHeight - actions.height - (titlePlaceable?.height ?: 0) - titleGap - bodyGap).coerceAtLeast(0)),
        )
        val height = (titlePlaceable?.height ?: 0) + (body?.height ?: 0) + actions.height + titleGap + bodyGap
        layout(constraints.maxWidth, constraints.constrainHeight(height)) {
            var y = 0
            titlePlaceable?.let {
                it.placeRelative(0, y)
                y += it.height + titleGap
            }
            body?.let {
                it.placeRelative(0, y)
                y += it.height + bodyGap
            }
            actions.placeRelative(0, y)
        }
    }
}
