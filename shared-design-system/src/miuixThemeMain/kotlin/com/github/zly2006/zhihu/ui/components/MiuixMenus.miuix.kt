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

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.github.zly2006.zhihu.theme.LocalAppTheme
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.DropdownDefaults
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.ListPopupDefaults
import top.yukonga.miuix.kmp.basic.TooltipAnchorPosition
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.glass.GlassDropdownPopup
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.glassPopupAnchorValue
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout
import top.yukonga.miuix.kmp.window.WindowListPopup
import top.yukonga.miuix.kmp.basic.PopupPositionProvider as MiuixPopupPositionProvider
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor

/** 复合动作保留内容插槽；弹窗尺寸、滚动与退出交给当前版本的原生控件。 */
@Composable
fun MiuixAnchoredMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset.Zero,
    renderInRootScaffold: Boolean = true,
    minWidth: Dp = ListPopupDefaults.MinWidth,
    maxHeight: Dp? = null,
    anchorBounds: Rect? = null,
    selection: Boolean = false,
    anchorContent: (@Composable (Modifier) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val os4 = useMiuixHyperOS4Style()
    val valueAnchor = if (os4 && anchorContent != null) rememberGlassPopupAnchor() else null
    anchorContent?.invoke(if (valueAnchor != null) Modifier.glassPopupAnchorValue(valueAnchor) else Modifier)
    if (!LocalAppOverlayVisibility.current()) return
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val dx = with(density) { offset.x.roundToPx() } * if (direction == LayoutDirection.Ltr) 1 else -1
    val dy = with(density) { offset.y.roundToPx() }
    val layer = LocalAppMenuLayer.current
    val inRoot = renderInRootScaffold && layer == AppMenuLayer.Root
    if (!os4) {
        val position = remember(anchorBounds, dx, dy) {
            val native = ListPopupDefaults.DropdownPositionProvider
            if (anchorBounds == null && dx == 0 && dy == 0) {
                native
            } else {
                object : MiuixPopupPositionProvider by native {
                    override fun calculatePosition(anchorBounds: IntRect, windowBounds: IntRect, layoutDirection: LayoutDirection, popupContentSize: IntSize, popupMargin: IntRect, alignment: MiuixPopupPositionProvider.Align): IntOffset =
                        native.calculatePosition((explicitAnchor ?: anchorBounds).translate(IntOffset(dx, dy)), windowBounds, layoutDirection, popupContentSize, popupMargin, alignment)

                    private val explicitAnchor = anchorBounds?.let { IntRect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
                }
            }
        }
        val rows: @Composable () -> Unit = {
            val rowModifier = modifier.menuKeyboardFocus(expanded, onDismissRequest)
            if (selection) ListPopupColumn { Column(rowModifier, content = content) } else MiuixMenuColumn(rowModifier, content)
        }
        // 原生显式 maxHeight 会覆盖窗口上限，文章动作面板在短窗口也不能越界。
        val height = maxHeight?.let {
            val padding = WindowInsets.safeDrawing.asPaddingValues()
            minOf(it, LocalWindowInfo.current.containerDpSize.height - padding.calculateTopPadding() - padding.calculateBottomPadding() - AppDimens.Space8 * 2)
        }
        if (layer == AppMenuLayer.SeparateWindow) {
            WindowListPopup(show = expanded, popupPositionProvider = position, alignment = MiuixPopupPositionProvider.Align.End, enableWindowDim = selection, onDismissRequest = onDismissRequest, minWidth = minWidth, maxHeight = height, content = rows)
        } else {
            OverlayListPopup(show = expanded, popupPositionProvider = position, alignment = MiuixPopupPositionProvider.Align.End, enableWindowDim = selection, onDismissRequest = onDismissRequest, minWidth = minWidth, maxHeight = height, renderInRootScaffold = inRoot, content = rows)
        }
        return
    }
    if (!expanded) return
    var measured by remember { mutableStateOf(Rect.Zero) }
    if (anchorBounds == null) {
        Spacer(Modifier.onGloballyPositioned { measured = it.parentLayoutCoordinates?.boundsInWindow() ?: Rect.Zero })
    }
    val anchor = (anchorBounds ?: measured).takeUnless { it.isEmpty }?.translate(dx.toFloat(), dy.toFloat()) ?: return
    val backdrop = miuixGlassBackdrop(popup = true)
    val visuals = GlassPopupDefaults.visuals(style = GlassDefaults.style(LocalAppTheme.current.isDarkTheme))
    // 原调用点消失时，PopupLayout 将 visible 置为 false，原生面板同时停止接受输入。
    val visible = remember { mutableStateOf(true) }
    val panel: @Composable () -> Unit = {
        var host by remember { mutableStateOf(Rect.Zero) }
        Box(Modifier.fillMaxSize().onGloballyPositioned { host = it.boundsInWindow() }) {
            if (host.isEmpty) return@Box
            // 设置菜单覆盖当前值；独立触发按钮留在菜单外。只限制面板，点击空白关闭仍覆盖整个宿主。
            val placement = with(density) {
                val below = host.bottom - anchor.bottom
                val above = anchor.top - host.top
                val oneRow = GlassPopupDefaults.ItemMinHeight + (GlassPopupDefaults.ContentPaddingVertical + GlassPopupDefaults.SafeMargin) * 2
                when {
                    valueAnchor != null || maxOf(above, below) < oneRow.toPx() -> Modifier
                    below >= above -> Modifier.padding(top = (anchor.bottom - host.top).coerceIn(0f, host.height).toDp())
                    else -> Modifier.padding(bottom = (host.bottom - anchor.top).coerceIn(0f, host.height).toDp())
                }
            }
            GlassDropdownPopup(
                show = visible.value,
                onDismissRequest = onDismissRequest,
                anchorBounds = anchor,
                anchor = valueAnchor,
                backdrop = backdrop,
                modifier = placement,
                sizing = GlassPopupSizing(minWidth = minWidth, maxHeight = maxHeight ?: GlassPopupDefaults.MaxHeight),
                visuals = visuals,
            ) {
                CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onSurfaceContainer) {
                    Column(modifier.menuKeyboardFocus(visible.value, onDismissRequest), content = content)
                }
            }
        }
    }
    if (layer == AppMenuLayer.SeparateWindow) {
        // 触屏展开不抢正在输入的焦点；键盘展开则把焦点留在菜单内。
        Popup(MenuWindowOrigin, onDismissRequest, PopupProperties(focusable = LocalInputModeManager.current.inputMode == InputMode.Keyboard), panel)
    } else {
        PopupLayout(
            visible = visible,
            enableWindowDim = false,
            enableBackHandler = false,
            enterTransition = EnterTransition.None,
            exitTransition = fadeOut(animationSpec = ListPopupDefaults.AlphaExitAnimationSpec),
            renderInRootScaffold = inRoot,
            content = panel,
        )
    }
}

