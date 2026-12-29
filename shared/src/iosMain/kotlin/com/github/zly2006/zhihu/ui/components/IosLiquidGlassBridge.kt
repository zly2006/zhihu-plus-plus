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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.window.ComposeUIViewController
import com.github.zly2006.zhihu.navigation.LocalIsZhihuNavEntryActive
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.theme.LocalLiquidGlassOverlay
import com.github.zly2006.zhihu.theme.LocalUiBackdrop
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.ModalOverlaySuppressor
import com.github.zly2006.zhihu.theme.NoOpUiBackdrop
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.theme.UiStyle
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.launch
import org.jetbrains.skia.EncodedImageFormat
import platform.CoreGraphics.CGPoint
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.NSSelectorFromString
import platform.Foundation.dataWithBytes
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIBlurEffect
import platform.UIKit.UIBlurEffectStyle
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeSystem
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIEvent
import platform.UIKit.UIImage
import platform.UIKit.UIImageView
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIView
import platform.UIKit.UIViewContentMode
import platform.UIKit.UIViewController
import platform.UIKit.UIVisualEffect
import platform.UIKit.UIVisualEffectView
import platform.UIKit.addChildViewController
import platform.UIKit.didMoveToParentViewController
import platform.UIKit.removeFromParentViewController
import platform.UIKit.setIsAccessibilityElement
import platform.UIKit.willMoveToParentViewController
import platform.darwin.NSObject
import kotlin.math.abs
import org.jetbrains.skia.Image as SkiaImage

/**
 * 原生 iOS 26 Liquid Glass 工厂注册表。
 *
 * `iosApp` 的 Swift 入口在启动时注入官方 `UIGlassEffect`、`UIButton.Configuration.glass()/prominentGlass()`
 * 与 `.popup` 下拉按钮构造器（零 Metal、零私有 API）。
 */
object IosLiquidGlassFactory {
    @OptIn(ExperimentalForeignApi::class)
    private var provider: ((interactive: Boolean, tintColor: UIColor?) -> UIVisualEffect)? = null

    @OptIn(ExperimentalForeignApi::class)
    private var buttonConfigurer: ((button: UIButton, prominent: Boolean, clear: Boolean, tintColor: UIColor?) -> Unit)? = null

    @OptIn(ExperimentalForeignApi::class)
    private var popupButtonConfigurer: ((button: UIButton, title: String, tintColor: UIColor?) -> Unit)? = null

    @OptIn(ExperimentalForeignApi::class)
    fun register(factory: (interactive: Boolean, tintColor: UIColor?) -> UIVisualEffect) {
        provider = factory
    }

    @OptIn(ExperimentalForeignApi::class)
    fun registerButtonConfigurer(
        configurer: (button: UIButton, prominent: Boolean, clear: Boolean, tintColor: UIColor?) -> Unit,
    ) {
        buttonConfigurer = configurer
    }

    @OptIn(ExperimentalForeignApi::class)
    fun registerPopupButtonConfigurer(
        configurer: (button: UIButton, title: String, tintColor: UIColor?) -> Unit,
    ) {
        popupButtonConfigurer = configurer
    }

    @OptIn(ExperimentalForeignApi::class)
    internal fun createEffect(interactive: Boolean, tintColor: UIColor?): UIVisualEffect =
        provider?.invoke(interactive, tintColor)
            ?: UIBlurEffect.effectWithStyle(UIBlurEffectStyle.UIBlurEffectStyleSystemUltraThinMaterial)

    @OptIn(ExperimentalForeignApi::class)
    internal fun configureGlassButton(
        button: UIButton,
        prominent: Boolean,
        clear: Boolean,
        tintColor: UIColor?,
    ) {
        buttonConfigurer?.invoke(button, prominent, clear, tintColor)
    }

    @OptIn(ExperimentalForeignApi::class)
    internal fun configurePopupButton(
        button: UIButton,
        title: String,
        tintColor: UIColor?,
    ) {
        popupButtonConfigurer?.invoke(button, title, tintColor)
    }
}

