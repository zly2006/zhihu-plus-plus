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

package com.github.zly2006.zhihu.macos

import kotlinx.cinterop.CValue
import kotlinx.cinterop.useContents
import platform.AppKit.NSScreen
import platform.AppKit.NSWindow
import platform.AppKit.NSWindowStyleMaskFullScreen
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSUserDefaults
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

private const val MAIN_WINDOW_PLACEMENT_KEY = "ZhihuPlus.MainWindowPlacement"

/** 主窗口使用 AppKit 的逻辑坐标，记录不进入应用设置同步。 */
internal class MacosWindowPlacement {
    private val defaults = NSUserDefaults.standardUserDefaults
    private var saved = decodePlacement(defaults.stringForKey(MAIN_WINDOW_PLACEMENT_KEY))
    private var normalBounds = saved?.bounds
    private var captureQueued = false
    private var inFullScreen = false

    fun restore(window: NSWindow) {
        val placement = saved ?: return
        val workAreas = NSScreen.screens
            .filterIsInstance<NSScreen>()
            .map { it.visibleFrame.toBounds() }
            .filter { it.isValid }
        val bounds = placement.bounds.fitToScreens(workAreas) ?: return
        normalBounds = bounds
        window.setFrame(CGRectMake(bounds.x, bounds.y, bounds.width, bounds.height), display = false)
        if (placement.zoomed && !window.zoomed) window.zoom(null)
    }

    fun scheduleCapture(window: NSWindow) {
        if (captureQueued) return
        captureQueued = true
        dispatch_async(dispatch_get_main_queue()) {
            captureQueued = false
            capture(window)
        }
    }

    fun willEnterFullScreen(window: NSWindow) {
        capture(window)
        inFullScreen = true
    }

    fun didLeaveOrFailFullScreen(window: NSWindow) {
        inFullScreen = false
        scheduleCapture(window)
    }

    fun capture(window: NSWindow) {
        if (inFullScreen ||
            window.miniaturized ||
            (window.styleMask and NSWindowStyleMaskFullScreen) != 0uL
        ) {
            return
        }
        val zoomed = window.zoomed
        val bounds = if (zoomed) normalBounds ?: return else window.frame.toBounds()
        if (!bounds.isValid) return
        normalBounds = bounds
        val placement = SavedMacosWindowPlacement(bounds, zoomed)
        if (placement == saved) return
        defaults.setObject("${bounds.x},${bounds.y},${bounds.width},${bounds.height},$zoomed", forKey = MAIN_WINDOW_PLACEMENT_KEY)
        saved = placement
    }
}

private data class MacosWindowBounds(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
) {
    val isValid: Boolean
        get() = x.isFinite() && y.isFinite() && width.isFinite() && height.isFinite() && width > 0.0 && height > 0.0

    private fun overlapArea(screen: MacosWindowBounds): Double =
        (minOf(x + width, screen.x + screen.width) - maxOf(x, screen.x)).coerceAtLeast(0.0) *
            (minOf(y + height, screen.y + screen.height) - maxOf(y, screen.y)).coerceAtLeast(0.0)

    fun fitToScreens(workAreas: List<MacosWindowBounds>): MacosWindowBounds? {
        val primary = workAreas.firstOrNull() ?: return null
        val intersecting = workAreas.maxByOrNull(::overlapArea)?.takeIf { overlapArea(it) > 0.0 }
        val screen = intersecting ?: primary
        val fittedWidth = minOf(width, screen.width)
        val fittedHeight = minOf(height, screen.height)
        return MacosWindowBounds(
            x = if (intersecting == null) {
                screen.x + (screen.width - fittedWidth) / 2
            } else {
                x.coerceIn(screen.x, screen.x + (screen.width - fittedWidth))
            },
            y = if (intersecting == null) {
                screen.y + (screen.height - fittedHeight) / 2
            } else {
                y.coerceIn(screen.y, screen.y + (screen.height - fittedHeight))
            },
            width = fittedWidth,
            height = fittedHeight,
        )
    }
}

private fun CValue<CGRect>.toBounds(): MacosWindowBounds = useContents {
    MacosWindowBounds(origin.x, origin.y, size.width, size.height)
}

private data class SavedMacosWindowPlacement(
    val bounds: MacosWindowBounds,
    val zoomed: Boolean,
)

private fun decodePlacement(value: String?): SavedMacosWindowPlacement? {
    val fields = value?.split(',') ?: return null
    if (fields.size != 5) return null
    val bounds = MacosWindowBounds(
        x = fields[0].toDoubleOrNull() ?: return null,
        y = fields[1].toDoubleOrNull() ?: return null,
        width = fields[2].toDoubleOrNull() ?: return null,
        height = fields[3].toDoubleOrNull() ?: return null,
    )
    if (!bounds.isValid) return null
    return SavedMacosWindowPlacement(bounds, fields[4].toBooleanStrictOrNull() ?: return null)
}
