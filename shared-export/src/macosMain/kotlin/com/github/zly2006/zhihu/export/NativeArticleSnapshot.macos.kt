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

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.zly2006.zhihu.export

import com.github.zly2006.zhihu.i18n.DomainStrings
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.CoreGraphics.CGImageRetain
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSNumber
import platform.WebKit.WKSnapshotConfiguration
import platform.WebKit.WKWebView
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal actual fun resizeNativeExportView(webView: WKWebView, width: Int, height: Int) {
    webView.setFrame(CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()))
}

internal actual suspend fun snapshotNativeExportView(
    webView: WKWebView,
    width: Int,
    height: Int,
    outputWidth: Int,
): NativeExportSnapshot = suspendCancellableCoroutine { continuation ->
    val configuration = WKSnapshotConfiguration().apply {
        rect = CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble())
        snapshotWidth = NSNumber(int = outputWidth)
        afterScreenUpdates = true
    }
    webView.takeSnapshotWithConfiguration(configuration) { image, error ->
        if (continuation.isActive) {
            val cgImage = image?.CGImageForProposedRect(null, null, null)
            if (error != null || cgImage == null) {
                continuation.resumeWithException(IllegalStateException(error?.localizedDescription ?: DomainStrings.exportRenderFailed))
            } else {
                val owned = NativeExportSnapshot(checkNotNull(CGImageRetain(cgImage)))
                continuation.resume(owned, onCancellation = { _, value, _ -> value.close() })
            }
        }
    }
}