/**
 * 透明点击透传容器：仅命中原生子控件时拦截触摸，空白区域 100% 透传给底层 Compose。
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosPassthroughView : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    init {
        backgroundColor = UIColor.clearColor
        setOpaque(false)
    }

    override fun hitTest(point: CValue<CGPoint>, withEvent: UIEvent?): UIView? {
        val hit = super.hitTest(point, withEvent)
        return if (hit === this) null else hit
    }
}

/**
 * 零挖洞原生 UIKit 浮层宿主：
 * 位于 `ComposeUIViewController` 的 Metal 画布上方，按两层管理原生控件：
 * - `contentLayer`（z=0）：列表内控件（`UISwitch` / `UISlider` / `UISegmentedControl` / `UIMenu` / 行内按钮）；
 * - `floatingLayer`（z=1）：浮空栏与悬浮按钮（`UITabBar` / FAB / 返回钮 / `LiquidToolbar`），始终浮在内容层之上。
 */
@OptIn(ExperimentalForeignApi::class)
class IosNativeOverlayHost(
    internal val rootController: UIViewController,
) : ModalOverlaySuppressor {
    internal var composeController: UIViewController? = null
    internal val containerView: IosPassthroughView = IosPassthroughView()
    private val contentLayer: IosPassthroughView = IosPassthroughView()
    private val floatingLayer: IosPassthroughView = IosPassthroughView()
    private var modalSuppressDepth: Int = 0

    init {
        listOf(contentLayer, floatingLayer).forEach { layerView ->
            layerView.translatesAutoresizingMaskIntoConstraints = false
            containerView.addSubview(layerView)
            NSLayoutConstraint.activateConstraints(
                listOf(
                    layerView.leadingAnchor.constraintEqualToAnchor(containerView.leadingAnchor),
                    layerView.trailingAnchor.constraintEqualToAnchor(containerView.trailingAnchor),
                    layerView.topAnchor.constraintEqualToAnchor(containerView.topAnchor),
                    layerView.bottomAnchor.constraintEqualToAnchor(containerView.bottomAnchor),
                ),
            )
        }
    }

    override fun acquire() {
        modalSuppressDepth += 1
        if (modalSuppressDepth == 1) {
            containerView.setUserInteractionEnabled(false)
            UIView.animateWithDuration(0.15) {
                containerView.alpha = 0.0
            }
        }
    }

    override fun release() {
        if (modalSuppressDepth <= 0) return
        modalSuppressDepth -= 1
        if (modalSuppressDepth == 0) {
            containerView.setUserInteractionEnabled(true)
            UIView.animateWithDuration(0.15) {
                containerView.alpha = 1.0
            }
        }
    }

    internal fun layerFor(floating: Boolean): IosPassthroughView =
        if (floating) floatingLayer else contentLayer

    internal fun setUserInterfaceStyle(style: UIUserInterfaceStyle) {
        containerView.overrideUserInterfaceStyle = style
        contentLayer.overrideUserInterfaceStyle = style
        floatingLayer.overrideUserInterfaceStyle = style
    }
}

val LocalIosOverlayHost = staticCompositionLocalOf<IosNativeOverlayHost?> { null }

/** 非浮空行内原生控件的额外顶部裁切高度（pt），与 `safeAreaInsets.top` 取较大值。 */
val LocalIosContentClipTopPt = staticCompositionLocalOf { 0.0 }

