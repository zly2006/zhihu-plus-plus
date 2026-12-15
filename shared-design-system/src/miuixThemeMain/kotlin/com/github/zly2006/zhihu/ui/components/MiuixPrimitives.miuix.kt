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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.theme.LocalAppTheme
import com.github.zly2006.zhihu.theme.readableContainerContentColor
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.RefreshState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.window.WindowDialog
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator as MiuixInfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixLinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults as MiuixProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.PullToRefresh as MiuixPullToRefresh
import top.yukonga.miuix.kmp.basic.Snackbar as MiuixSnackbar
import top.yukonga.miuix.kmp.basic.SnackbarData as MiuixSnackbarData
import top.yukonga.miuix.kmp.basic.SnackbarDuration as MiuixSnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarVisuals as MiuixSnackbarVisuals
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState as rememberMiuixPullToRefreshState
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor

internal actual object MiuixPrimitives {
    @Composable
    actual fun snackbar(data: SnackbarData, modifier: Modifier) {
        val miuixData = remember(data) {
            object : MiuixSnackbarData {
                override val visuals = MiuixSnackbarVisuals(
                    message = data.visuals.message,
                    actionLabel = data.visuals.actionLabel,
                    withDismissAction = data.visuals.withDismissAction,
                    duration = MiuixSnackbarDuration.Indefinite,
                )

                override suspend fun dismiss() = data.dismiss()

                override suspend fun performAction() = data.performAction()
            }
        }
        val dismissLabel = WidgetsStrings.close
        MiuixSnackbar(
            data = miuixData,
            modifier = modifier
                .sizeIn(maxWidth = AppDimens.NoticeMaxWidth)
                .width(IntrinsicSize.Max)
                .padding(bottom = AppDimens.Space12)
                .semantics {
                    dismiss(dismissLabel) {
                        data.dismiss()
                        true
                    }
                },
        )
    }

    @Composable
    actual fun pullToRefresh(isRefreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier, contentPadding: PaddingValues, content: @Composable BoxScope.() -> Unit) {
        val state = rememberMiuixPullToRefreshState()
        CompositionLocalProvider(LocalPullToRefreshIndicatorVisible provides (state.refreshState != RefreshState.Idle)) {
            MiuixPullToRefresh(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = modifier,
                pullToRefreshState = state,
                contentPadding = contentPadding,
                refreshTexts = listOf(WidgetsStrings.refreshPull, WidgetsStrings.refreshRelease, WidgetsStrings.refreshing, WidgetsStrings.refreshComplete),
            ) {
                Box(Modifier.fillMaxSize()) { content() }
            }
        }
    }

    @Composable
    actual fun card(modifier: Modifier, onClick: (() -> Unit)?, shape: Shape?, containerColor: Color?, contentColor: Color?, content: @Composable ColumnScope.() -> Unit) {
        val container = containerColor ?: MiuixTheme.colorScheme.surfaceContainer
        val foreground = contentColor ?: if (containerColor == null) MiuixTheme.colorScheme.onSurfaceContainer else contentColorFor(container)
        val colors = CardDefaults.defaultColors(color = container, contentColor = foreground)
        val contentSlot: @Composable ColumnScope.() -> Unit = {
            CompositionLocalProvider(LocalContentColor provides MiuixContentColor.current) { content() }
        }

        /** 原生 Card 不支持任意 Shape，外层裁切保留该契约。 */
        val cardModifier = if (shape == null) modifier else modifier.clip(shape)
        val radius = if (shape == null) CardDefaults.CornerRadius else 0.dp
        if (onClick == null) {
            MiuixCard(modifier = cardModifier, cornerRadius = radius, colors = colors, content = contentSlot)
        } else {
            MiuixCard(modifier = cardModifier, cornerRadius = radius, colors = colors, onClick = onClick, pressFeedbackType = PressFeedbackType.Sink, content = contentSlot)
        }
    }

    @Composable
    actual fun spinner(modifier: Modifier, size: Dp?, color: Color?) {
        val indicatorModifier = modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
        val indicatorColor = color ?: LocalContentColor.current
        if (size == null) {
            MiuixInfiniteProgressIndicator(modifier = indicatorModifier, color = indicatorColor)
        } else {
            MiuixInfiniteProgressIndicator(modifier = indicatorModifier, size = size, color = indicatorColor)
        }
    }

    @Composable
    actual fun linearProgress(progress: Float?, modifier: Modifier, color: Color?, trackColor: Color?) {
        val scheme = MiuixTheme.colorScheme
        val foreground = if (LocalAppTheme.current.isDarkTheme) scheme.onPrimaryVariant else scheme.primary
        MiuixLinearProgressIndicator(
            modifier = modifier,
            progress = progress,
            colors = MiuixProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = color ?: foreground,
                backgroundColor = trackColor ?: scheme.secondaryContainer,
            ),
        )
    }

    @Composable
    actual fun dialog(
        onDismissRequest: () -> Unit,
        confirmText: String,
        onConfirm: () -> Unit,
        title: String?,
        modifier: Modifier,
        summary: String?,
        confirmEnabled: Boolean,
        dismissText: String?,
        dismissAction: () -> Unit,
        destructive: Boolean,
    ) {
        // 确认窗必须盖住当前 Sheet，不能投递到下层 Scaffold。
        WindowDialog(
            show = true,
            modifier = modifier,
            onDismissRequest = onDismissRequest,
        ) {
            RegisterOverlayBlur()
            WindowUserMessageLayer()
            AppModalContent(
                // AppModalContent 通过 Material 的局部值分配标题与正文样式，传给 Miuix 原生文本。
                title = title?.let { value -> { MiuixText(value, color = LocalContentColor.current, style = LocalTextStyle.current) } },
                text = summary?.let { value -> { MiuixText(value, color = LocalContentColor.current, style = LocalTextStyle.current) } },
                confirmButton = {
                    MiuixTextButton(
                        confirmText,
                        onConfirm,
                        enabled = confirmEnabled,
                        colors = if (destructive) {
                            val colors = MiuixTheme.colorScheme
                            ButtonDefaults.textButtonColors(
                                color = colors.errorContainer,
                                textColor = readableContainerContentColor(colors.errorContainer, colors.onErrorContainer),
                            )
                        } else {
                            ButtonDefaults.textButtonColors()
                        },
                    )
                },
                dismissButton = dismissText?.let { value -> { MiuixTextButton(value, dismissAction) } },
            )
        }
    }

    @Composable
    actual fun alertDialog(
        onDismissRequest: () -> Unit,
        modifier: Modifier,
        title: (@Composable () -> Unit)?,
        text: (@Composable () -> Unit)?,
        confirmButton: @Composable () -> Unit,
        dismissButton: (@Composable () -> Unit)?,
    ) {
        WindowDialog(show = true, modifier = modifier, onDismissRequest = onDismissRequest) {
            RegisterOverlayBlur()
            WindowUserMessageLayer()
            AppModalContent(title, text, confirmButton, dismissButton)
        }
    }
}
