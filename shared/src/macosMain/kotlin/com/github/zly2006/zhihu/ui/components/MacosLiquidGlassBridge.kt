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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.navigation.LocalIsZhihuNavEntryActive
import com.github.zly2006.zhihu.theme.LocalLiquidGlassOverlay
import com.github.zly2006.zhihu.theme.ModalOverlaySuppressor
import com.github.zly2006.zhihu.theme.ThemeManager
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.invoke
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.launch
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import platform.AppKit.NSAnimationContext
import platform.AppKit.NSAppearance
import platform.AppKit.NSAppearanceNameAqua
import platform.AppKit.NSAppearanceNameDarkAqua
import platform.AppKit.NSColor
import platform.AppKit.NSControlStateValueOn
import platform.AppKit.NSEvent
import platform.AppKit.NSImage
import platform.AppKit.NSImageScaleProportionallyDown
import platform.AppKit.NSImageView
import platform.AppKit.NSLayoutConstraint
import platform.AppKit.NSPopUpButton
import platform.AppKit.NSSegmentStyleAutomatic
import platform.AppKit.NSSegmentedControl
import platform.AppKit.NSSlider
import platform.AppKit.NSSwitch
import platform.AppKit.NSTrackingActiveInActiveApp
import platform.AppKit.NSTrackingArea
import platform.AppKit.NSTrackingInVisibleRect
import platform.AppKit.NSTrackingMouseEnteredAndExited
import platform.AppKit.NSView
import platform.AppKit.NSVisualEffectBlendingMode
import platform.AppKit.NSVisualEffectMaterialHUDWindow
import platform.AppKit.NSVisualEffectMaterialSidebar
import platform.AppKit.NSVisualEffectState
import platform.AppKit.NSVisualEffectView
import platform.AppKit.NSWindow
import platform.AppKit.bottomAnchor
import platform.AppKit.leadingAnchor
import platform.AppKit.topAnchor
import platform.AppKit.trailingAnchor
import platform.AppKit.translatesAutoresizingMaskIntoConstraints
import platform.CoreFoundation.CFDataRef
import platform.CoreFoundation.CFRelease
import platform.CoreGraphics.CGColorRenderingIntent
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGDataProviderCreateWithCFData
import platform.CoreGraphics.CGDataProviderRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageCreate
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreGraphics.kCGBitmapByteOrder32Big
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSClassFromString
import platform.Foundation.NSData
import platform.Foundation.NSNumber
import platform.Foundation.NSPoint
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSRect
import platform.Foundation.NSSelectorFromString
import platform.Foundation.dataWithBytes
import platform.Foundation.numberWithDouble
import platform.Foundation.numberWithLong
import platform.Foundation.setValue
import platform.darwin.NSObject
import platform.objc.objc_getClass
import platform.objc.sel_registerName
import platform.posix.RTLD_DEFAULT
import platform.posix.dlsym
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 判断当前运行时是否为 macOS 26+ (Tahoe)，用于启用原生 `NSGlassEffectView`。
 */
fun isMacos26OrLater(): Boolean =
    NSProcessInfo.processInfo.operatingSystemVersion.useContents { majorVersion >= 26L }

/**
 * 返回与应用内深浅色一致的 `NSAppearance`。
 */
fun macosAppearance(isDark: Boolean): NSAppearance? =
    NSAppearance.appearanceNamed(if (isDark) NSAppearanceNameDarkAqua else NSAppearanceNameAqua)

/**
 * 创建 macOS 26+ 原生 `NSGlassEffectView`（通过 ObjC 运行时动态实例化，零 Swift 桥接依赖）；
 * 在 macOS < 26 上自动回退为圆角 `NSVisualEffectView`。
 */
