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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.useContents
import platform.Foundation.NSSelectorFromString
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventTouchCancel
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIControlEventTouchUpOutside
import platform.UIKit.UIControlEventValueChanged
import platform.UIKit.UIImage
import platform.UIKit.UISlider
import platform.UIKit.UISwitch
import platform.UIKit.UITabBar
import platform.UIKit.UITabBarAppearance
import platform.UIKit.UITabBarDelegateProtocol
import platform.UIKit.UITabBarItem
import platform.darwin.NSObject
import kotlin.math.roundToInt

/**
 * iOS 26 原生 Liquid Glass 按钮：
 * 外层玻璃材质采用系统 `UIVisualEffectView(UIGlassEffect(interactive = true))`，
 * 内部排版与点击语义 100% 融入 Compose。
 */
@Composable
internal actual fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    contentPadding: PaddingValues,
    content: @Composable RowScope.() -> Unit,
) {
    val action by rememberUpdatedState(onClick)
    val resolvedTint = if (containerColor == Color.Unspecified || containerColor.alpha <= 0.001f) {
        Color.Unspecified
    } else {
        containerColor.copy(alpha = (containerColor.alpha * 0.55f).coerceIn(0f, 1f))
    }
    IosLiquidGlassContainer(
        shape = CircleShape,
        tint = resolvedTint,
        interactive = enabled,
        modifier = modifier.alpha(if (enabled) 1f else 0.45f),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                Row(
                    modifier = Modifier
                        .clickable(enabled = enabled, role = Role.Button, onClick = { action() })
                        .padding(contentPadding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosSwitchTarget(
    private val onToggle: (Boolean) -> Unit,
) : NSObject() {
    var updatingFromCompose: Boolean = false

    @ObjCAction
    fun onValueChanged(sender: UISwitch) {
        if (!updatingFromCompose) {
            onToggle(sender.isOn())
        }
    }
}

/**
 * iOS 26 原生 `UISwitch`：系统自带 Liquid Glass 液滴折射与触觉反馈。
 */
@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun LiquidSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier,
    enabled: Boolean,
) {
    val currentOnChange by rememberUpdatedState(onCheckedChange)
    val target = remember {
        IosSwitchTarget { next ->
            currentOnChange?.invoke(next)
        }
    }
    val isDark = ThemeManager.isDarkTheme()
    val interactive = enabled && onCheckedChange != null
    val (switchWidthDp, switchHeightDp) = remember {
        UISwitch().intrinsicContentSize.useContents {
            val w = if (width > 0.0) width.toFloat() else 63f
            val h = if (height > 0.0) height.toFloat() else 31f
            w.dp to h.dp
        }
    }
    UIKitView(
        modifier = modifier.size(width = switchWidthDp, height = switchHeightDp),
        factory = {
            UISwitch().apply {
                backgroundColor = UIColor.clearColor
                setOpaque(false)
                overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
                setOn(checked, animated = false)
                setEnabled(interactive)
                addTarget(
                    target = target,
                    action = NSSelectorFromString("onValueChanged:"),
                    forControlEvents = UIControlEventValueChanged,
                )
            }
        },
        update = { switchView ->
            switchView.overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
            switchView.setEnabled(interactive)
            if (switchView.isOn() != checked) {
                target.updatingFromCompose = true
                switchView.setOn(checked, animated = true)
                target.updatingFromCompose = false
            }
        },
        onRelease = { switchView ->
            switchView.removeTarget(
                target = target,
                action = NSSelectorFromString("onValueChanged:"),
                forControlEvents = UIControlEventValueChanged,
            )
        },
    )
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosSliderTarget(
    private val onChanged: (Float) -> Unit,
    private val onFinished: () -> Unit,
) : NSObject() {
    var updatingFromCompose: Boolean = false

    @ObjCAction
    fun onValueChanged(sender: UISlider) {
        if (!updatingFromCompose) {
            onChanged(sender.value)
        }
    }

    @ObjCAction
    fun onTouchFinished(sender: UISlider) {
        if (!updatingFromCompose) {
            onFinished()
        }
    }
}

/**
 * iOS 26 原生 `UISlider`：系统自带 Liquid Glass 滑块液滴放大折射。
 */
@OptIn(ExperimentalForeignApi::class)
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
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentRange by rememberUpdatedState(valueRange)
    val currentSteps by rememberUpdatedState(steps)

    val target = remember {
        IosSliderTarget(
            onChanged = { raw ->
                val range = currentRange
                val snapped = if (currentSteps > 0 && range.endInclusive > range.start) {
                    val span = range.endInclusive - range.start
                    val stepSize = span / (currentSteps + 1)
                    val index = ((raw - range.start) / stepSize).roundToInt().coerceIn(0, currentSteps + 1)
                    range.start + index * stepSize
                } else {
                    raw.coerceIn(range.start, range.endInclusive)
                }
                currentOnChange(snapped)
            },
            onFinished = {
                currentOnFinished?.invoke()
            },
        )
    }

    val isDark = ThemeManager.isDarkTheme()
    UIKitView(
        modifier = modifier.fillMaxWidth().height(36.dp),
        factory = {
            UISlider().apply {
                backgroundColor = UIColor.clearColor
                setOpaque(false)
                overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
                minimumValue = valueRange.start
                maximumValue = valueRange.endInclusive
                setValue(value.coerceIn(valueRange.start, valueRange.endInclusive), animated = false)
                setEnabled(enabled)
                addTarget(
                    target = target,
                    action = NSSelectorFromString("onValueChanged:"),
                    forControlEvents = UIControlEventValueChanged,
                )
                addTarget(
                    target = target,
                    action = NSSelectorFromString("onTouchFinished:"),
                    forControlEvents = UIControlEventTouchUpInside or UIControlEventTouchUpOutside or UIControlEventTouchCancel,
                )
            }
        },
        update = { slider ->
            slider.overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
            target.updatingFromCompose = true
            slider.minimumValue = valueRange.start
            slider.maximumValue = valueRange.endInclusive
            slider.setEnabled(enabled)
            val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
            if (kotlin.math.abs(slider.value - clamped) > 1e-4f) {
                slider.setValue(clamped, animated = false)
            }
            target.updatingFromCompose = false
        },
        onRelease = { slider ->
            slider.removeTarget(
                target = target,
                action = null,
                forControlEvents = UIControlEventValueChanged or UIControlEventTouchUpInside or UIControlEventTouchUpOutside or UIControlEventTouchCancel,
            )
        },
    )
}

@OptIn(ExperimentalForeignApi::class)
private class IosTabBarDelegate(
    private val onSelectTag: (Long) -> Unit,
) : NSObject(),
    UITabBarDelegateProtocol {
    override fun tabBar(tabBar: UITabBar, didSelectItem: UITabBarItem) {
        onSelectTag(didSelectItem.tag)
    }
}

private fun sfSymbolForNavTag(tag: String): String = when {
    tag.contains("Home", ignoreCase = true) -> "house"
    tag.contains("Follow", ignoreCase = true) -> "person.2"
    tag.contains("HotList", ignoreCase = true) -> "flame"
    tag.contains("Daily", ignoreCase = true) -> "newspaper"
    tag.contains("OnlineHistory", ignoreCase = true) -> "clock.arrow.circlepath"
    tag.contains("MyCollections", ignoreCase = true) -> "bookmark"
    tag.contains("Account", ignoreCase = true) -> "person.crop.circle"
    else -> "circle"
}

/**
 * iOS 26 原生 `UITabBar`：系统自带浮空 Liquid Glass 胶囊底座、SF Symbols 图标与滑动折射透镜。
 */
@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun LiquidNavigationBar(
    items: List<AppNavigationItem>,
) {
    if (items.isEmpty()) return
    val currentItems by rememberUpdatedState(items)
    val delegate = remember {
        IosTabBarDelegate { index ->
            currentItems.getOrNull(index.toInt())?.onClick?.invoke()
        }
    }
    val isDark = ThemeManager.isDarkTheme()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val itemSignature = items.map { "${it.tag}:${it.label}" }
    val selectedIndex = items.indexOfFirst { it.selected }.coerceAtLeast(0)

    UIKitView(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp + bottomInset),
        factory = {
            val appearance = UITabBarAppearance().apply {
                configureWithTransparentBackground()
            }
            UITabBar().apply {
                backgroundColor = UIColor.clearColor
                setOpaque(false)
                translucent = true
                standardAppearance = appearance
                scrollEdgeAppearance = appearance
                overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
                this.delegate = delegate
                val tabItems = items.mapIndexed { idx, item ->
                    val symbol = sfSymbolForNavTag(item.tag)
                    UITabBarItem(
                        title = item.label,
                        image = UIImage.systemImageNamed(symbol),
                        tag = idx.toLong(),
                    )
                }
                setItems(tabItems, animated = false)
                selectedItem = tabItems.getOrNull(selectedIndex)
            }
        },
        update = { tabBar ->
            tabBar.overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
            tabBar.delegate = delegate
            val existing = tabBar.items?.filterIsInstance<UITabBarItem>().orEmpty()
            val needsRebuild = existing.size != itemSignature.size ||
                existing.zip(currentItems).any { (uiItem, navItem) -> uiItem.title != navItem.label }
            val resolvedItems = if (needsRebuild) {
                currentItems
                    .mapIndexed { idx, item ->
                        val symbol = sfSymbolForNavTag(item.tag)
                        UITabBarItem(
                            title = item.label,
                            image = UIImage.systemImageNamed(symbol),
                            tag = idx.toLong(),
                        )
                    }.also { tabBar.setItems(it, animated = false) }
            } else {
                existing
            }
            val targetItem = resolvedItems.getOrNull(selectedIndex)
            if (tabBar.selectedItem !== targetItem) {
                tabBar.selectedItem = targetItem
            }
        },
        onRelease = { tabBar ->
            tabBar.delegate = null
        },
    )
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
    IosLiquidGlassContainer(
        shape = shape,
        tint = tint,
        interactive = interactive,
        modifier = modifier,
        contentAlignment = contentAlignment,
        content = content,
    )
}

@Composable
internal actual fun Modifier.liquidGlassSurface(
    shape: Shape,
    tint: Color,
    floating: Boolean,
): Modifier {
    val tokens = liquidGlassSemanticTokens()
    val resolvedTint = if (tint != Color.Unspecified) tint else tokens.chromeTint
    val rim = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (floating) 0.55f else 0.3f)
    return this
        .background(resolvedTint, shape)
        .border(0.75.dp, rim, shape)
}
