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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.zly2006.zhihu.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.github.zly2006.zhihu.i18n.PlatformStrings
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AppKit.NSApplication
import platform.AppKit.NSView
import platform.CoreGraphics.CGRectGetMaxY
import platform.CoreGraphics.CGRectGetMinX
import platform.CoreGraphics.CGRectMake

@Composable
internal actual fun AppleQrCameraPreview(session: AVCaptureSession, modifier: Modifier) {
    val window = remember(session) { NSApplication.sharedApplication.keyWindow ?: NSApplication.sharedApplication.mainWindow }
    val parent = window?.contentView
    if (window == null || parent == null) {
        Box(modifier) { Text(PlatformStrings.scanQrCameraUnavailable) }
        return
    }
    val preview = remember(session) { AVCaptureVideoPreviewLayer.layerWithSession(session).apply { videoGravity = AVLayerVideoGravityResizeAspectFill } }
    val view = remember(session) {
        NSView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)).apply {
            wantsLayer = true
            layer = preview
        }
    }
    DisposableEffect(parent, view) {
        parent.addSubview(view)
        onDispose {
            preview.session = null
            view.removeFromSuperview()
        }
    }
    Spacer(
        modifier.onGloballyPositioned { coordinates ->
            val rect = coordinates.boundsInWindow()
            val scale = window.backingScaleFactor
            view.setFrame(
                CGRectMake(
                    CGRectGetMinX(parent.bounds) + rect.left / scale,
                    CGRectGetMaxY(parent.bounds) - rect.bottom / scale,
                    rect.width / scale,
                    rect.height / scale,
                ),
            )
        },
    )
}
