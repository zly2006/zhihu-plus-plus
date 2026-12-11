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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButtonColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.theme.LocalAppTheme
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.DropdownDefaults
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.ListPopupDefaults
import top.yukonga.miuix.kmp.basic.RefreshState
import top.yukonga.miuix.kmp.basic.TooltipAnchorPosition
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.glass.GlassDropdownPopup
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.glassPopupAnchorValue
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.SearchBoxClear
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.window.WindowDialog
import top.yukonga.miuix.kmp.window.WindowListPopup
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Checkbox as MiuixCheckbox
import top.yukonga.miuix.kmp.basic.FloatingActionButton as MiuixFloatingActionButton
import top.yukonga.miuix.kmp.basic.FloatingActionButtonDefaults as MiuixFabDefaults
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator as MiuixInfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixLinearProgressIndicator
import top.yukonga.miuix.kmp.basic.PopupPositionProvider as MiuixPopupPositionProvider
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults as MiuixProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.PullToRefresh as MiuixPullToRefresh
import top.yukonga.miuix.kmp.basic.RadioButton as MiuixRadioButton
import top.yukonga.miuix.kmp.basic.Slider as MiuixSlider
import top.yukonga.miuix.kmp.basic.Snackbar as MiuixSnackbar
import top.yukonga.miuix.kmp.basic.SnackbarData as MiuixSnackbarData
import top.yukonga.miuix.kmp.basic.SnackbarDuration as MiuixSnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarVisuals as MiuixSnackbarVisuals
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults as MiuixTextFieldDefaults
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState as rememberMiuixPullToRefreshState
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

