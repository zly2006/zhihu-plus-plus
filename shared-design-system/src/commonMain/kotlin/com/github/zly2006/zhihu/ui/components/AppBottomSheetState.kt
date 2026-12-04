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

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

private enum class NativeSheetPhase { Hidden, Visible, Closing }

/** 每个面板只使用当前皮肤的状态；关闭等待原生完成回调，覆盖页面不视为关闭。 */
@Stable
@OptIn(ExperimentalMaterial3Api::class)
class AppBottomSheetState internal constructor(
    internal val materialState: SheetState?,
    private val confirmDismiss: () -> Boolean,
) {
    private var nativePhase by mutableStateOf(NativeSheetPhase.Hidden)
    private var presentation by mutableStateOf<Any?>(null)
    private var contentPlaced by mutableStateOf(false)

    val isVisible: Boolean
        get() = materialState?.isVisible ?: (nativePhase != NativeSheetPhase.Hidden)

    /** 测量阶段读取可见内容高度；内容自适应的原生面板返回 null，不暴露皮肤内部状态。 */
    fun contentViewportHeight(fullHeight: Int): Int? {
        val material = materialState ?: return null
        val offset = runCatching { material.requireOffset() }.getOrDefault(fullHeight.toFloat())
        return fullHeight - offset.roundToInt()
    }

    internal val nativeShow: Boolean get() = nativePhase == NativeSheetPhase.Visible
    internal val canDismiss: Boolean get() = confirmDismiss()

    internal fun attach(): Any {
        check(presentation == null) { "Bottom sheet state is already attached" }
        return Any().also {
            presentation = it
            contentPlaced = false
            if (materialState == null) nativePhase = NativeSheetPhase.Visible
        }
    }

    internal fun detach(owner: Any) {
        if (presentation !== owner) return
        presentation = null
        contentPlaced = false
        if (nativePhase == NativeSheetPhase.Closing) nativePhase = NativeSheetPhase.Visible
    }

    internal fun onContentPlaced() {
        if (presentation != null) contentPlaced = true
    }

    internal fun onNativeDismissFinished() {
        if (presentation != null && nativePhase == NativeSheetPhase.Closing) {
            nativePhase = NativeSheetPhase.Hidden
            contentPlaced = false
        }
    }

    /** 返回 true 才能执行关闭后的导航；窗口被覆盖时取消，不把卸载当作成功。 */
    suspend fun hide(): Boolean {
        if (!canDismiss) return false
        val owner = presentation ?: return false
        val material = materialState
        if (material != null) {
            material.hide()
        } else if (nativePhase != NativeSheetPhase.Hidden) {
            nativePhase = NativeSheetPhase.Closing
            try {
                snapshotFlow { presentation !== owner || nativePhase != NativeSheetPhase.Closing }.first { it }
            } catch (error: CancellationException) {
                if (presentation === owner) nativePhase = NativeSheetPhase.Visible
                throw error
            }
        }
        if (presentation !== owner) throw CancellationException("Bottom sheet presentation was removed")
        return !isVisible
    }

    /** Material 等待展开；Miuix 依据内容已放置，不捏造库未提供的开场动画完成事件。 */
    suspend fun awaitReadyForInput() {
        snapshotFlow {
            presentation != null &&
                contentPlaced &&
                (materialState?.currentValue?.let { it == SheetValue.Expanded } ?: nativeShow)
        }.first { it }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberAppBottomSheetState(
    skipPartiallyExpanded: Boolean = false,
    confirmDismiss: () -> Boolean = { true },
): AppBottomSheetState {
    val confirm by rememberUpdatedState(confirmDismiss)
    if (settingSkinIsMiuix()) {
        return remember { AppBottomSheetState(null) { confirm() } }
    }
    val values = if (skipPartiallyExpanded) {
        setOf(SheetValue.Hidden, SheetValue.Expanded)
    } else {
        setOf(SheetValue.Hidden, SheetValue.PartiallyExpanded, SheetValue.Expanded)
    }
    val material = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = values,
        confirmValueChange = { it != SheetValue.Hidden || confirm() },
    )
    return remember(material) { AppBottomSheetState(material) { confirm() } }
}