@OptIn(ExperimentalForeignApi::class)
private fun ImageBitmap.toIosUIImage(scale: Double): UIImage? {
    if (width <= 0 || height <= 0) return null
    val skiaImage = SkiaImage.makeFromBitmap(asSkiaBitmap())
    val pngBytes = skiaImage.encodeToData(EncodedImageFormat.PNG)?.bytes ?: return null
    val nsData = pngBytes.usePinned { pinned ->
        NSData.dataWithBytes(pinned.addressOf(0), pngBytes.size.toULong())
    }
    return UIImage.imageWithData(nsData, scale = scale)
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

/**
 * 零挖洞原生控件槽位：
 * - 在主界面中，将原生 `UIView` 挂载到 `IosNativeOverlayHost`（Metal 画布上方），
 *   通过 `onGloballyPositioned` 实时同步可视裁剪框（`boundsInWindow`）与完整内容坐标（`positionInWindow`），
 *   让 `UIGlassEffect` / `UITabBar` 真正实时折射底层 Compose 内容，且圆角/胶囊控件零黑边、零白角；
 * - 在独立弹窗（`LocalLiquidGlassOverlay == true`，位于独立 UIWindow）中自动回退到 `UIKitView`。
 */
private class OverlaySlotState {
    var routeVisible: Boolean = true
    var hasValidFrame: Boolean = false
}

@Composable
private fun isInIosOverlayWindow(): Boolean {
    val overlayHost = LocalIosOverlayHost.current ?: return true
    if (LocalLiquidGlassOverlay.current) return true
    val hostComposeVc = overlayHost.composeController
    return hostComposeVc != null && LocalUIViewController.current !== hostComposeVc
}

@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun <T : UIView> IosNativeOverlaySlot(
    modifier: Modifier,
    floating: Boolean = false,
    clipShapeFallback: Shape? = null,
    initialWidthPt: Double = 1.0,
    initialHeightPt: Double = 1.0,
    factory: (UIViewController) -> T,
    update: (T) -> Unit,
    onRelease: (T) -> Unit = {},
) {
    val overlayHost = LocalIosOverlayHost.current
    val inOverlayWindow = isInIosOverlayWindow()
    val localController = LocalUIViewController.current

    if (overlayHost == null || inOverlayWindow) {
        UIKitView(
            modifier = if (clipShapeFallback != null) modifier.clip(clipShapeFallback) else modifier,
            properties = UIKitInteropProperties(
                interactionMode = UIKitInteropInteractionMode.NonCooperative,
            ),
            factory = { factory(localController) },
            update = update,
            onRelease = onRelease,
        )
        return
    }

    val density = LocalDensity.current.density.toDouble()
    val extraClipTopPt = LocalIosContentClipTopPt.current
    val isRouteVisible = LocalIsZhihuNavEntryActive.current
    val slotState = remember { OverlaySlotState() }
    slotState.routeVisible = isRouteVisible

    val safeInitW = initialWidthPt.coerceAtLeast(1.0)
    val safeInitH = initialHeightPt.coerceAtLeast(1.0)
    val wrapper = remember {
        IosPassthroughView().apply {
            setFrame(CGRectMake(-10000.0, -10000.0, safeInitW, safeInitH))
            alpha = 0.0
            setUserInteractionEnabled(false)
        }
    }
    val viewHolder = remember { arrayOfNulls<UIView>(1) }

    fun syncVisibility() {
        val visible = slotState.routeVisible && slotState.hasValidFrame
        wrapper.alpha = if (visible) 1.0 else 0.0
        wrapper.setUserInteractionEnabled(visible)
    }

    DisposableEffect(overlayHost, floating) {
        val nativeView = factory(overlayHost.rootController)
        nativeView.setFrame(CGRectMake(0.0, 0.0, safeInitW, safeInitH))
        viewHolder[0] = nativeView
        wrapper.addSubview(nativeView)
        overlayHost.layerFor(floating).addSubview(wrapper)
        syncVisibility()
        onDispose {
            @Suppress("UNCHECKED_CAST")
            (viewHolder[0] as? T)?.let(onRelease)
            nativeView.removeFromSuperview()
            wrapper.removeFromSuperview()
            viewHolder[0] = null
        }
    }

    SideEffect {
        syncVisibility()
        @Suppress("UNCHECKED_CAST")
        (viewHolder[0] as? T)?.let(update)
    }

    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            val nativeView = viewHolder[0] ?: return@onGloballyPositioned
            if (!coords.isAttached) {
                slotState.hasValidFrame = false
                syncVisibility()
                return@onGloballyPositioned
            }
            val clipped = coords.boundsInWindow()
            val pos = coords.positionInWindow()
            val fullW = coords.size.width / density
            val fullH = coords.size.height / density
            val clipW = clipped.width / density
            val clipH = clipped.height / density
            if (clipW <= 0.5 || clipH <= 0.5 || fullW <= 0.5 || fullH <= 0.5) {
                slotState.hasValidFrame = false
                syncVisibility()
                return@onGloballyPositioned
            }
            val clipX = clipped.left / density
            val rawClipY = clipped.top / density
            val rawClipBottom = rawClipY + clipH
            val topSafeClipPt = if (!floating) {
                val safeTop = overlayHost.rootController.view.safeAreaInsets
                    .useContents { top }
                maxOf(safeTop, extraClipTopPt)
            } else {
                0.0
            }
            val clipY = maxOf(rawClipY, topSafeClipPt)
            val effectiveClipH = rawClipBottom - clipY
            if (effectiveClipH <= 0.5) {
                slotState.hasValidFrame = false
                syncVisibility()
                return@onGloballyPositioned
            }
            val offsetX = pos.x / density - clipX
            val offsetY = pos.y / density - clipY
            val isClipped = abs(clipW - fullW) > 1.0 || abs(effectiveClipH - fullH) > 1.0
            slotState.hasValidFrame = true
            wrapper.clipsToBounds = isClipped
            wrapper.setFrame(CGRectMake(clipX, clipY, clipW, effectiveClipH))
            nativeView.setFrame(CGRectMake(offsetX, offsetY, fullW, fullH))
            syncVisibility()
        },
    )
}

