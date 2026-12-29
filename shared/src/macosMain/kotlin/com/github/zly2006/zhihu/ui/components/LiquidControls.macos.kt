package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

// 备注：后续 macOS 和 iOS 会使用系统原生的 Liquid Glass 组件，而非这里的 Android 实现。
@Composable
internal actual fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    contentPadding: PaddingValues,
    floating: Boolean,
    content: @Composable RowScope.() -> Unit,
): Unit = error("Native 平台暂不支持 Liquid Glass 按钮渲染")

@Composable
internal actual fun LiquidSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier,
    enabled: Boolean,
): Unit = error("Native 平台暂不支持 Liquid Glass 开关渲染")

@Composable
internal actual fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChangeFinished: (() -> Unit)?,
): Unit = error("Native 平台暂不支持 Liquid Glass 滑杆渲染")

@Composable
internal actual fun LiquidNavigationBar(
    items: List<AppNavigationItem>,
): Unit = error("Native 平台暂不支持 Liquid Glass 底部导航栏渲染")

@Composable
internal actual fun LiquidGlassSurface(
    shape: Shape,
    modifier: Modifier,
    tint: Color,
    interactive: Boolean,
    floating: Boolean,
    contentAlignment: Alignment,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.background(tint, shape),
        contentAlignment = contentAlignment,
        content = content,
    )
}

@Composable
internal actual fun LiquidSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    ComposeSegmentedSelector(
        options = options,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        modifier = modifier,
    )
}

@Composable
internal actual fun LiquidDropdownPicker(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    ComposeDropdownSelector(
        options = options,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        modifier = modifier,
    )
}

@Composable
internal actual fun Modifier.liquidGlassSurface(
    shape: Shape,
    tint: Color,
    floating: Boolean,
): Modifier = background(tint, shape)
