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

package com.github.zly2006.zhihu.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.uikit.LocalUIViewController
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.ui.components.IosLiquidGlassFactory
import com.github.zly2006.zhihu.ui.components.iosUserInterfaceStyle
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import kotlinx.io.RawSource
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import platform.CoreGraphics.CGAffineTransformIdentity
import platform.CoreGraphics.CGAffineTransformMakeScale
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIFont
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerDelegateProtocol
import platform.UIKit.UIGestureRecognizerStateBegan
import platform.UIKit.UIGestureRecognizerStateCancelled
import platform.UIKit.UIGestureRecognizerStateChanged
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UIGestureRecognizerStateFailed
import platform.UIKit.UILabel
import platform.UIKit.UIPanGestureRecognizer
import platform.UIKit.UIPasteboard
import platform.UIKit.UIView
import platform.UIKit.UIVisualEffectView
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeData
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_SEC
import platform.darwin.NSObject
import platform.darwin.dispatch_after
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

internal actual val nativeIsDesktop: Boolean = false

actual val platformName: String = "iOS"

actual val isAigcVoteSupported: Boolean = false

@Composable
@OptIn(ExperimentalForeignApi::class)
actual fun rememberExternalUrlOpener(): ExternalUrlOpener = remember {
    object : ExternalUrlOpener {
        override fun invoke(url: String) {
            NSURL.URLWithString(url)?.let(UIApplication.sharedApplication::openURL)
        }
    }
}

@Composable
actual fun rememberWebViewUrlOpener(): WebViewUrlOpener = remember {
    object : WebViewUrlOpener {
        override fun invoke(url: String) {
            NSURL.URLWithString(url)?.let(UIApplication.sharedApplication::openURL)
        }
    }
}

@Composable
actual fun rememberImageGalleryOpener(): ImageGalleryOpener {
    val openExternalUrl = rememberExternalUrlOpener()
    return remember(openExternalUrl) {
        object : ImageGalleryOpener {
            override fun invoke(urls: List<String>, initialIndex: Int) {
                if (urls.isNotEmpty()) {
                    openExternalUrl(urls[initialIndex.coerceIn(0, urls.lastIndex)])
                }
            }
        }
    }
}

