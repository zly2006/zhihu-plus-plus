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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.window.ComposeUIViewController
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.theme.LocalUiBackdrop
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.NoOpUiBackdrop
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.theme.UiStyle
import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIBlurEffect
import platform.UIKit.UIBlurEffectStyle
import platform.UIKit.UIColor
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.UIKit.UIVisualEffect
import platform.UIKit.UIVisualEffectView
import platform.UIKit.addChildViewController
import platform.UIKit.didMoveToParentViewController
import platform.UIKit.removeFromParentViewController
import platform.UIKit.willMoveToParentViewController

/**
 * 原生 iOS 26 `UIGlassEffect` 工厂注册表。
 *
 * `iosApp` 的 Swift 入口在启动时注入官方 `UIGlassEffect(style: .regular)` 构造器（零 Metal、零私有 API），
 * 未注册或运行于 iOS 26 以下时自动降级为系统 `UIBlurEffect(style: .systemUltraThinMaterial)`。
 */
object IosLiquidGlassFactory {
    @OptIn(ExperimentalForeignApi::class)
    private var provider: ((interactive: Boolean, tintColor: UIColor?) -> UIVisualEffect)? = null

    @OptIn(ExperimentalForeignApi::class)
    fun register(factory: (interactive: Boolean, tintColor: UIColor?) -> UIVisualEffect) {
        provider = factory
    }

    @OptIn(ExperimentalForeignApi::class)
    internal fun createEffect(interactive: Boolean, tintColor: UIColor?): UIVisualEffect =
        provider?.invoke(interactive, tintColor)
            ?: UIBlurEffect.effectWithStyle(UIBlurEffectStyle.UIBlurEffectStyleSystemUltraThinMaterial)
}

@OptIn(ExperimentalForeignApi::class)
internal fun Color.toUIColorOrNull(): UIColor? {
    if (this == Color.Unspecified || alpha <= 0.001f) return null
    return UIColor(
        red = red.toDouble(),
        green = green.toDouble(),
        blue = blue.toDouble(),
        alpha = alpha.toDouble(),
    )
}

internal fun iosUserInterfaceStyle(isDark: Boolean): UIUserInterfaceStyle =
    if (isDark) {
        UIUserInterfaceStyle.UIUserInterfaceStyleDark
    } else {
        UIUserInterfaceStyle.UIUserInterfaceStyleLight
    }

private data class IosGlassChildLocals(
    val uiStyle: UiStyle,
    val colorScheme: ColorScheme,
    val typography: Typography,
    val contentColor: Color,
    val textStyle: TextStyle,
    val navigator: Navigator,
)

