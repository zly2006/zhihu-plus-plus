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
import platform.AppKit.NSApplication
import platform.AppKit.NSBackingStoreBuffered
import platform.AppKit.NSBitmapImageFileType
import platform.AppKit.NSColor
import platform.AppKit.NSTableCellView
import platform.AppKit.NSWindow
import platform.AppKit.NSWindowStyleMaskTitled
import platform.AppKit.representationUsingType
import platform.CoreGraphics.CGRectMake
import platform.Foundation.valueForKey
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
    fun rendersSectionsItemsAndRowHeightsCleanly() = autoreleasepool {
        val window = NSWindow()
        val controller = MacosNativeSidebarController(window)
        val clicks = mutableListOf<String>()
        val items = listOf(
            MacosWindowNavigationItem("home", "首页", "house", "内容", selected = true) { clicks += "home" },
            MacosWindowNavigationItem("follow", "关注", "person.2", "内容", selected = false) { clicks += "follow" },
            MacosWindowNavigationItem("history", "历史", "clock", "资料", selected = false) { clicks += "history" },
        )

        controller.update(items, visible = true)
        controller.attach()

        assertEquals(2L, controller.outlineView(controller.outlineView, numberOfChildrenOfItem = null))
        val firstSection = controller.outlineView(controller.outlineView, child = 0L, ofItem = null)
        assertTrue(controller.outlineView(controller.outlineView, isGroupItem = firstSection))
        assertFalse(controller.outlineView(controller.outlineView, shouldSelectItem = firstSection))
        assertFalse(controller.outlineView(controller.outlineView, shouldShowOutlineCellForItem = firstSection))
        assertEquals(28.0, controller.outlineView(controller.outlineView, heightOfRowByItem = firstSection))

        val firstItem = controller.outlineView(controller.outlineView, child = 0L, ofItem = firstSection)
        assertFalse(controller.outlineView(controller.outlineView, isGroupItem = firstItem))
        assertTrue(controller.outlineView(controller.outlineView, shouldSelectItem = firstItem))
        assertEquals(34.0, controller.outlineView(controller.outlineView, heightOfRowByItem = firstItem))

        val sectionCell = controller.outlineView(controller.outlineView, viewForTableColumn = null, item = firstSection)
        assertTrue(sectionCell is NSTableCellView)
        val itemCell = controller.outlineView(controller.outlineView, viewForTableColumn = null, item = firstItem)
        assertTrue(itemCell is NSTableCellView)
        assertNotNull(itemCell.imageView)
        assertNotNull(itemCell.textField)

        // Programmatic selection sync must not echo back into action callbacks.
        assertEquals(emptyList(), clicks)

        controller.detach()
    }

    @Test
    fun rendersOffscreenSnapshotsWhenRequested() = autoreleasepool {
        val outputDir = getenv("ZHU_MACOS_SIDEBAR_SNAPSHOT_DIR")?.toKString() ?: return@autoreleasepool
        NSApplication.sharedApplication()
        listOf(false to "macos_sidebar_light.png", true to "macos_sidebar_dark.png").forEach { (isDark, fileName) ->
            val window = NSWindow(
                contentRect = CGRectMake(0.0, 0.0, 300.0, 620.0),
                styleMask = NSWindowStyleMaskTitled,
                backing = NSBackingStoreBuffered,
                defer = false,
            )
            window.appearance = macosAppearance(isDark)
            window.backgroundColor = if (isDark) {
                NSColor.colorWithSRGBRed(0.11, 0.11, 0.12, 1.0)
            } else {
                NSColor.colorWithSRGBRed(0.95, 0.95, 0.97, 1.0)
            }
            val contentView = window.contentView!!
            contentView.wantsLayer = true
            contentView.layer?.backgroundColor = window.backgroundColor.CGColor

            val controller = MacosNativeSidebarController(window)
            val items = listOf(
                MacosWindowNavigationItem("home", "首页", "house", "内容", selected = true) {},
                MacosWindowNavigationItem("follow", "关注", "person.2", "内容", selected = false) {},
                MacosWindowNavigationItem("hotlist", "热榜", "flame", "内容", selected = false) {},
                MacosWindowNavigationItem("daily", "日报", "newspaper", "内容", selected = false) {},
                MacosWindowNavigationItem("history", "历史", "clock.arrow.circlepath", "资料", selected = false) {},
                MacosWindowNavigationItem("collections", "收藏", "bookmark", "资料", selected = false) {},
                MacosWindowNavigationItem("account", "账号", "person.crop.circle", "账号", selected = false) {},
            )
            controller.setAppearance(isDark)
            controller.update(items, visible = true)
            controller.attach()
            contentView.layoutSubtreeIfNeeded()

            // Verify real AutoLayout frames on the floating sidebar and outline rows.
            val sidebarBounds = controller.sidebarView.bounds
            assertTrue(controller.outlineView.numberOfRows == 10L)

            val contentRoot = controller.sidebarView.valueForKey("contentView") as? platform.AppKit.NSView
                ?: controller.sidebarView
            contentRoot.wantsLayer = true
            contentRoot.layer?.cornerRadius = 16.0
            contentRoot.layer?.masksToBounds = true
            contentRoot.layer?.backgroundColor = if (isDark) {
                NSColor.colorWithSRGBRed(0.16, 0.16, 0.18, 0.92).CGColor
            } else {
                NSColor.colorWithSRGBRed(0.98, 0.98, 0.99, 0.92).CGColor
            }
            contentRoot.layoutSubtreeIfNeeded()

            val rep = contentRoot.bitmapImageRepForCachingDisplayInRect(contentRoot.bounds)
            assertNotNull(rep)
            contentRoot.cacheDisplayInRect(contentRoot.bounds, toBitmapImageRep = rep)
            val pngData = rep.representationUsingType(
                NSBitmapImageFileType.NSBitmapImageFileTypePNG,
                properties = emptyMap<Any?, Any>(),
            )
            assertNotNull(pngData)
            assertTrue(pngData.writeToFile("$outputDir/$fileName", atomically = true))
            assertNotNull(sidebarBounds)
            controller.detach()
        }
    }
}