internal actual fun copyNativePlainText(text: String) {
    UIPasteboard.generalPasteboard.string = text
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun nativeAccountFilePath(): String = "${nativeAppPrivateDirectoryPath()}/account.json"

@OptIn(ExperimentalForeignApi::class)
internal actual fun nativeAppPrivateDirectoryPath(): String {
    val urls = NSFileManager.defaultManager.URLsForDirectory(NSDocumentDirectory, NSUserDomainMask)
    return (urls.firstOrNull() as? NSURL)?.path ?: NSTemporaryDirectory()
}

internal actual fun nativeDownloadsDirectoryPath(): String = "${nativeAppPrivateDirectoryPath()}/Downloads"

@Composable
@OptIn(ExperimentalForeignApi::class)
internal actual fun rememberFilePicker(
    title: String,
    mimeTypes: List<String>,
    extensions: List<String>,
    onPicked: (() -> Pair<String, RawSource>) -> Unit,
): () -> Unit {
    val host = LocalUIViewController.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    var activePicker by remember { mutableStateOf<UIDocumentPickerViewController?>(null) }
    val delegate = remember {
        object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                activePicker = null
                val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
                currentOnPicked {
                    val file = Path(checkNotNull(url.path))
                    val source = SystemFileSystem.source(file)
                    // Copy mode gives an app-owned temporary file, never the provider's original.
                    (url.lastPathComponent ?: "所选文件") to object : RawSource by source {
                        override fun close() {
                            try {
                                source.close()
                            } finally {
                                runCatching { SystemFileSystem.delete(file, mustExist = false) }
                            }
                        }
                    }
                }
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                activePicker = null
            }
        }
    }
    DisposableEffect(host) {
        onDispose {
            activePicker?.delegate = null
            activePicker?.dismissViewControllerAnimated(false, completion = null)
            activePicker = null
        }
    }
    return {
        if (activePicker == null) {
            val types = extensions
                .mapNotNull { UTType.typeWithFilenameExtension(it) }
                .ifEmpty { mimeTypes.mapNotNull { UTType.typeWithMIMEType(it) } }
                .ifEmpty { listOf(UTTypeData) }
            val picker = UIDocumentPickerViewController(forOpeningContentTypes = types, asCopy = true)
            picker.title = title
            picker.allowsMultipleSelection = false
            picker.shouldShowFileExtensions = true
            picker.delegate = delegate
            activePicker = picker
            host.presentViewController(picker, animated = true, completion = null)
        }
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosEdgePanTarget(
    private val onSwipeEdge: (Int) -> Unit,
    private val onProgress: (Float) -> Unit,
    private val onBack: () -> Unit,
    private val onCancel: () -> Unit,
) : NSObject(),
    UIGestureRecognizerDelegateProtocol {
    override fun gestureRecognizerShouldBegin(gestureRecognizer: UIGestureRecognizer): Boolean {
        val pan = gestureRecognizer as? UIPanGestureRecognizer ?: return false
        val view = pan.view ?: return false
        val startX = pan.locationInView(view).useContents { x }
        if (startX > 32.0) return false
        val velocity = pan.velocityInView(view)
        val vx = velocity.useContents { x }
        val vy = velocity.useContents { y }
        return vx > 0.0 && kotlin.math.abs(vx) > kotlin.math.abs(vy)
    }

    override fun gestureRecognizer(
        gestureRecognizer: UIGestureRecognizer,
        shouldBeRequiredToFailByGestureRecognizer: UIGestureRecognizer,
    ): Boolean = true

    @ObjCAction
    fun handleEdgePan(recognizer: UIPanGestureRecognizer) {
        val view = recognizer.view ?: return
        val width = view.bounds.useContents { size.width }.coerceAtLeast(1.0)
        val translationX = recognizer.translationInView(view).useContents { x }
        val progress = (translationX / width).toFloat().coerceIn(0f, 1f)
        when (recognizer.state) {
            UIGestureRecognizerStateBegan -> {
                onSwipeEdge(0)
                onProgress(progress)
            }
            UIGestureRecognizerStateChanged -> {
                onProgress(progress)
            }
            UIGestureRecognizerStateEnded -> {
                val velocityX = recognizer.velocityInView(view).useContents { x }
                if (progress > 0.35f || velocityX > 500.0) {
                    onBack()
                } else {
                    onCancel()
                }
            }
            UIGestureRecognizerStateCancelled, UIGestureRecognizerStateFailed -> {
                onCancel()
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun PlatformNativePredictiveBackHandler(
    enabled: Boolean,
    onProgress: (Float) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit,
    onSwipeEdge: (Int) -> Unit,
) {
    val controller = LocalUIViewController.current
    val currentOnProgress by rememberUpdatedState(onProgress)
    val currentOnCancel by rememberUpdatedState(onCancel)
    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnSwipeEdge by rememberUpdatedState(onSwipeEdge)
    val target = remember {
        IosEdgePanTarget(
            onSwipeEdge = { currentOnSwipeEdge(it) },
            onProgress = { currentOnProgress(it) },
            onBack = { currentOnBack() },
            onCancel = { currentOnCancel() },
        )
    }
    val recognizer = remember {
        UIPanGestureRecognizer(
            target = target,
            action = NSSelectorFromString("handleEdgePan:"),
        ).apply {
            cancelsTouchesInView = true
            delegate = target
            this.enabled = enabled
        }
    }
    SideEffect {
        recognizer.enabled = enabled
    }
    DisposableEffect(controller, recognizer) {
        val hostView = controller.parentViewController?.view ?: controller.view
        hostView.addGestureRecognizer(recognizer)
        onDispose {
            hostView.removeGestureRecognizer(recognizer)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun showIosGlassToast(hostView: UIView, message: String, isDark: Boolean) {
    dispatch_async(dispatch_get_main_queue()) {
        val hud = UIVisualEffectView(
            effect = IosLiquidGlassFactory.createEffect(interactive = false, tintColor = null),
        ).apply {
            translatesAutoresizingMaskIntoConstraints = false
            overrideUserInterfaceStyle = iosUserInterfaceStyle(isDark)
            clipsToBounds = true
            layer.cornerRadius = 20.0
            alpha = 0.0
            setTransform(CGAffineTransformMakeScale(0.92, 0.92))
            setUserInteractionEnabled(false)
        }
        val label = UILabel().apply {
            translatesAutoresizingMaskIntoConstraints = false
            text = message
            font = UIFont.systemFontOfSize(14.0)
            textColor = if (isDark) UIColor.whiteColor else UIColor.blackColor
            textAlignment = NSTextAlignmentCenter
            numberOfLines = 2
        }
        hud.contentView.addSubview(label)
        hostView.addSubview(hud)
        NSLayoutConstraint.activateConstraints(
            listOf(
                label.leadingAnchor.constraintEqualToAnchor(hud.contentView.leadingAnchor, constant = 18.0),
                label.trailingAnchor.constraintEqualToAnchor(hud.contentView.trailingAnchor, constant = -18.0),
                label.topAnchor.constraintEqualToAnchor(hud.contentView.topAnchor, constant = 10.0),
                label.bottomAnchor.constraintEqualToAnchor(hud.contentView.bottomAnchor, constant = -10.0),
                hud.centerXAnchor.constraintEqualToAnchor(hostView.centerXAnchor),
                hud.topAnchor.constraintEqualToAnchor(hostView.safeAreaLayoutGuide.topAnchor, constant = 12.0),
                hud.widthAnchor.constraintLessThanOrEqualToAnchor(hostView.widthAnchor, constant = -48.0),
            ),
        )
        UIView.animateWithDuration(0.22) {
            hud.alpha = 1.0
            hud.setTransform(CGAffineTransformIdentity.readValue())
        }
        val dismissTime = dispatch_time(DISPATCH_TIME_NOW, (1.8 * NSEC_PER_SEC.toDouble()).toLong())
        dispatch_after(dismissTime, dispatch_get_main_queue()) {
            UIView.animateWithDuration(
                duration = 0.25,
                animations = { hud.alpha = 0.0 },
                completion = { hud.removeFromSuperview() },
            )
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberUserMessageSink(): UserMessageSink {
    val controller = LocalUIViewController.current
    val isDark by rememberUpdatedState(ThemeManager.isDarkTheme())
    return remember(controller) {
        object : UserMessageSink {
            override fun showShortMessage(message: String) {
                val hostView = controller.view.window ?: controller.parentViewController?.view ?: controller.view
                showIosGlassToast(hostView, message, isDark = isDark)
            }
        }
    }
}

internal actual val platformBottomBarItemLimit: Int? = 5
