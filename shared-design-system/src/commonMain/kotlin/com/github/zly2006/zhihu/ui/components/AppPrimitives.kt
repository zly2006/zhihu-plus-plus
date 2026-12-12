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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults

/** 下拉刷新可见时，分页尾部不重复显示加载指示。 */
val LocalPullToRefreshIndicatorVisible = compositionLocalOf { false }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppRefreshGestureBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier,
    contentPadding: PaddingValues,
    refreshEnabled: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    if (settingSkinIsMiuix()) {
        // 原生指示器没有自己的顶部留白；此偏移不用于列表布局。
        val indicatorPadding = object : PaddingValues by contentPadding {
            override fun calculateTopPadding() = contentPadding.calculateTopPadding() + AppDimens.Space8
        }
        MiuixPrimitives.pullToRefresh(isRefreshing, onRefresh, modifier, indicatorPadding, content)
        return
    }
    val state = rememberPullToRefreshState()
    val haptic = LocalHapticFeedback.current
    Box(
        modifier
            .pullToRefresh(
                isRefreshing = isRefreshing,
                enabled = refreshEnabled,
                onRefresh = {
                    haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    onRefresh()
                },
                state = state,
            ).filterIndirectRefreshScroll(),
    ) {
        CompositionLocalProvider(LocalPullToRefreshIndicatorVisible provides (isRefreshing || state.distanceFraction > 0f)) {
            content()
        }
        PullToRefreshDefaults.LoadingIndicator(
            state = state,
            isRefreshing = isRefreshing,
            modifier = Modifier.align(Alignment.TopCenter).padding(contentPadding),
        )
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape? = null,
    containerColor: Color? = null,
    contentColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (settingSkinIsMiuix()) {
        MiuixPrimitives.card(modifier, onClick, shape, containerColor, contentColor, content)
        return
    }
    val container = containerColor ?: MaterialTheme.colorScheme.surfaceContainerLow
    val colors = CardDefaults.cardColors(containerColor = container, contentColor = contentColor ?: contentColorFor(container))
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = shape ?: CardDefaults.shape,
            colors = colors,
        ) {
            content()
        }
    } else {
        Card(
            modifier = modifier,
            shape = shape ?: CardDefaults.shape,
            colors = colors,
        ) {
            content()
        }
    }
}

/** size 为 null 时使用各皮肤默认尺寸。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppSpinner(
    modifier: Modifier = Modifier,
    size: Dp? = AppDimens.SpinnerSize,
    color: Color? = null,
) {
    if (settingSkinIsMiuix()) {
        MiuixPrimitives.spinner(modifier, size, color)
    } else {
        LoadingIndicator(modifier = modifier.size(size ?: AppDimens.SpinnerSize), color = color ?: LoadingIndicatorDefaults.indicatorColor)
    }
}

@Composable
fun AppLinearProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color? = null,
    trackColor: Color? = null,
) {
    if (settingSkinIsMiuix()) {
        MiuixPrimitives.linearProgress(progress, modifier, color, trackColor)
    } else if (color == null && trackColor == null) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = modifier,
        )
    } else {
        LinearProgressIndicator(
            progress = { progress },
            modifier = modifier,
            color = color ?: MaterialTheme.colorScheme.primary,
            trackColor = trackColor ?: MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
fun AppLinearProgressIndeterminate(
    modifier: Modifier = Modifier,
) {
    if (settingSkinIsMiuix()) {
        MiuixPrimitives.linearProgress(null, modifier, null, null)
    } else {
        LinearProgressIndicator(modifier = modifier)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    title: String? = null,
    modifier: Modifier = Modifier,
    summary: String? = null,
    confirmEnabled: Boolean = true,
    dismissText: String? = null,
    onDismiss: (() -> Unit)? = null,
    destructive: Boolean = false,
) {
    if (!LocalAppOverlayVisibility.current()) return
    if (!settingSkinIsMiuix()) {
        RegisterOverlayBlur()
    }
    val dismissAction = onDismiss ?: onDismissRequest
    if (settingSkinIsMiuix()) {
        MiuixPrimitives.dialog(
            onDismissRequest,
            confirmText,
            onConfirm,
            title,
            modifier,
            summary,
            confirmEnabled,
            dismissText,
            dismissAction,
            destructive,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        title = if (title == null) {
            null
        } else {
            @Composable { Text(title) }
        },
        text = if (summary == null) {
            null
        } else {
            @Composable { Text(summary, modifier = Modifier.verticalScroll(rememberScrollState())) }
        },
        confirmButton = {
            Box {
                TextButton(
                    onClick = onConfirm,
                    shapes = M3ButtonDefaults.shapes(),
                    enabled = confirmEnabled,
                    colors = if (destructive) {
                        M3ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    } else {
                        M3ButtonDefaults.textButtonColors()
                    },
                ) {
                    Text(confirmText)
                }
                WindowUserMessageLayer()
            }
        },
        dismissButton = if (dismissText == null) {
            null
        } else {
            @Composable {
                TextButton(onClick = dismissAction, shapes = M3ButtonDefaults.shapes()) {
                    Text(dismissText)
                }
            }
        },
    )
}

@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    if (!LocalAppOverlayVisibility.current()) return
    if (!settingSkinIsMiuix()) {
        RegisterOverlayBlur()
    }
    if (settingSkinIsMiuix()) {
        MiuixPrimitives.alertDialog(
            onDismissRequest,
            modifier,
            title,
            text,
            confirmButton,
            dismissButton,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        title = title,
        text = text?.let { body ->
            {
                Column(Modifier.verticalScroll(rememberScrollState())) { body() }
            }
        },
        confirmButton = {
            Box {
                confirmButton()
                WindowUserMessageLayer()
            }
        },
        dismissButton = dismissButton,
    )
}