private object MenuWindowOrigin : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset = IntOffset.Zero
}

@Composable
private fun Modifier.menuKeyboardFocus(active: Boolean, onDismissRequest: () -> Unit): Modifier {
    if (!active) return this
    val requester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val inputMode = LocalInputModeManager.current.inputMode
    LaunchedEffect(inputMode) { if (inputMode == InputMode.Keyboard) requester.requestFocus() }
    return focusRequester(requester)
        .onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (event.key) {
                Key.DirectionDown, Key.NumPadDirectionDown -> focus.moveFocus(FocusDirection.Next)
                Key.DirectionUp, Key.NumPadDirectionUp -> focus.moveFocus(FocusDirection.Previous)
                Key.Escape -> onDismissRequest()
                else -> return@onPreviewKeyEvent false
            }
            true
        }.focusProperties { onExit = { cancelFocusChange() } }
        .focusGroup()
}

internal actual object MiuixMenus {
    @Composable
    actual fun tooltip(label: String, above: Boolean, containerColor: Color, contentColor: Color, content: @Composable () -> Unit) {
        TooltipBox(
            text = label,
            positioning = if (above) TooltipAnchorPosition.Above else TooltipAnchorPosition.Below,
            containerColor = containerColor,
            contentColor = contentColor,
            content = content,
        )
    }

    @Composable
    actual fun dropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier, offset: DpOffset, renderInRootScaffold: Boolean, content: @Composable ColumnScope.() -> Unit) {
        MiuixAnchoredMenu(expanded, onDismissRequest, modifier, offset, renderInRootScaffold, content = content)
    }

    @Composable
    actual fun dropdownMenuContent(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
        MiuixMenuContent(modifier, content)
    }

    @Composable
    actual fun contextMenu(popupPositionProvider: PopupPositionProvider, onDismissRequest: () -> Unit, properties: PopupProperties, content: @Composable () -> Unit) {
        MiuixContextMenu(popupPositionProvider, onDismissRequest, properties, content)
    }

    @Composable
    actual fun dropdownMenuItem(text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier, leadingIcon: (@Composable () -> Unit)?, trailingIcon: (@Composable () -> Unit)?, enabled: Boolean) {
        val foreground = if (enabled) MiuixTheme.colorScheme.onSurfaceContainer else MiuixTheme.colorScheme.disabledOnSecondaryVariant
        CompositionLocalProvider(LocalContentColor provides foreground, MiuixContentColor provides foreground) {
            /** content slot 保留独立尾部动作，同时支持 ListPopupColumn 的 intrinsic 宽度测量。 */
            BasicComponent(
                modifier = modifier.semantics(mergeDescendants = true) { if (!enabled) disabled() },
                insideMargin = PaddingValues(
                    horizontal = DropdownDefaults.InsideHorizontalPadding,
                    vertical = DropdownDefaults.MiddleVerticalPadding,
                ),
                enabled = enabled,
                onClick = onClick,
                role = Role.Button,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DropdownDefaults.IconEndPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    leadingIcon?.invoke()
                    Box(Modifier.weight(1f)) { ProvideTextStyle(MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.Medium), content = text) }
                    trailingIcon?.invoke()
                }
            }
        }
    }

    @Composable
    actual fun glassDropdownMenuItem(text: String, onClick: () -> Unit, modifier: Modifier, icon: ImageVector?, enabled: Boolean, selected: Boolean, contentColor: Color) {
        GlassPopupItem(
            text = text,
            onClick = onClick,
            modifier = modifier,
            icon = icon?.let { appIconVector(it) },
            enabled = enabled,
            selected = selected,
            contentColor = if (contentColor == Color.Unspecified) MiuixTheme.colorScheme.onSurfaceContainer else contentColor,
        )
    }

    @Composable
    actual fun selectionDropdown(options: List<AppSelectionOption>, selectedIndex: Int, enabled: Boolean, expanded: Boolean, onDismissRequest: () -> Unit, onSelect: (Int) -> Unit, renderInRootScaffold: Boolean, modifier: Modifier, offset: DpOffset, anchorContent: (@Composable (Modifier) -> Unit)?) {
        val os4 = useMiuixHyperOS4Style()
        val interactive by rememberUpdatedState(enabled && expanded)
        val haptics = LocalHapticFeedback.current
        val select: (Int) -> Unit = { index ->
            if (interactive) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onSelect(index)
                onDismissRequest()
            }
        }
        MiuixAnchoredMenu(expanded && enabled, onDismissRequest, modifier.selectableGroup(), offset, renderInRootScaffold, selection = true, anchorContent = anchorContent) {
            options.forEachIndexed { index, option ->
                val tag = option.testTag?.let { Modifier.testTag(it) } ?: Modifier
                if (os4) {
                    GlassPopupItem(
                        text = option.label,
                        summary = option.summary,
                        selected = index == selectedIndex,
                        enabled = interactive,
                        modifier = tag.semantics { role = Role.RadioButton },
                        onClick = { select(index) },
                    )
                } else {
                    Box(tag) {
                        DropdownImpl(
                            item = DropdownItem(text = option.label, summary = option.summary),
                            optionSize = options.size,
                            isSelected = index == selectedIndex,
                            index = index,
                            enabled = interactive,
                            onSelectedIndexChange = select,
                        )
                    }
                }
            }
        }
    }
}