fun createMacosGlassView(
    cornerRadius: Double = 16.0,
    clear: Boolean = false,
    sidebarFallback: Boolean = false,
    tintColor: NSColor? = null,
): NSView {
    val glassView = instantiateMacosGlassEffectViewOrNull()
    if (glassView != null) {
        glassView.setValue(NSNumber.numberWithDouble(cornerRadius), forKey = "cornerRadius")
        glassView.setValue(NSNumber.numberWithLong(if (clear) 1L else 0L), forKey = "style")
        if (tintColor != null) {
            glassView.setValue(tintColor, forKey = "tintColor")
        }
        return glassView
    }
    return NSVisualEffectView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)).apply {
        material = if (sidebarFallback) NSVisualEffectMaterialSidebar else NSVisualEffectMaterialHUDWindow
        blendingMode = NSVisualEffectBlendingMode.NSVisualEffectBlendingModeBehindWindow
        state = NSVisualEffectState.NSVisualEffectStateFollowsWindowActiveState
        wantsLayer = true
        layer?.cornerRadius = cornerRadius
        layer?.masksToBounds = true
    }
}

/**
 * 将子内容视图安全挂载到 `NSGlassEffectView.contentView` 或回退 `NSVisualEffectView` 内。
 */
fun setMacosGlassContentView(glassView: NSView, contentView: NSView) {
    val glassClass = NSClassFromString("NSGlassEffectView")
    if (glassClass != null && glassView.isKindOfClass(glassClass)) {
        glassView.setValue(contentView, forKey = "contentView")
        return
    }
    contentView.translatesAutoresizingMaskIntoConstraints = false
    glassView.addSubview(contentView)
    NSLayoutConstraint.activateConstraints(
        listOf(
            contentView.leadingAnchor.constraintEqualToAnchor(glassView.leadingAnchor),
            contentView.trailingAnchor.constraintEqualToAnchor(glassView.trailingAnchor),
            contentView.topAnchor.constraintEqualToAnchor(glassView.topAnchor),
            contentView.bottomAnchor.constraintEqualToAnchor(glassView.bottomAnchor),
        ),
    )
}

/**
 * 通过 `objc_msgSend` 调用 `[[NSGlassEffectView alloc] init]`，并用 `CFBridgingRelease` 将 `+1`
 * 所有权安全移交给 Kotlin/Native ARC，避免内存泄漏或双重释放。
 */
private fun instantiateMacosGlassEffectViewOrNull(): NSView? {
    if (!isMacos26OrLater()) return null
    val cls = objc_getClass("NSGlassEffectView") ?: return null
    val msgSendPtr = dlsym(RTLD_DEFAULT, "objc_msgSend") ?: return null
    val msgSend = msgSendPtr.reinterpret<CFunction<(COpaquePointer?, COpaquePointer?) -> COpaquePointer?>>()
    val newSel = sel_registerName("new") ?: return null
    val clsPtr = CFBridgingRetain(cls) ?: return null
    val rawPtr = try {
        msgSend(clsPtr, newSel)
    } finally {
        CFRelease(clsPtr)
    } ?: return null
    return CFBridgingRelease(rawPtr) as? NSView
}

/**
 * 翻转坐标系（top-left 原点，Y 向下）的透传 `NSView`：空白处不吞掉底层 Compose 的鼠标/滚轮事件。
 */
private class FlippedPassthroughNSView(
    frame: CValue<NSRect> = CGRectMake(0.0, 0.0, 0.0, 0.0),
) : NSView(frame = frame) {
    override fun isFlipped(): Boolean = true

    override fun hitTest(point: CValue<NSPoint>): NSView? {
        if (hidden || alphaValue <= 0.01) return null
        val hit = super.hitTest(point)
        return if (hit == this) null else hit
    }
}

/**
 * 挂载在 macOS `NSWindow.contentView` 之上的零挖洞原生浮层宿主。
 *
 * 与 iOS 端 `IosNativeOverlayHost` 同构：
 * - `contentLayer`（z=0）：页面内可滚动控件（`LiquidSwitch`、`LiquidSlider`、页内 `LiquidButton`）
 * - `floatingLayer`（z=1）：浮空操作栏与悬浮按钮（文章底部岛、悬浮胶囊）
 * - 坐标系已翻转（`isFlipped = true`），与 Compose `boundsInWindow()` / `density` 严格对齐。
 */
