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

@file:OptIn(
    kotlinx.cinterop.BetaInteropApi::class,
    kotlinx.cinterop.ExperimentalForeignApi::class,
)

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.theme.ThemeManager
import platform.AppKit.NSControlStateValueOff
import platform.AppKit.NSControlStateValueOn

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
) {
    val resolvedContentColor = if (contentColor != Color.Unspecified) {
        contentColor
    } else {
        LocalContentColor.current
    }
    MacosLiquidGlassButtonHost(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minWidth = 36.dp, minHeight = 36.dp),
        enabled = enabled,
        shape = CircleShape,
        containerColor = containerColor,
        contentColor = resolvedContentColor,
        floating = floating,
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
internal actual fun LiquidSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier,
    enabled: Boolean,
) {
    if (!isMacosOverlayAvailable()) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled,
        )
        return
    }
    val target = remember { MacosSwitchTarget() }
    val nativeSwitch = remember { createNativeSwitch(target) }
    SideEffect {
        target.onCheckedChange = onCheckedChange
        nativeSwitch.enabled = enabled && onCheckedChange != null
        val targetState = if (checked) NSControlStateValueOn else NSControlStateValueOff
        if (nativeSwitch.state != targetState) {
            nativeSwitch.state = targetState
        }
    }
    MacosNativeOverlaySlot(
        view = nativeSwitch,
        modifier = modifier.size(width = 40.dp, height = 24.dp),
        floating = false,
    )
}

@Composable
internal actual fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChangeFinished: (() -> Unit)?,
) {
    if (!isMacosOverlayAvailable()) {
        Slider(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            enabled = enabled,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = onValueChangeFinished,
        )
        return
    }
    val target = remember { MacosSliderTarget() }
    val nativeSlider = remember { createNativeSlider(target) }
    SideEffect {
        target.onValueChange = onValueChange
        target.valueRange = valueRange
        target.steps = steps
        nativeSlider.enabled = enabled
        nativeSlider.minValue = valueRange.start.toDouble()
        nativeSlider.maxValue = valueRange.endInclusive.toDouble()
        val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive).toDouble()
        if (kotlin.math.abs(nativeSlider.doubleValue - clamped) > 1e-4) {
            nativeSlider.doubleValue = clamped
        }
    }
    MacosNativeOverlaySlot(
        view = nativeSlider,
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp),
        floating = false,
    )
}

@Composable
internal actual fun LiquidNavigationBar(
    items: List<AppNavigationItem>,
) {
    val isDark = ThemeManager.isDarkTheme()
    val containerBg = if (isDark) Color(0xCC242426) else Color(0xE0F7F7FA)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    Surface(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = CircleShape,
        color = containerBg,
        border = BorderStroke(0.5.dp, borderColor),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val pillColor = if (item.selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.24f else 0.14f)
                } else {
                    Color.Transparent
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(pillColor)
                        .semantics {
                            role = Role.Tab
                            selected = item.selected
                        }.clickable(onClick = item.onClick)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (item.selected) item.icon else item.unselectedIcon,
                        contentDescription = item.label,
                        tint = if (item.selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (item.selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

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
    val isDark = ThemeManager.isDarkTheme()
    val resolvedTint = when {
        tint != Color.Unspecified -> tint
        isDark -> Color(0xCC242426)
        else -> Color(0xE0FFFFFF)
    }
    val borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    Box(
        modifier = modifier
            .clip(shape)
            .background(resolvedTint, shape)
            .border(0.5.dp, borderColor, shape),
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
    if (!isMacosOverlayAvailable() || options.isEmpty()) {
        ComposeSegmentedSelector(
            options = options,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            modifier = modifier,
        )
        return
    }
    val target = remember { MacosSegmentedTarget() }
    val control = remember(options) { createNativeSegmentedControl(options, target) }
    SideEffect {
        target.onSelect = onSelect
        val safeIndex = selectedIndex.coerceIn(0, options.lastIndex).toLong()
        if (control.selectedSegment != safeIndex) {
            control.selectedSegment = safeIndex
        }
    }
    MacosNativeOverlaySlot(
        view = control,
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp),
        floating = false,
    )
}

@Composable
internal actual fun LiquidDropdownPicker(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    if (!isMacosOverlayAvailable() || options.isEmpty()) {
        ComposeDropdownSelector(
            options = options,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            modifier = modifier,
        )
        return
    }
    val target = remember { MacosPopUpTarget() }
    val popUp = remember(options) { createNativePopUpButton(options, target) }
    SideEffect {
        target.onSelect = onSelect
        val safeIndex = selectedIndex.coerceIn(0, options.lastIndex).toLong()
        if (popUp.indexOfSelectedItem != safeIndex) {
            popUp.selectItemAtIndex(safeIndex)
        }
    }
    MacosNativeOverlaySlot(
        view = popUp,
        modifier = modifier
            .defaultMinSize(minWidth = 120.dp)
            .height(30.dp),
        floating = false,
    )
}

@Composable
internal actual fun Modifier.liquidGlassSurface(
    shape: Shape,
    tint: Color,
    floating: Boolean,
): Modifier {
    val isDark = ThemeManager.isDarkTheme()
    val resolvedTint = when {
        tint != Color.Unspecified -> tint
        isDark -> Color(0xCC242426)
        else -> Color(0xE0FFFFFF)
    }
    val borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    return clip(shape)
        .background(resolvedTint, shape)
        .border(0.5.dp, borderColor, shape)
}