internal actual object MiuixPrimitives {
    @Composable
    actual fun iconButton(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, colors: IconButtonColors, compact: Boolean, content: @Composable () -> Unit) {
        val buttonModifier = if (compact) modifier.minimumInteractiveComponentSize() else modifier
        /** 玻璃材质不能表达任意实色容器，显式配色及无 enabled API 的禁用态保留原生按钮。 */
        if (enabled && useMiuixHyperOS4Style() && colors == IconButtonDefaults.iconButtonColors()) {
            val glassModifier = if (compact) buttonModifier else modifier.sizeIn(minWidth = AppDimens.TouchTarget, minHeight = AppDimens.TouchTarget)
            GlassIconButton(
                onClick = onClick,
                modifier = glassModifier.semantics(mergeDescendants = true) { role = Role.Button },
                backdrop = miuixGlassBackdrop(),
                style = GlassDefaults.style(LocalAppTheme.current.isDarkTheme),
                size = if (compact) AppDimens.IconButtonMinSize else AppDimens.TouchTarget,
            ) {
                CompositionLocalProvider(LocalContentColor provides colors.contentColor, MiuixContentColor provides colors.contentColor) { content() }
            }
            return
        }
        MiuixIconButton(
            onClick,
            buttonModifier.semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
            },
            enabled,
            backgroundColor = if (enabled) colors.containerColor else colors.disabledContainerColor,
            minHeight = AppDimens.IconButtonMinSize,
            minWidth = AppDimens.IconButtonMinSize,
        ) {
            val foreground = if (enabled) colors.contentColor else colors.disabledContentColor
            CompositionLocalProvider(LocalContentColor provides foreground, MiuixContentColor provides foreground) { content() }
        }
    }

    @Composable
    actual fun searchClearButton(onClick: () -> Unit, modifier: Modifier, contentDescription: String) {
        MiuixIconButton(onClick = onClick, modifier = modifier) {
            AppIcon(
                imageVector = remember { MiuixIcons.Symbol.SearchBoxClear.toImageVector() },
                contentDescription = contentDescription,
                modifier = Modifier.size(AppDimens.IconSizeMedium),
                tint = MiuixTheme.colorScheme.onSurfaceContainerHighest,
            )
        }
    }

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

    @Composable
    actual fun floatingActionButton(onClick: () -> Unit, modifier: Modifier, shape: Shape?, containerColor: Color?, contentColor: Color?, shadowElevation: Dp?, content: @Composable () -> Unit) {
        val container = containerColor ?: MiuixTheme.colorScheme.primary
        val foreground = contentColor ?: if (containerColor == null) MiuixTheme.colorScheme.onPrimary else contentColorFor(container)
        MiuixFloatingActionButton(
            onClick = onClick,
            modifier = modifier,
            shape = shape ?: CircleShape,
            containerColor = container,
            shadowElevation = shadowElevation ?: MiuixFabDefaults.ShadowElevation,
        ) {
            CompositionLocalProvider(LocalContentColor provides foreground, MiuixContentColor provides foreground) { content() }
        }
    }

    @Composable
    actual fun filledTonalIconButton(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, colors: IconButtonColors, content: @Composable () -> Unit) {
        if (enabled && useMiuixHyperOS4Style() && colors == IconButtonDefaults.filledTonalIconButtonColors()) {
            GlassIconButton(
                onClick = onClick,
                modifier = modifier
                    .sizeIn(minWidth = AppDimens.TouchTarget, minHeight = AppDimens.TouchTarget)
                    .semantics(mergeDescendants = true) { role = Role.Button },
                backdrop = miuixGlassBackdrop(),
                style = GlassDefaults.style(LocalAppTheme.current.isDarkTheme),
                size = AppDimens.TouchTarget,
            ) {
                CompositionLocalProvider(LocalContentColor provides colors.contentColor, MiuixContentColor provides colors.contentColor) { content() }
            }
            return
        }
        MiuixIconButton(
            onClick,
            modifier.semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
            },
            enabled,
            backgroundColor = if (enabled) colors.containerColor else colors.disabledContainerColor,
            minHeight = AppDimens.IconButtonMinSize,
            minWidth = AppDimens.IconButtonMinSize,
        ) {
            CompositionLocalProvider(LocalContentColor provides if (enabled) colors.contentColor else colors.disabledContentColor) { content() }
        }
    }

    @Composable
    actual fun iconToggleButton(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier, enabled: Boolean, colors: IconToggleButtonColors, content: @Composable () -> Unit) {
        MiuixIconButton(
            { onCheckedChange(!checked) },
            modifier.semantics(mergeDescendants = true) {
                role = Role.Checkbox
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                if (!enabled) disabled()
            },
            enabled,
            backgroundColor = when {
                !enabled -> colors.disabledContainerColor
                checked -> colors.checkedContainerColor
                else -> colors.containerColor
            },
            minHeight = AppDimens.IconButtonMinSize,
            minWidth = AppDimens.IconButtonMinSize,
        ) {
            val foreground = when {
                !enabled -> colors.disabledContentColor
                checked -> colors.checkedContentColor
                else -> colors.contentColor
            }
            CompositionLocalProvider(LocalContentColor provides foreground, MiuixContentColor provides foreground) { content() }
        }
    }

    @Composable
    actual fun textButton(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, contentColor: Color) {
        MiuixTextButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = ButtonDefaults.textButtonColors(
                color = Color.Transparent,
                disabledColor = Color.Transparent,
                textColor = if (contentColor == Color.Unspecified) MiuixTheme.colorScheme.primary else contentColor,
            ),
        )
    }

    @Composable
    actual fun textButton(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, contentColor: Color, contentPadding: PaddingValues?, content: @Composable RowScope.() -> Unit) {
        MiuixButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            insideMargin = contentPadding ?: ButtonDefaults.InsideMargin,
            colors = ButtonDefaults.buttonColors(
                color = Color.Transparent,
                disabledColor = Color.Transparent,
                contentColor = if (contentColor == Color.Unspecified) MiuixTheme.colorScheme.primary else contentColor,
            ),
        ) {
            CompositionLocalProvider(LocalContentColor provides MiuixContentColor.current) { content() }
        }
    }

    @Composable
    actual fun button(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean) {
        /** 默认次级底色难以区分禁用态，主操作使用 primary。 */
        MiuixButton(onClick, modifier, enabled, colors = ButtonDefaults.buttonColorsPrimary()) { MiuixText(text) }
    }

    @Composable
    actual fun button(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, containerColor: Color?, contentColor: Color?, shape: Shape?, contentPadding: PaddingValues?, content: @Composable RowScope.() -> Unit) {
        val container = containerColor ?: MiuixTheme.colorScheme.primary
        val foreground = contentColor ?: if (containerColor == null) MiuixTheme.colorScheme.onPrimary else contentColorFor(container)
        /** 原生 Button 仅支持统一圆角，自定义 Shape 由外层裁切。 */
        MiuixButton(
            onClick = onClick,
            modifier = if (shape == null) modifier else modifier.clip(shape),
            enabled = enabled,
            cornerRadius = if (shape == null) ButtonDefaults.CornerRadius else 0.dp,
            insideMargin = contentPadding ?: ButtonDefaults.InsideMargin,
            colors = if (containerColor == null) {
                ButtonDefaults.buttonColorsPrimary(color = container, contentColor = foreground)
            } else {
                // 自定义底色表达的是状态（如已赞），临时禁用时保留底色，只淡化内容，不套用主按钮的禁用色。
                ButtonDefaults.buttonColors(
                    color = container,
                    disabledColor = container,
                    contentColor = foreground,
                    disabledContentColor = foreground.copy(alpha = foreground.alpha * 0.38f),
                )
            },
        ) {
            CompositionLocalProvider(LocalContentColor provides MiuixContentColor.current) { content() }
        }
    }

    @Composable
    actual fun outlinedButton(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean) {
        MiuixTextButton(text, onClick, modifier, enabled = enabled)
    }

    @Composable
    actual fun outlinedButton(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, containerColor: Color?, contentColor: Color?, shape: Shape?, content: @Composable RowScope.() -> Unit) {
        val container = containerColor ?: MiuixTheme.colorScheme.secondaryVariant
        val foreground = contentColor ?: if (containerColor == null) MiuixTheme.colorScheme.onSecondaryVariant else contentColorFor(container)
        MiuixButton(
            onClick = onClick,
            modifier = if (shape == null) modifier else modifier.clip(shape),
            enabled = enabled,
            cornerRadius = if (shape == null) ButtonDefaults.CornerRadius else 0.dp,
            colors = ButtonDefaults.buttonColors(color = container, contentColor = foreground),
        ) {
            CompositionLocalProvider(LocalContentColor provides MiuixContentColor.current) { content() }
        }
    }

    @Composable
    actual fun chip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier, enabled: Boolean) {
        chip({ MiuixText(label, style = LocalAppSkinTokens.current.footnote1) }, selected, onClick, modifier, enabled, null, null)
    }

    @Composable
    actual fun chip(label: @Composable () -> Unit, selected: Boolean, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, leadingIcon: (@Composable () -> Unit)?, trailingIcon: (@Composable () -> Unit)?) {
        MiuixButton(
            onClick = onClick,
            modifier = modifier.semantics { this.selected = selected },
            enabled = enabled,
            minWidth = AppDimens.ChipMinWidth,
            minHeight = AppDimens.ChipHeight,
            cornerRadius = AppDimens.CompactCornerRadius,
            insideMargin = PaddingValues(horizontal = AppDimens.ChipHorizontalPadding),
            colors = ButtonDefaults.buttonColors(
                color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.secondaryContainer,
                contentColor = if (selected) LocalAppSkinTokens.current.onPrimary else LocalAppSkinTokens.current.onSurface,
            ),
        ) {
            CompositionLocalProvider(LocalContentColor provides MiuixContentColor.current) {
                ProvideTextStyle(LocalAppSkinTokens.current.footnote1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        leadingIcon?.invoke()
                        label()
                        trailingIcon?.invoke()
                    }
                }
            }
        }
    }

    @Composable
    actual fun checkbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier, enabled: Boolean) {
        MiuixCheckbox(if (checked) ToggleableState.On else ToggleableState.Off, onClick = onCheckedChange?.let { { it(!checked) } }, modifier = modifier, enabled = enabled)
    }

    @Composable
    actual fun radioButton(selected: Boolean, onClick: () -> Unit, modifier: Modifier, enabled: Boolean) {
        MiuixRadioButton(
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
        )
    }

    @Composable
    actual fun slider(state: SliderState, onValueChange: (Float) -> Unit, modifier: Modifier, enabled: Boolean, onValueChangeFinished: (() -> Unit)?) {
        MiuixSlider(
            value = state.value,
            onValueChange = onValueChange,
            modifier = modifier.padding(horizontal = AppDimens.Space8).then(
                if (enabled) {
                    Modifier
                } else {
                    Modifier.clearAndSetSemantics {
                        disabled()
                        progressBarRangeInfo = ProgressBarRangeInfo(state.value, state.trackRange, state.steps)
                    }
                },
            ),
            enabled = enabled,
            valueRange = state.trackRange,
            steps = state.steps,
            onValueChangeFinished = onValueChangeFinished,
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
        /** 确认窗必须盖住当前 Sheet，不能投递到下层 Scaffold。 */
        WindowDialog(
            show = true,
            modifier = modifier,
            onDismissRequest = onDismissRequest,
        ) {
            RegisterOverlayBlur()
            WindowUserMessageLayer()
            AppModalContent(
                title = title?.let { value -> { MiuixText(value) } },
                text = summary?.let { value -> { MiuixText(value) } },
                confirmButton = {
                    MiuixTextButton(
                        confirmText,
                        onConfirm,
                        enabled = confirmEnabled,
                        colors = if (destructive) {
                            ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error)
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

    @Composable
    actual fun textField(
        state: TextFieldState,
        modifier: Modifier,
        placeholder: String,
        labelText: String,
        enabled: Boolean,
        readOnly: Boolean,
        lineLimits: TextFieldLineLimits,
        keyboardOptions: KeyboardOptions,
        onKeyboardAction: KeyboardActionHandler?,
        inputTransformation: InputTransformation?,
        outputTransformation: OutputTransformation?,
        miuixCornerRadius: Dp?,
        miuixInsideMargin: DpSize?,
        miuixFocusColor: Color?,
        leadingIcon: @Composable (() -> Unit)?,
        trailingIcon: @Composable (() -> Unit)?,
    ) {
        MiuixTextField(
            state = state,
            modifier = modifier,
            label = labelText.ifEmpty { placeholder },
            useLabelAsPlaceholder = labelText.isEmpty(),
            enabled = enabled,
            readOnly = readOnly,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = lineLimits,
            inputTransformation = inputTransformation,
            outputTransformation = outputTransformation,
            insideMargin = miuixInsideMargin ?: MiuixTextFieldDefaults.InsideMargin,
            cornerRadius = miuixCornerRadius ?: MiuixTextFieldDefaults.CornerRadius,
            // 提示文字沿用 Miuix 默认色，不与正文同色；禁用时再淡化。
            colors = MiuixTextFieldDefaults.textFieldColors(
                labelColor = if (enabled) MiuixTheme.colorScheme.onSecondaryContainer else MiuixTheme.colorScheme.disabledOnSurface,
                borderColor = miuixFocusColor ?: MiuixTheme.colorScheme.primary,
            ),
            leadingIcon = leadingIcon?.let { icon -> { Box(Modifier.padding(end = 8.dp)) { icon() } } },
            trailingIcon = trailingIcon,
        )
    }

    @Composable
    actual fun secureTextField(
        state: TextFieldState,
        labelText: String,
        modifier: Modifier,
        placeholder: String,
        enabled: Boolean,
        textObfuscationMode: TextObfuscationMode,
        trailingIcon: @Composable (() -> Unit)?,
    ) {
        val interaction = remember { MutableInteractionSource() }
        val focused by interaction.collectIsFocusedAsState()
        val radius = MiuixTextFieldDefaults.CornerRadius
        val margin = MiuixTextFieldDefaults.InsideMargin
        val colors = MiuixTextFieldDefaults.textFieldColors()
        val contentColor = if (enabled) MiuixTheme.colorScheme.onBackground else MiuixTheme.colorScheme.disabledOnSurface
        BasicSecureTextField(
            state = state,
            modifier = modifier,
            enabled = enabled,
            textObfuscationMode = textObfuscationMode,
            interactionSource = interaction,
            textStyle = MiuixTheme.textStyles.main.copy(color = contentColor),
            cursorBrush = SolidColor(colors.borderColor),
            decorator = { innerTextField ->
                Row(
                    modifier = Modifier
                        .squircleBackground(colors.backgroundColor, radius)
                        .squircleBorder(if (focused) 2.dp else 0.dp, colors.borderColor, radius)
                        .padding(horizontal = margin.width, vertical = margin.height),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                ) {
                    CompositionLocalProvider(LocalContentColor provides contentColor, MiuixContentColor provides contentColor) {
                        Column(Modifier.weight(1f)) {
                            MiuixText(labelText, color = colors.labelColor, style = MiuixTheme.textStyles.footnote1)
                            Box {
                                if (state.text.isEmpty() && placeholder.isNotEmpty()) {
                                    MiuixText(placeholder, color = colors.labelColor, style = MiuixTheme.textStyles.main)
                                }
                                innerTextField()
                            }
                        }
                        trailingIcon?.invoke()
                    }
                }
            },
        )
    }

    @Composable
    actual fun searchField(
        state: TextFieldState,
        modifier: Modifier,
        placeholder: String,
        keyboardOptions: KeyboardOptions,
        onKeyboardAction: KeyboardActionHandler?,
        inputTransformation: InputTransformation?,
        outputTransformation: OutputTransformation?,
        containerColor: Color,
        leadingIcon: @Composable (() -> Unit)?,
        trailingIcon: @Composable (() -> Unit)?,
    ) {
        val background = if (containerColor == Color.Unspecified) MiuixTheme.colorScheme.surfaceContainerHigh else containerColor
        MiuixTextField(
            state = state,
            /** 固定外层底色，避免输入框焦点动画改变搜索栏背景。 */
            modifier = modifier.squircleBackground(background, AppDimens.SearchBarHeightMiuix),
            label = placeholder,
            useLabelAsPlaceholder = true,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = inputTransformation,
            outputTransformation = outputTransformation,
            insideMargin = MiuixTextFieldDefaults.InsideMargin,
            cornerRadius = AppDimens.SearchBarHeightMiuix,
            textStyle = MiuixTheme.textStyles.main.copy(fontWeight = FontWeight.Normal),
            colors = MiuixTextFieldDefaults.textFieldColors(
                backgroundColor = Color.Transparent,
                labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                borderColor = Color.Transparent,
            ),
            cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
            leadingIcon = leadingIcon?.let { icon -> { Box(Modifier.padding(end = 8.dp)) { icon() } } },
            trailingIcon = trailingIcon,
        )
    }
}