class MacosNativeOverlayHost : ModalOverlaySuppressor {
    val containerView: NSView = FlippedPassthroughNSView().apply {
        translatesAutoresizingMaskIntoConstraints = false
    }

    internal val contentLayer: NSView = FlippedPassthroughNSView().apply {
        translatesAutoresizingMaskIntoConstraints = false
    }

    internal val floatingLayer: NSView = FlippedPassthroughNSView().apply {
        translatesAutoresizingMaskIntoConstraints = false
    }

    private var attachedHostView: NSView? = null
    private var modalOverlayCount: Int = 0
    private var contentLeadingConstraint: NSLayoutConstraint? = null
    private var contentTopConstraint: NSLayoutConstraint? = null

    init {
        contentLayer.wantsLayer = true
        contentLayer.layer?.masksToBounds = true
        containerView.addSubview(contentLayer)
        containerView.addSubview(floatingLayer)
        val leading = contentLayer.leadingAnchor.constraintEqualToAnchor(containerView.leadingAnchor)
        val top = contentLayer.topAnchor.constraintEqualToAnchor(containerView.topAnchor)
        contentLeadingConstraint = leading
        contentTopConstraint = top
        NSLayoutConstraint.activateConstraints(
            listOf(
                leading,
                contentLayer.trailingAnchor.constraintEqualToAnchor(containerView.trailingAnchor),
                top,
                contentLayer.bottomAnchor.constraintEqualToAnchor(containerView.bottomAnchor),
                floatingLayer.leadingAnchor.constraintEqualToAnchor(containerView.leadingAnchor),
                floatingLayer.trailingAnchor.constraintEqualToAnchor(containerView.trailingAnchor),
                floatingLayer.topAnchor.constraintEqualToAnchor(containerView.topAnchor),
                floatingLayer.bottomAnchor.constraintEqualToAnchor(containerView.bottomAnchor),
            ),
        )
    }

    fun attach(window: NSWindow) {
        val rootContentView = window.contentView ?: return
        attachToView(rootContentView)
    }

    fun attachToView(hostView: NSView) {
        if (attachedHostView == hostView && containerView.superview == hostView) return
        attachedHostView = hostView
        containerView.removeFromSuperview()
        hostView.addSubview(containerView)
        NSLayoutConstraint.activateConstraints(
            listOf(
                containerView.leadingAnchor.constraintEqualToAnchor(hostView.leadingAnchor),
                containerView.trailingAnchor.constraintEqualToAnchor(hostView.trailingAnchor),
                containerView.topAnchor.constraintEqualToAnchor(hostView.topAnchor),
                containerView.bottomAnchor.constraintEqualToAnchor(hostView.bottomAnchor),
            ),
        )
    }

    fun updateContentClip(leftPt: Double, topPt: Double) {
        contentLeadingConstraint?.constant = leftPt.coerceAtLeast(0.0)
        contentTopConstraint?.constant = topPt.coerceAtLeast(0.0)
    }

    internal fun contentLayerOriginX(): Double = contentLeadingConstraint?.constant ?: 0.0

    internal fun contentLayerOriginY(): Double = contentTopConstraint?.constant ?: 0.0

    fun detach() {
        containerView.removeFromSuperview()
        attachedHostView = null
    }

    fun setAppearance(isDark: Boolean) {
        containerView.appearance = macosAppearance(isDark)
    }

    fun mount(view: NSView, floating: Boolean) {
        val parent = if (floating) floatingLayer else contentLayer
        if (view.superview != parent) {
            view.removeFromSuperview()
            parent.addSubview(view)
        }
    }

    fun unmount(view: NSView) {
        view.removeFromSuperview()
    }

    override fun acquire() {
        modalOverlayCount += 1
        updateModalSuppression()
    }

    override fun release() {
        modalOverlayCount = (modalOverlayCount - 1).coerceAtLeast(0)
        updateModalSuppression()
    }

