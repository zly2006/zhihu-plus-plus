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

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalWithHostDefaultOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.NavigationEventDispatcherOwnerHostDefaultKey
import androidx.navigationevent.compose.rememberNavigationEventState
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** 页面覆盖只卸载窗口；调用方的草稿和面板状态不被当作主动关闭清除。 */
@Composable
@ExperimentalMaterial3Api
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: AppBottomSheetState = rememberAppBottomSheetState(),
    containerColor: Color = Color.Unspecified,
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.modalWindowInsets },
    dismissOnBackPress: Boolean = true,
    showMiuixCloseButton: Boolean = false,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!LocalAppOverlayVisibility.current()) return
    RegisterOverlayBlur()
    val scope = rememberCoroutineScope()
    val onDismiss by rememberUpdatedState(onDismissRequest)
    var dismissed by remember(sheetState) { mutableStateOf(false) }
    var dismissJob by remember(sheetState) { mutableStateOf<Job?>(null) }
    DisposableEffect(sheetState) {
        val owner = sheetState.attach()
        onDispose { sheetState.detach(owner) }
    }

    fun dismissIfHidden() {
        if (!dismissed && !sheetState.isVisible) {
            dismissed = true
            onDismiss()
        }
    }

    fun hide() {
        if (dismissed || dismissJob?.isActive == true) return
        dismissJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (sheetState.hide()) dismissIfHidden()
        }
    }

    val panelModifier = modifier.then(LocalAppWindowModifier.current).then(
        if (title != null) Modifier.semantics { paneTitle = title } else Modifier,
    )
    val sheetContent: @Composable ColumnScope.() -> Unit = {
        AppWindowMenuScope {
            Column(Modifier.fillMaxWidth().onGloballyPositioned { sheetState.onContentPlaced() }) {
                WindowUserMessageLayer()
                content()
            }
        }
    }
    val allowDismiss = sheetState.canDismiss
    val material = sheetState.materialState
    if (material == null) {
        MiuixAppBottomSheet(
            show = sheetState.nativeShow,
            modifier = panelModifier,
            title = title,
            containerColor = containerColor,
            allowDismiss = allowDismiss,
            dismissOnBackPress = dismissOnBackPress,
            contentWindowInsets = contentWindowInsets(),
            showCloseButton = showMiuixCloseButton,
            onDismissRequest = ::hide,
            onDismissFinished = sheetState::onNativeDismissFinished,
            content = sheetContent,
        )
        return
    }

    val color = containerColor.takeOrElse { BottomSheetDefaults.ContainerColor }
    val parentWindow = LocalWindowBackOwner.current
    var handlesWindowBack by remember(sheetState) { mutableStateOf(false) }
    val backProgress = remember(sheetState) { Animatable(0f) }
    val properties = ModalBottomSheetProperties(shouldDismissOnBackPress = dismissOnBackPress && !handlesWindowBack)
    val sheet: @Composable () -> Unit = {
        ModalBottomSheet(
            onDismissRequest = ::dismissIfHidden,
            modifier = if (handlesWindowBack) {
                panelModifier.graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    val inset = AppDimens.Space24.toPx() * backProgress.value
                    scaleX = 1f - (2f * inset / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    scaleY = scaleX
                }
            } else {
                panelModifier
            },
            sheetState = material,
            sheetGesturesEnabled = allowDismiss,
            containerColor = color,
            contentColor = contentColorFor(color),
            contentWindowInsets = contentWindowInsets,
            properties = properties,
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = LocalAppSkinTokens.current.title4,
                    modifier = Modifier
                        .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space8)
                        .semantics { heading() },
                )
            }
            val window = LocalWindowBackOwner.current
            if (window != null && window !== parentWindow && window !== LocalNavigationEventDispatcherOwner.current) {
                // 独立窗口不能把返回交给页面。取消复位使用面板作用域，手势协程此时已取消。
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides window) {
                    val back = rememberNavigationEventState(NavigationEventInfo.None)
                    DisposableEffect(sheetState) {
                        handlesWindowBack = true
                        onDispose { handlesWindowBack = false }
                    }
                    LaunchedEffect(back, backProgress) {
                        snapshotFlow { (back.transitionState as? NavigationEventTransitionState.InProgress)?.latestEvent?.progress }
                            .filterNotNull()
                            .collect { backProgress.snapTo(it) }
                    }
                    NavigationBackHandler(
                        state = back,
                        isBackEnabled = dismissOnBackPress && allowDismiss,
                        onBackCancelled = { scope.launch { backProgress.animateTo(0f) } },
                        onBackCompleted = ::hide,
                    )
                    sheetContent()
                }
            } else {
                sheetContent()
            }
        }
    }
    LocalAppSheetWindow.current(::hide, properties, sheet)
}

@Composable
internal expect fun MiuixAppBottomSheet(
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
)

/** 直接取窗口提供的 owner，避免独立弹窗沿用页面分栏的返回分发器。 */
private val LocalWindowBackOwner = compositionLocalWithHostDefaultOf(NavigationEventDispatcherOwnerHostDefaultKey)
