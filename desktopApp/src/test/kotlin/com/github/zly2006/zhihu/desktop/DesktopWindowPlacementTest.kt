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

package com.github.zly2006.zhihu.desktop

import java.awt.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopWindowPlacementTest {
    @Test
    fun encodeAndDecodeRoundTrip() {
        val placement = SavedWindowPlacement(x = 120, y = 80, width = 1280, height = 800, maximized = true)
        assertEquals(placement, decodeDesktopWindowPlacement(encodeDesktopWindowPlacement(placement)))
        assertNull(decodeDesktopWindowPlacement("120,80,0,800,false"))
        assertNull(decodeDesktopWindowPlacement("invalid"))
    }

    @Test
    fun fitToScreensKeepsVisibleBoundsAndClampsOffscreen() {
        val primary = Rectangle(0, 0, 1920, 1080)
        assertEquals(
            Rectangle(100, 100, 1200, 800),
            fitToScreens(Rectangle(100, 100, 1200, 800), listOf(primary)),
        )
        assertEquals(
            Rectangle(720, 280, 1200, 800),
            fitToScreens(Rectangle(2500, 1500, 1200, 800), listOf(primary)),
        )
    }
}