    private fun updateModalSuppression() {
        val suppressed = modalOverlayCount > 0
        if (!suppressed) {
            containerView.hidden = false
        }
        NSAnimationContext.runAnimationGroup(
            changes = { ctx ->
                ctx?.duration = 0.15
                containerView.animator().setAlphaValue(if (suppressed) 0.0 else 1.0)
            },
            completionHandler = {
                if (modalOverlayCount > 0) {
                    containerView.hidden = true
                }
            },
        )
    }
}

val LocalMacosOverlayHost = staticCompositionLocalOf<MacosNativeOverlayHost?> { null }

@Composable
internal fun isMacosOverlayAvailable(): Boolean =
    LocalMacosOverlayHost.current != null && !LocalLiquidGlassOverlay.current

fun Color.toNSColor(): NSColor =
    NSColor.colorWithSRGBRed(
        red = red.toDouble(),
        green = green.toDouble(),
        blue = blue.toDouble(),
        alpha = alpha.toDouble(),
    )

@Composable
internal fun MacosNativeOverlaySlot(
    view: NSView,
    modifier: Modifier = Modifier,
    floating: Boolean = false,
    visible: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    onFrameChanged: ((widthPt: Double, heightPt: Double) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val host = LocalMacosOverlayHost.current
    val density = LocalDensity.current.density
    val isRouteActive = LocalIsZhihuNavEntryActive.current
    val effectiveVisible = visible && isRouteActive
    val lastFrameState = remember(view) { mutableStateOf<List<Double>?>(null) }

    DisposableEffect(host, view, floating) {
        host?.mount(view, floating)
        onDispose {
            host?.unmount(view)
        }
    }

    SideEffect {
        view.hidden = !effectiveVisible
    }

    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            if (!coords.isAttached) {
                view.hidden = true
                return@onGloballyPositioned
            }
            val bounds = coords.boundsInWindow()
            val xOffsetPt = if (floating) 0.0 else (host?.contentLayerOriginX() ?: 0.0)
            val yOffsetPt = if (floating) 0.0 else (host?.contentLayerOriginY() ?: 0.0)
            val xPt = (bounds.left / density).toDouble() - xOffsetPt
            val yPt = (bounds.top / density).toDouble() - yOffsetPt
            val wPt = (bounds.width / density).toDouble()
            val hPt = (bounds.height / density).toDouble()
            if (wPt <= 0.5 || hPt <= 0.5 || !effectiveVisible) {
                view.hidden = true
                return@onGloballyPositioned
            }
            val prev = lastFrameState.value
            val changed = prev == null ||
                abs(prev[0] - xPt) > 0.25 ||
                abs(prev[1] - yPt) > 0.25 ||
                abs(prev[2] - wPt) > 0.25 ||
                abs(prev[3] - hPt) > 0.25
            if (changed) {
                lastFrameState.value = listOf(xPt, yPt, wPt, hPt)
                view.frame = CGRectMake(xPt, yPt, wPt, hPt)
                onFrameChanged?.invoke(wPt, hPt)
            }
            view.hidden = false
        },
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * 零子 VC 的 macOS 26 原生 Liquid Glass 按钮宿主：
 * 底层是原生 `NSGlassEffectView` + 悬停/按压态反馈 + `NSImageView`（通过 `rememberGraphicsLayer()`
 * 零 PNG 直出 `CGImage` -> `NSImage` 承载任意 Compose 图标/文字内容）。
 */
internal class MacosGlassButtonView(
    private var cornerRadius: Double,
    private var onClick: () -> Unit,
) : NSView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    override fun isFlipped(): Boolean = true

    private var enabledState: Boolean = true
    private var hovered: Boolean = false
    private var pressed: Boolean = false

    private val glassView: NSView = createMacosGlassView(cornerRadius = cornerRadius)
    private val highlightLayerView = NSView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)).apply {
        wantsLayer = true
        translatesAutoresizingMaskIntoConstraints = false
    }
    private val imageView = NSImageView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)).apply {
        imageScaling = NSImageScaleProportionallyDown
        translatesAutoresizingMaskIntoConstraints = false
    }
    private val innerContainer = FlippedPassthroughNSView().apply {
        translatesAutoresizingMaskIntoConstraints = false
        addSubview(highlightLayerView)
        addSubview(imageView)
    }

    init {
        glassView.translatesAutoresizingMaskIntoConstraints = false
        addSubview(glassView)
        setMacosGlassContentView(glassView, innerContainer)
        NSLayoutConstraint.activateConstraints(
            listOf(
                glassView.leadingAnchor.constraintEqualToAnchor(leadingAnchor),
                glassView.trailingAnchor.constraintEqualToAnchor(trailingAnchor),
                glassView.topAnchor.constraintEqualToAnchor(topAnchor),
                glassView.bottomAnchor.constraintEqualToAnchor(bottomAnchor),
                highlightLayerView.leadingAnchor.constraintEqualToAnchor(innerContainer.leadingAnchor),
                highlightLayerView.trailingAnchor.constraintEqualToAnchor(innerContainer.trailingAnchor),
                highlightLayerView.topAnchor.constraintEqualToAnchor(innerContainer.topAnchor),
                highlightLayerView.bottomAnchor.constraintEqualToAnchor(innerContainer.bottomAnchor),
                imageView.leadingAnchor.constraintEqualToAnchor(innerContainer.leadingAnchor),
                imageView.trailingAnchor.constraintEqualToAnchor(innerContainer.trailingAnchor),
                imageView.topAnchor.constraintEqualToAnchor(innerContainer.topAnchor),
                imageView.bottomAnchor.constraintEqualToAnchor(innerContainer.bottomAnchor),
            ),
        )
        addTrackingArea(
            NSTrackingArea(
                rect = CGRectMake(0.0, 0.0, 0.0, 0.0),
                options = NSTrackingMouseEnteredAndExited or NSTrackingActiveInActiveApp or NSTrackingInVisibleRect,
                owner = this,
                userInfo = null,
            ),
        )
    }

    fun update(
        enabled: Boolean,
        cornerRadius: Double,
        tintColor: NSColor?,
        onClick: () -> Unit,
    ) {
        this.enabledState = enabled
        this.onClick = onClick
        this.alphaValue = if (enabled) 1.0 else 0.45
        if (abs(this.cornerRadius - cornerRadius) > 0.25) {
            this.cornerRadius = cornerRadius
            val glassClass = NSClassFromString("NSGlassEffectView")
            if (glassClass != null && glassView.isKindOfClass(glassClass)) {
                glassView.setValue(NSNumber.numberWithDouble(cornerRadius), forKey = "cornerRadius")
            } else {
                glassView.layer?.cornerRadius = cornerRadius
            }
        }
        val glassClass = NSClassFromString("NSGlassEffectView")
        if (glassClass != null && glassView.isKindOfClass(glassClass)) {
            glassView.setValue(tintColor, forKey = "tintColor")
        }
        updateVisualOverlay()
    }

    fun setSnapshotImage(image: NSImage?) {
        imageView.image = image
    }

    override fun mouseEntered(event: NSEvent) {
        hovered = true
        updateVisualOverlay()
    }

    override fun mouseExited(event: NSEvent) {
        hovered = false
        pressed = false
        updateVisualOverlay()
    }

    override fun mouseDown(event: NSEvent) {
        if (!enabledState) return
        pressed = true
        updateVisualOverlay()
    }

    override fun mouseUp(event: NSEvent) {
        if (!enabledState) return
        val wasPressed = pressed
        pressed = false
        updateVisualOverlay()
        if (wasPressed) {
            val pt = convertPoint(event.locationInWindow, fromView = null)
            val inside = pt.useContents {
                bounds.useContents {
                    x >= 0.0 && y >= 0.0 && x <= size.width && y <= size.height
                }
            }
            if (inside) {
                onClick()
            }
        }
    }

    private fun updateVisualOverlay() {
        val alpha = when {
            !enabledState -> 0.0
            pressed -> 0.14
            hovered -> 0.07
            else -> 0.0
        }
        highlightLayerView.layer?.backgroundColor =
            NSColor.labelColor.colorWithAlphaComponent(alpha).CGColor
    }
}