/**
 * Compose 排版与 iOS 26 原生 `UIVisualEffectView(UIGlassEffect)` 的无缝融合容器：
 * 1. 先用 Compose `SubcomposeLayout` 测量子内容真实尺寸，100% 遵循 `Modifier`、`weight` 与固有尺寸；
 * 2. 以该精确尺寸放置 `UIKitView`（系统 `UIVisualEffectView(UIGlassEffect)`），实时折射底层 Compose 内容；
 * 3. 在 `effectView.contentView` 中用 AutoLayout 挂载透明子 `ComposeUIViewController` 绘制锐利前景内容，
 *    仅透传业务层 `CompositionLocal`（不覆盖子画布自身的 `LocalGraphicsContext`）。
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun IosLiquidGlassContainer(
    shape: Shape,
    tint: Color,
    interactive: Boolean,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val parentController = LocalUIViewController.current
    val isDark = ThemeManager.isDarkTheme()
    val locals = IosGlassChildLocals(
        uiStyle = LocalUiStyle.current,
        colorScheme = MaterialTheme.colorScheme,
        typography = MaterialTheme.typography,
        contentColor = LocalContentColor.current,
        textStyle = LocalTextStyle.current,
        navigator = LocalNavigator.current,
    )
    val localsState: MutableState<IosGlassChildLocals> = remember { mutableStateOf(locals) }
    localsState.value = locals

    val contentState: MutableState<@Composable BoxScope.() -> Unit> = remember { mutableStateOf(content) }
    contentState.value = content

    val hostHolder = remember { arrayOfNulls<UIViewController>(1) }
    val lastEffectKey = remember { arrayOfNulls<Triple<Boolean, Color, Boolean>>(1) }

    SubcomposeLayout(modifier = modifier) { constraints ->
        val measurePlaceables = subcompose("measure") {
            Box(contentAlignment = contentAlignment) {
                CompositionLocalProvider(LocalUiBackdrop provides NoOpUiBackdrop) {
                    content()
                }
            }
        }.map { it.measure(constraints) }

        val widthPx = (measurePlaceables.maxOfOrNull { it.width } ?: constraints.minWidth)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val heightPx = (measurePlaceables.maxOfOrNull { it.height } ?: constraints.minHeight)
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        val cornerRadiusDp = when (shape) {
            CircleShape -> minOf(widthPx, heightPx) / (2f * density.density)
            is CornerBasedShape -> shape.topStart.toPx(
                Size(widthPx.toFloat(), heightPx.toFloat()),
                density,
            ) / density.density
            else -> 16f
        }

        val glassPlaceables = subcompose("glass") {
            UIKitView(
                modifier = Modifier
                    .size(width = widthPx.toDp(), height = heightPx.toDp())
                    .clip(shape),
                factory = {
                    val effectView = UIVisualEffectView(
                        effect = IosLiquidGlassFactory.createEffect(
                            interactive = interactive,
                            tintColor = tint.toUIColorOrNull(),
                        ),
                    ).apply {
                        backgroundColor = UIColor.clearColor
                        setOpaque(false)
                        contentView.backgroundColor = UIColor.clearColor
                        contentView.setOpaque(false)
                        overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
                        clipsToBounds = true
                        layer.cornerRadius = cornerRadiusDp.toDouble()
                    }
                    val childVc = ComposeUIViewController(
                        configure = { opaque = false },
                    ) {
                        val currentLocals = localsState.value
                        MaterialTheme(
                            colorScheme = currentLocals.colorScheme,
                            typography = currentLocals.typography,
                        ) {
                            CompositionLocalProvider(
                                LocalUiStyle provides currentLocals.uiStyle,
                                LocalUiBackdrop provides NoOpUiBackdrop,
                                LocalContentColor provides currentLocals.contentColor,
                                LocalTextStyle provides currentLocals.textStyle,
                                LocalNavigator provides currentLocals.navigator,
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = contentAlignment,
                                    content = contentState.value,
                                )
                            }
                        }
                    }
                    childVc.view.backgroundColor = UIColor.clearColor
                    childVc.view.setOpaque(false)
                    childVc.view.translatesAutoresizingMaskIntoConstraints = false
                    parentController.addChildViewController(childVc)
                    effectView.contentView.addSubview(childVc.view)
                    NSLayoutConstraint.activateConstraints(
                        listOf(
                            childVc.view.leadingAnchor.constraintEqualToAnchor(effectView.contentView.leadingAnchor),
                            childVc.view.trailingAnchor.constraintEqualToAnchor(effectView.contentView.trailingAnchor),
                            childVc.view.topAnchor.constraintEqualToAnchor(effectView.contentView.topAnchor),
                            childVc.view.bottomAnchor.constraintEqualToAnchor(effectView.contentView.bottomAnchor),
                        ),
                    )
                    childVc.didMoveToParentViewController(parentController)
                    hostHolder[0] = childVc
                    lastEffectKey[0] = Triple(interactive, tint, isDark)
                    effectView
                },
                update = { effectView ->
                    val effectKey = Triple(interactive, tint, isDark)
                    if (lastEffectKey[0] != effectKey) {
                        lastEffectKey[0] = effectKey
                        effectView.overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
                        effectView.effect = IosLiquidGlassFactory.createEffect(
                            interactive = interactive,
                            tintColor = tint.toUIColorOrNull(),
                        )
                    }
                    effectView.layer.cornerRadius = cornerRadiusDp.toDouble()
                },
                onRelease = {
                    hostHolder[0]?.let { childVc ->
                        childVc.willMoveToParentViewController(null)
                        childVc.view.removeFromSuperview()
                        childVc.removeFromParentViewController()
                    }
                    hostHolder[0] = null
                    lastEffectKey[0] = null
                },
            )
        }.map { it.measure(Constraints.fixed(widthPx, heightPx)) }

        layout(widthPx, heightPx) {
            glassPlaceables.forEach { it.placeRelative(0, 0) }
        }
    }
}