private data class IosGlassChildLocals(
    val uiStyle: UiStyle,
    val colorScheme: ColorScheme,
    val typography: Typography,
    val contentColor: Color,
    val textStyle: TextStyle,
    val navigator: Navigator,
)

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosButtonActionTarget(
    private val onAction: () -> Unit,
) : NSObject() {
    @ObjCAction
    fun onTouchUpInside() {
        onAction()
    }
}

private data class IosButtonStyleKey(
    val prominent: Boolean,
    val clear: Boolean,
    val tint: Color,
    val isDark: Boolean,
)

/**
 * 原生 iOS 26 `UIButton`（`.glass()` / `.prominentGlass()` / `.clearGlass()`）宿主：
 * 挂载在零挖洞浮层上，原生自带苹果弹簧按压形变、指尖实时折射高光、拖出取消与禁用态，
 * 100% 由 `UIControlEventTouchUpInside` 回调 Kotlin。
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun IosLiquidGlassButtonHost(
    prominent: Boolean,
    clear: Boolean,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    floating: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = ThemeManager.isDarkTheme()
    if (isInIosOverlayWindow()) {
        val fillColor = when {
            prominent && tint != Color.Unspecified -> tint
            prominent -> MaterialTheme.colorScheme.primary
            tint != Color.Unspecified && tint.alpha > 0.001f -> tint.copy(alpha = 0.22f)
            isDark -> Color(0xFF2C2C2E).copy(alpha = 0.85f)
            else -> Color(0xFFF2F2F7).copy(alpha = 0.92f)
        }
        val rimColor = if (prominent) {
            Color.Transparent
        } else if (isDark) {
            Color.White.copy(alpha = 0.14f)
        } else {
            Color.Black.copy(alpha = 0.06f)
        }
        Surface(
            modifier = modifier.clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            shape = CircleShape,
            color = if (enabled) fillColor else fillColor.copy(alpha = fillColor.alpha * 0.48f),
            border = if (rimColor != Color.Transparent) BorderStroke(0.5.dp, rimColor) else null,
        ) {
            Box(contentAlignment = Alignment.Center, content = content)
        }
        return
    }
    val onClickState = remember { mutableStateOf(onClick) }
    onClickState.value = onClick
    val enabledState = remember { mutableStateOf(enabled) }
    enabledState.value = enabled

    val target = remember {
        IosButtonActionTarget {
            if (enabledState.value) {
                onClickState.value.invoke()
            }
        }
    }
    val graphicsLayer = rememberGraphicsLayer()
    val coroutineScope = rememberCoroutineScope()
    val imageViewHolder = remember { arrayOfNulls<UIImageView>(1) }
    val pendingCapture = remember { BooleanArray(1) }
    val captureRunning = remember { BooleanArray(1) }
    val lastStyleKey = remember { arrayOfNulls<IosButtonStyleKey>(1) }

    fun scheduleSnapshot(densityScale: Double) {
        pendingCapture[0] = true
        if (captureRunning[0]) return
        captureRunning[0] = true
        coroutineScope.launch {
            try {
                while (pendingCapture[0]) {
                    pendingCapture[0] = false
                    val bitmap = runCatching { graphicsLayer.toImageBitmap() }.getOrNull()
                    val uiImage = bitmap?.toIosUIImage(densityScale)
                    if (uiImage != null) {
                        imageViewHolder[0]?.image = uiImage
                    }
                }
            } finally {
                captureRunning[0] = false
            }
        }
    }

    val semanticModifier = modifier.semantics(mergeDescendants = true) {
        role = Role.Button
        if (!enabled) disabled()
        onClick {
            if (enabledState.value) {
                onClickState.value.invoke()
                true
            } else {
                false
            }
        }
    }

    SubcomposeLayout(modifier = semanticModifier) { constraints ->
        val measurePlaceables = subcompose("measure") {
            Box(contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalUiBackdrop provides NoOpUiBackdrop) {
                    content()
                }
            }
        }.map { it.measure(constraints) }

        val widthPx = (measurePlaceables.maxOfOrNull { it.width } ?: constraints.minWidth)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val heightPx = (measurePlaceables.maxOfOrNull { it.height } ?: constraints.minHeight)
            .coerceIn(constraints.minHeight, constraints.maxHeight)

        if (widthPx <= 0 || heightPx <= 0) {
            return@SubcomposeLayout layout(widthPx, heightPx) {}
        }

        val widthPt = (widthPx / density).toDouble().coerceAtLeast(1.0)
        val heightPt = (heightPx / density).toDouble().coerceAtLeast(1.0)
        val densityScale = density.toDouble()
        val styleKey = IosButtonStyleKey(prominent, clear, tint, isDark)
        val buttonPlaceables = subcompose("button") {
            Box(
                modifier = Modifier.size(width = widthPx.toDp(), height = heightPx.toDp()),
                contentAlignment = Alignment.Center,
            ) {
                IosNativeOverlaySlot(
                    modifier = Modifier.fillMaxSize(),
                    floating = floating,
                    clipShapeFallback = CircleShape,
                    initialWidthPt = widthPt,
                    initialHeightPt = heightPt,
                    factory = {
                        val button = UIButton.buttonWithType(UIButtonTypeSystem).apply {
                            setFrame(CGRectMake(0.0, 0.0, widthPt, heightPt))
                            backgroundColor = UIColor.clearColor
                            setOpaque(false)
                            setIsAccessibilityElement(false)
                            overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
                            setEnabled(enabled)
                            alpha = if (enabled) 1.0 else 0.48
                        }
                        IosLiquidGlassFactory.configureGlassButton(
                            button = button,
                            prominent = prominent,
                            clear = clear,
                            tintColor = tint.toUIColorOrNull(),
                        )
                        button.addTarget(
                            target = target,
                            action = NSSelectorFromString("onTouchUpInside"),
                            forControlEvents = UIControlEventTouchUpInside,
                        )
                        val imageView = UIImageView(frame = CGRectMake(0.0, 0.0, widthPt, heightPt)).apply {
                            backgroundColor = UIColor.clearColor
                            setOpaque(false)
                            setUserInteractionEnabled(false)
                            setIsAccessibilityElement(false)
                            contentMode = UIViewContentMode.UIViewContentModeScaleAspectFit
                            translatesAutoresizingMaskIntoConstraints = false
                        }
                        button.addSubview(imageView)
                        NSLayoutConstraint.activateConstraints(
                            listOf(
                                imageView.leadingAnchor.constraintEqualToAnchor(button.leadingAnchor),
                                imageView.trailingAnchor.constraintEqualToAnchor(button.trailingAnchor),
                                imageView.topAnchor.constraintEqualToAnchor(button.topAnchor),
                                imageView.bottomAnchor.constraintEqualToAnchor(button.bottomAnchor),
                            ),
                        )
                        imageViewHolder[0] = imageView
                        lastStyleKey[0] = styleKey
                        scheduleSnapshot(densityScale)
                        button
                    },
                    update = { button ->
                        button.setEnabled(enabled)
                        button.alpha = if (enabled) 1.0 else 0.48
                        if (lastStyleKey[0] != styleKey) {
                            lastStyleKey[0] = styleKey
                            button.overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
                            IosLiquidGlassFactory.configureGlassButton(
                                button = button,
                                prominent = prominent,
                                clear = clear,
                                tintColor = tint.toUIColorOrNull(),
                            )
                        }
                    },
                    onRelease = { button ->
                        button.removeTarget(
                            target = target,
                            action = NSSelectorFromString("onTouchUpInside"),
                            forControlEvents = UIControlEventTouchUpInside,
                        )
                        imageViewHolder[0]?.image = null
                        imageViewHolder[0] = null
                        lastStyleKey[0] = null
                    },
                )
                // 在主画布中离线录制按钮内容并转为 @3x UIImage 贴入原生 UIButton，零子 ComposeUIViewController。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            graphicsLayer.record {
                                this@drawWithContent.drawContent()
                            }
                            scheduleSnapshot(densityScale)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    CompositionLocalProvider(LocalUiBackdrop provides NoOpUiBackdrop) {
                        content()
                    }
                }
            }
        }.map { it.measure(Constraints.fixed(widthPx, heightPx)) }

        layout(widthPx, heightPx) {
            buttonPlaceables.forEach { it.placeRelative(0, 0) }
        }
    }
}

/**
 * 零挖洞 `UIVisualEffectView(UIGlassEffect)` 容器（用于 `LiquidToolbar`、浮空玻璃面板与弹窗）。
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun IosLiquidGlassContainer(
    shape: Shape,
    tint: Color,
    interactive: Boolean,
    modifier: Modifier = Modifier,
    floating: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    viewAlpha: Float = 1f,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val isDark = ThemeManager.isDarkTheme()
    if (isInIosOverlayWindow()) {
        val baseFill = if (isDark) {
            Color(0xF0222225)
        } else {
            Color(0xF5FFFFFF)
        }
        val fillColor = if (tint != Color.Unspecified && tint.alpha > 0.001f) {
            tint.copy(alpha = (tint.alpha * 0.25f).coerceIn(0.08f, 0.35f))
        } else {
            baseFill
        }
        val rimColor = if (isDark) {
            Color.White.copy(alpha = 0.14f)
        } else {
            Color.Black.copy(alpha = 0.08f)
        }
        Surface(
            modifier = modifier,
            shape = shape,
            color = fillColor.copy(alpha = fillColor.alpha * viewAlpha.coerceIn(0f, 1f)),
            border = BorderStroke(0.5.dp, rimColor),
            shadowElevation = 0.dp,
        ) {
            Box(contentAlignment = contentAlignment, content = content)
        }
        return
    }
    val locals = IosGlassChildLocals(
        uiStyle = LocalUiStyle.current,
        colorScheme = MaterialTheme.colorScheme,
        typography = MaterialTheme.typography,
        contentColor = LocalContentColor.current,
        textStyle = LocalTextStyle.current,
        navigator = LocalNavigator.current,
    )
    val localsState = remember { mutableStateOf(locals) }
    localsState.value = locals

    val contentState = remember { mutableStateOf(content) }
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

        if (widthPx <= 0 || heightPx <= 0) {
            return@SubcomposeLayout layout(widthPx, heightPx) {}
        }

        val widthPt = (widthPx / density.density).toDouble().coerceAtLeast(1.0)
        val heightPt = (heightPx / density.density).toDouble().coerceAtLeast(1.0)
        val cornerRadiusDp = when (shape) {
            CircleShape -> minOf(widthPx, heightPx) / (2f * density.density)
            is CornerBasedShape -> shape.topStart.toPx(
                Size(widthPx.toFloat(), heightPx.toFloat()),
                density,
            ) / density.density
            else -> 16f
        }

        val glassPlaceables = subcompose("glass") {
            IosNativeOverlaySlot(
                modifier = Modifier.size(width = widthPx.toDp(), height = heightPx.toDp()),
                floating = floating,
                clipShapeFallback = shape,
                initialWidthPt = widthPt,
                initialHeightPt = heightPt,
                factory = { parentController ->
                    val effectView = UIVisualEffectView(
                        effect = IosLiquidGlassFactory.createEffect(
                            interactive = interactive,
                            tintColor = tint.toUIColorOrNull(),
                        ),
                    ).apply {
                        setFrame(CGRectMake(0.0, 0.0, widthPt, heightPt))
                        backgroundColor = UIColor.clearColor
                        setOpaque(false)
                        contentView.backgroundColor = UIColor.clearColor
                        contentView.setOpaque(false)
                        overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
                        clipsToBounds = true
                        layer.cornerRadius = cornerRadiusDp.toDouble()
                        alpha = viewAlpha.toDouble()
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
                    childVc.view.setFrame(CGRectMake(0.0, 0.0, widthPt, heightPt))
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
                    effectView.alpha = viewAlpha.toDouble()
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
