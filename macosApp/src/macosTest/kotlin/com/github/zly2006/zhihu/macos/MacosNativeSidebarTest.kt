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

package com.github.zly2006.zhihu.macos

import com.github.zly2006.zhihu.ui.MacosWindowNavigationItem
import com.github.zly2006.zhihu.ui.components.macosAppearance
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.toKString
import kotlinx.cinterop.useContents
import platform.AppKit.NSApplication
import platform.AppKit.NSBackingStoreBuffered
import platform.AppKit.NSBitmapImageFileType
import platform.AppKit.NSColor
import platform.AppKit.NSTableCellView
import platform.AppKit.NSTableViewStyle.NSTableViewStyleSourceList
import platform.AppKit.NSView
import platform.AppKit.NSWindow
import platform.AppKit.NSWindowStyleMaskClosable
import platform.AppKit.NSWindowStyleMaskFullSizeContentView
import platform.AppKit.NSWindowStyleMaskMiniaturizable
import platform.AppKit.NSWindowStyleMaskResizable
import platform.AppKit.NSWindowStyleMaskTitled
import platform.AppKit.representationUsingType
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSMakePoint
import platform.Foundation.NSMakeSize
import platform.Foundation.writeToFile
import platform.posix.getenv
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MacosNativeSidebarTest {
    @Test
    fun dataSourceCanQueryControllerDuringConstruction() = autoreleasepool {
        val controller = MacosNativeSidebarController(NSWindow())

        assertEquals(
            0L,
            controller.outlineView(
                outlineView = controller.outlineView,
                numberOfChildrenOfItem = null,
            ),
        )
    }

    @Test
    fun attachesNativeSplitViewControllerAndPassesDetailHitsToComposeView() = autoreleasepool {
        NSApplication.sharedApplication()
        val window = NSWindow(
            contentRect = CGRectMake(0.0, 0.0, 1000.0, 680.0),
            styleMask = NSWindowStyleMaskTitled or
                NSWindowStyleMaskClosable or
                NSWindowStyleMaskMiniaturizable or
                NSWindowStyleMaskResizable,
            backing = NSBackingStoreBuffered,
            defer = false,
        )
        val composeView = NSView(frame = CGRectMake(0.0, 0.0, 1000.0, 680.0))
        window.contentView = composeView
        window.appearance = macosAppearance(isDark = true)
        window.backgroundColor = NSColor.colorWithSRGBRed(0.11, 0.11, 0.12, 1.0)

        var lastSidebarInset = -1.0
        var lastTopSafeInset = -1.0
        val clicks = mutableListOf<String>()
        val controller = MacosNativeSidebarController(
            window = window,
            onLayoutChanged = { left, top ->
                lastSidebarInset = left
                lastTopSafeInset = top
            },
        )
        val items = listOf(
            MacosWindowNavigationItem("home", "首页", "house", "内容", selected = true) { clicks += "home" },
            MacosWindowNavigationItem("follow", "关注", "person.2", "内容", selected = false) { clicks += "follow" },
            MacosWindowNavigationItem("history", "历史", "clock", "我的", selected = false) { clicks += "history" },
            MacosWindowNavigationItem("account", "账号", "person.crop.circle", "我的", selected = false) { clicks += "account" },
        )

        controller.setAppearance(isDark = true)
        controller.update(items)
        controller.attach()
        window.setContentSize(NSMakeSize(1000.0, 680.0))
        controller.refreshLayoutMetrics()

        assertTrue((window.styleMask and NSWindowStyleMaskFullSizeContentView) != 0uL)
        assertEquals(controller.splitViewController, window.contentViewController)
        assertEquals(NSTableViewStyleSourceList, controller.outlineView.style)
        assertEquals(2L, controller.outlineView(controller.outlineView, numberOfChildrenOfItem = null))

        // Compose view must stay full-window at origin (0, 0) so window-space pointer coords stay exact.
        composeView.frame.useContents {
            assertEquals(0.0, origin.x)
            assertEquals(0.0, origin.y)
            assertEquals(1000.0, size.width)
            assertEquals(680.0, size.height)
        }
        assertTrue(lastSidebarInset >= 180.0, "Expected expanded sidebar inset >= 180, got $lastSidebarInset")
        assertTrue(lastTopSafeInset >= 24.0, "Expected top safe inset >= 24, got $lastTopSafeInset")

        // Clicks in detail area must pass through splitView directly to composeView.
        val detailHit = controller.splitViewController.view.hitTest(NSMakePoint(600.0, 300.0))
        assertEquals(composeView, detailHit)

        // Cells must render cleanly with imageView & textField and zero callback echo on sync.
        val firstSection = controller.outlineView(controller.outlineView, child = 0L, ofItem = null)
        assertTrue(controller.outlineView(controller.outlineView, isGroupItem = firstSection))
        assertFalse(controller.outlineView(controller.outlineView, shouldSelectItem = firstSection))
        assertFalse(controller.outlineView(controller.outlineView, shouldShowOutlineCellForItem = firstSection))

        val firstItem = controller.outlineView(controller.outlineView, child = 0L, ofItem = firstSection)
        val itemCell = controller.outlineView(controller.outlineView, viewForTableColumn = null, item = firstItem)
        assertTrue(itemCell is NSTableCellView)
        assertNotNull(itemCell.imageView)
        assertNotNull(itemCell.textField)
        assertEquals(emptyList(), clicks)

        // Collapsing sidebar via native NSSplitViewItem must shrink inset back to 0.
        controller.sidebarSplitViewItem.collapsed = true
        controller.refreshLayoutMetrics()
        assertEquals(0.0, lastSidebarInset)

        controller.detach()
        assertEquals(composeView, window.contentView)
    }

    @Test
    fun rendersSourceListSnapshotsWhenRequested() = autoreleasepool {
        val outputDir = getenv("ZHU_MACOS_SIDEBAR_SNAPSHOT_DIR")?.toKString() ?: return@autoreleasepool
        NSApplication.sharedApplication()
        listOf(false to "macos_sidebar_light.png", true to "macos_sidebar_dark.png").forEach { (isDark, fileName) ->
            val window = NSWindow(
                contentRect = CGRectMake(0.0, 0.0, 1000.0, 620.0),
                styleMask = NSWindowStyleMaskTitled or
                    NSWindowStyleMaskClosable or
                    NSWindowStyleMaskMiniaturizable or
                    NSWindowStyleMaskResizable,
                backing = NSBackingStoreBuffered,
                defer = false,
            )
            window.appearance = macosAppearance(isDark)
            window.backgroundColor = if (isDark) {
                NSColor.colorWithSRGBRed(0.11, 0.11, 0.12, 1.0)
            } else {
                NSColor.colorWithSRGBRed(0.96, 0.96, 0.98, 1.0)
            }
            val composeView = NSView(frame = CGRectMake(0.0, 0.0, 1000.0, 620.0))
            window.contentView = composeView

            val controller = MacosNativeSidebarController(window)
            val items = listOf(
                MacosWindowNavigationItem("home", "首页", "house", "内容", selected = true) {},
                MacosWindowNavigationItem("follow", "关注", "person.2", "内容", selected = false) {},
                MacosWindowNavigationItem("hotlist", "热榜", "flame", "内容", selected = false) {},
                MacosWindowNavigationItem("daily", "日报", "newspaper", "内容", selected = false) {},
                MacosWindowNavigationItem("history", "历史", "clock", "我的", selected = false) {},
                MacosWindowNavigationItem("collections", "收藏", "bookmark", "我的", selected = false) {},
                MacosWindowNavigationItem("account", "账号", "person.crop.circle", "我的", selected = false) {},
            )
            controller.setAppearance(isDark)
            controller.update(items)
            controller.attach()
            window.setContentSize(NSMakeSize(1000.0, 620.0))
            controller.refreshLayoutMetrics()

            val targetView = controller.outlineView
            targetView.wantsLayer = true
            targetView.layer?.backgroundColor = if (isDark) {
                NSColor.colorWithSRGBRed(0.16, 0.16, 0.18, 1.0).CGColor
            } else {
                NSColor.colorWithSRGBRed(0.95, 0.95, 0.97, 1.0).CGColor
            }
            val rep = targetView.bitmapImageRepForCachingDisplayInRect(targetView.bounds)
            assertNotNull(rep)
            targetView.cacheDisplayInRect(targetView.bounds, toBitmapImageRep = rep)
            val pngData = rep.representationUsingType(
                NSBitmapImageFileType.NSBitmapImageFileTypePNG,
                properties = emptyMap<Any?, Any>(),
            )
            assertNotNull(pngData)
            assertTrue(pngData.writeToFile("$outputDir/$fileName", atomically = true))
            controller.detach()
        }
    }
}