@Composable
internal fun MacosLiquidGlassButtonHost(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    shape: Shape,
    containerColor: Color,
    contentColor: Color,
    floating: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = ThemeManager.isDarkTheme()
    val density = LocalDensity.current
    if (!isMacosOverlayAvailable()) {
        val fallbackBg = when {
            containerColor != Color.Unspecified && containerColor.alpha > 0.02f ->
                containerColor.copy(alpha = containerColor.alpha.coerceAtLeast(0.88f))
            isDark -> Color(0xD82C2C2E)
            else -> Color(0xEBFFFFFF)
        }
        val borderColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
        Surface(
            modifier = modifier
                .clip(shape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            shape = shape,
            color = fallbackBg,
            contentColor = contentColor,
            border = BorderStroke(0.5.dp, borderColor),
            shadowElevation = if (floating) 6.dp else 0.dp,
        ) {
            Box(contentAlignment = Alignment.Center, content = content)
        }
        return
    }

    val graphicsLayer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val buttonView = remember { MacosGlassButtonView(cornerRadius = 18.0, onClick = onClick) }
    val sizePxState = remember { mutableStateOf(Size.Zero) }
    val tintColor = remember(containerColor) {
        if (containerColor != Color.Unspecified && containerColor.alpha > 0.02f) {
            containerColor.toNSColor()
        } else {
            null
        }
    }

    fun resolveCornerRadiusPt(sizePx: Size): Double {
        if (sizePx.width <= 0f || sizePx.height <= 0f) return 18.0
        val minHalfPt = (minOf(sizePx.width, sizePx.height) / 2f / density.density).toDouble()
        return when (shape) {
            CircleShape -> minHalfPt
            is CornerBasedShape -> {
                val rPx = shape.topStart.toPx(sizePx, density)
                (rPx / density.density).toDouble().coerceIn(0.0, minHalfPt)
            }
            else -> minOf(16.0, minHalfPt)
        }
    }

    SideEffect {
        buttonView.update(
            enabled = enabled,
            cornerRadius = resolveCornerRadiusPt(sizePxState.value),
            tintColor = tintColor,
            onClick = onClick,
        )
    }

    val semanticModifier = modifier.semantics(mergeDescendants = true) {
        role = Role.Button
        if (!enabled) disabled()
        onClick {
            if (enabled) onClick()
            true
        }
    }

    MacosNativeOverlaySlot(
        view = buttonView,
        modifier = semanticModifier,
        floating = floating,
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        sizePxState.value = size
                        graphicsLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        scope.launch {
                            runCatching {
                                val bmp = graphicsLayer.toImageBitmap()
                                val nsImage = bmp.toNSImage(density.density.toDouble())
                                buttonView.setSnapshotImage(nsImage)
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
                content = content,
            )
        }
    }
}

private fun ImageBitmap.toNSImage(scale: Double): NSImage? {
    val skiaBitmap = asSkiaBitmap()
    val width = skiaBitmap.width
    val height = skiaBitmap.height
    if (width <= 0 || height <= 0) return null
    val bytesPerRow = width * 4
    val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
    val pixels = skiaBitmap.readPixels(info, bytesPerRow) ?: return null
    val nsData = pixels.usePinned { pinned ->
        NSData.dataWithBytes(pinned.addressOf(0), pixels.size.toULong())
    }
    val cfData = CFBridgingRetain(nsData) as? CFDataRef ?: return null
    val provider = CGDataProviderCreateWithCFData(cfData)
    CFRelease(cfData)
    if (provider == null) return null
    val colorSpace = CGColorSpaceCreateDeviceRGB()
    val bitmapInfo = CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value or kCGBitmapByteOrder32Big
    val cgImage = CGImageCreate(
        width = width.toULong(),
        height = height.toULong(),
        bitsPerComponent = 8u,
        bitsPerPixel = 32u,
        bytesPerRow = bytesPerRow.toULong(),
        space = colorSpace,
        bitmapInfo = bitmapInfo,
        provider = provider,
        decode = null,
        shouldInterpolate = true,
        intent = CGColorRenderingIntent.kCGRenderingIntentDefault,
    )
    CGDataProviderRelease(provider)
    CGColorSpaceRelease(colorSpace)
    if (cgImage == null) return null
    val safeScale = scale.coerceAtLeast(1.0)
    val nsImage = NSImage(cGImage = cgImage, size = CGSizeMake(width / safeScale, height / safeScale))
    CGImageRelease(cgImage)
    return nsImage
}

internal class MacosSwitchTarget(
    var onCheckedChange: ((Boolean) -> Unit)? = null,
) : NSObject() {
    @ObjCAction
    fun handleToggle(sender: NSSwitch) {
        onCheckedChange?.invoke(sender.state == NSControlStateValueOn)
    }
}

internal class MacosSliderTarget(
    var onValueChange: (Float) -> Unit = {},
    var valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    var steps: Int = 0,
) : NSObject() {
    @ObjCAction
    fun handleSlide(sender: NSSlider) {
        var v = sender.doubleValue.toFloat().coerceIn(valueRange.start, valueRange.endInclusive)
        if (steps > 0) {
            val stepSize = (valueRange.endInclusive - valueRange.start) / (steps + 1)
            if (stepSize > 0f) {
                v = (valueRange.start + ((v - valueRange.start) / stepSize).roundToInt() * stepSize)
                    .coerceIn(valueRange.start, valueRange.endInclusive)
                sender.doubleValue = v.toDouble()
            }
        }
        onValueChange(v)
    }
}

internal class MacosSegmentedTarget(
    var onSelect: (Int) -> Unit = {},
) : NSObject() {
    @ObjCAction
    fun handleSegment(sender: NSSegmentedControl) {
        val index = sender.selectedSegment.toInt()
        if (index >= 0) onSelect(index)
    }
}

internal class MacosPopUpTarget(
    var onSelect: (Int) -> Unit = {},
) : NSObject() {
    @ObjCAction
    fun handleSelect(sender: NSPopUpButton) {
        val index = sender.indexOfSelectedItem.toInt()
        if (index >= 0) onSelect(index)
    }
}

internal fun createNativeSwitch(target: MacosSwitchTarget): NSSwitch =
    NSSwitch(frame = CGRectMake(0.0, 0.0, 38.0, 22.0)).apply {
        this.target = target
        action = NSSelectorFromString("handleToggle:")
    }

internal fun createNativeSlider(target: MacosSliderTarget): NSSlider =
    NSSlider(frame = CGRectMake(0.0, 0.0, 160.0, 24.0)).apply {
        continuous = true
        this.target = target
        action = NSSelectorFromString("handleSlide:")
    }

internal fun createNativeSegmentedControl(
    options: List<String>,
    target: MacosSegmentedTarget,
): NSSegmentedControl = NSSegmentedControl(frame = CGRectMake(0.0, 0.0, 200.0, 28.0)).apply {
    segmentStyle = NSSegmentStyleAutomatic
    segmentCount = options.size.toLong()
    options.forEachIndexed { index, title ->
        setLabel(title, forSegment = index.toLong())
    }
    this.target = target
    action = NSSelectorFromString("handleSegment:")
}

internal fun createNativePopUpButton(
    options: List<String>,
    target: MacosPopUpTarget,
): NSPopUpButton = NSPopUpButton(frame = CGRectMake(0.0, 0.0, 160.0, 28.0), pullsDown = false).apply {
    options.forEach { addItemWithTitle(it) }
    this.target = target
    action = NSSelectorFromString("handleSelect:")
}
