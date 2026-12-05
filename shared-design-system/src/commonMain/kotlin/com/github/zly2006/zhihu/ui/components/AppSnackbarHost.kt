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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay

const val WINDOW_USER_MESSAGE_HOST_TAG = "window_user_message_host"

private class WindowMessageVisuals(
    override val message: String,
    override val actionLabel: String?,
    override val withDismissAction: Boolean,
    val requestedDuration: SnackbarDuration,
) : SnackbarVisuals {
    override val duration = SnackbarDuration.Indefinite
}

class AppSnackbarHostState {
    private val snackbar = SnackbarHostState()
    internal val currentMessage get() = snackbar.currentSnackbarData
    internal val layers = mutableStateListOf<Any>()

    /** 同帧能移动时保留动画；跨窗口关闭可能重建呈现，超时不归此 Host 所有。 */
    internal val content = movableContentOf<Modifier> { modifier ->
        Box(modifier) {
            val hostModifier = Modifier.safeDrawingPadding().testTag(WINDOW_USER_MESSAGE_HOST_TAG)
            if (settingSkinIsMiuix()) {
                // Miuix 自带 live region，不放进也会播报的 Material Host。
                Box(hostModifier) {
                    currentMessage?.let { message ->
                        key(message) { MiuixPrimitives.snackbar(message, Modifier) }
                    }
                }
            } else {
                SnackbarHost(snackbar, hostModifier)
            }
        }
    }

    suspend fun showSnackbar(
        message: String,
        actionLabel: String? = null,
        withDismissAction: Boolean = false,
        duration: SnackbarDuration = if (actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Indefinite,
    ): SnackbarResult = snackbar.showSnackbar(WindowMessageVisuals(message, actionLabel, withDismissAction, duration))
}

private val LocalWindowUserMessageHost = staticCompositionLocalOf<AppSnackbarHostState?> { null }

/** 一个窗口只有一个消息队列和超时所有者；弹窗登记层只移动呈现。 */
@Composable
fun AppSnackbarHost(
    host: AppSnackbarHostState,
    modifier: Modifier = Modifier,
    snackbarModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val currentMessage = host.currentMessage
    val accessibilityManager = LocalAccessibilityManager.current
    /**
     * 弹窗移除在 apply 阶段才释放层，下一帧接收方无法保住 movable content 的 LaunchedEffect。
     * 因而 owner 独占计时，呈现 Host 使用 Indefinite；时长沿用 Material SnackbarHost 的 4/10 秒，
     * 并保留其 AccessibilityManager 推荐时长契约（图标、文本以及可选操作控件）。
     */
    LaunchedEffect(host, currentMessage) {
        if (currentMessage != null) {
            val originalTimeout = when ((currentMessage.visuals as WindowMessageVisuals).requestedDuration) {
                SnackbarDuration.Short -> 4_000L
                SnackbarDuration.Long -> 10_000L
                SnackbarDuration.Indefinite -> return@LaunchedEffect
            }
            val timeout = accessibilityManager?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = originalTimeout,
                containsIcons = true,
                containsText = true,
                containsControls = currentMessage.visuals.actionLabel != null || currentMessage.visuals.withDismissAction,
            ) ?: originalTimeout
            delay(timeout)
            currentMessage.dismiss()
        }
    }
    CompositionLocalProvider(LocalWindowUserMessageHost provides host) {
        Box(modifier.fillMaxSize()) {
            content()
            if (host.layers.isEmpty()) {
                host.content(Modifier.align(Alignment.BottomCenter).then(snackbarModifier))
            }
        }
    }
}

/** 在窗口内容中登记，而不是创建独立消息队列；窗外捕获的 sink 也会送到当前最上层。 */
@Composable
internal fun WindowUserMessageLayer() {
    val host = LocalWindowUserMessageHost.current ?: return
    val layer = remember(host) { Any() }
    DisposableEffect(host, layer) {
        host.layers.add(layer)
        onDispose { host.layers.remove(layer) }
    }
    if (host.layers.lastOrNull() !== layer) return
    val message = host.currentMessage
    val lastMessage = remember(host) { mutableStateOf<SnackbarData?>(null) }
    if (message != null && lastMessage.value !== message) SideEffect { lastMessage.value = message }
    /**
     * 每条消息新建 Popup：新窗口按实际内容尺寸定位后才显示。复用窗口时内容从空变大，
     * 会先在按零宽算出的旧位置（偏右）画出一帧。消息结束后保留最后一个窗口，让退场动画走完。
     */
    key(message ?: lastMessage.value ?: return) {
        Popup(
            popupPositionProvider = WindowMessagePositionProvider,
            properties = PopupProperties(focusable = false, dismissOnBackPress = false, dismissOnClickOutside = false),
        ) {
            host.content(Modifier)
        }
    }
}

private object WindowMessagePositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val bottom = windowSize.height - popupContentSize.height

        /** 底部贴边的确认框与 Snackbar 会争抢同一命中区域；有空间时避让整块弹窗内容。 */
        val y = if (bottom < anchorBounds.bottom && anchorBounds.top >= popupContentSize.height) {
            anchorBounds.top - popupContentSize.height
        } else {
            bottom
        }
        return IntOffset(x = (windowSize.width - popupContentSize.width) / 2, y = y)
    }
}
