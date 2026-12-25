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

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.desktopSettingsStore
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import kotlin.math.roundToInt

private const val DESKTOP_WINDOW_PLACEMENT_KEY = "desktopWindowPlacement"

internal data class SavedWindowPlacement(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val maximized: Boolean,
)

internal fun encodeDesktopWindowPlacement(placement: SavedWindowPlacement): String =
    "${placement.x},${placement.y},${placement.width},${placement.height},${placement.maximized}"

internal fun decodeDesktopWindowPlacement(raw: String?): SavedWindowPlacement? {
    val fields = raw?.split(',') ?: return null
    if (fields.size != 5) return null
    val x = fields[0].toIntOrNull() ?: return null
    val y = fields[1].toIntOrNull() ?: return null
    val width = fields[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
    val height = fields[3].toIntOrNull()?.takeIf { it > 0 } ?: return null
    val maximized = fields[4].toBooleanStrictOrNull() ?: return null
    return SavedWindowPlacement(x, y, width, height, maximized)
}

internal fun loadDesktopWindowState(
    store: SettingsStore = desktopSettingsStore(),
    screenBounds: List<Rectangle> = availableScreenBounds(),
): WindowState {
    val saved = runCatching { decodeDesktopWindowPlacement(store.getStringOrNull(DESKTOP_WINDOW_PLACEMENT_KEY)) }
        .getOrNull() ?: return WindowState()
    val fitted = fitToScreens(Rectangle(saved.x, saved.y, saved.width, saved.height), screenBounds)
        ?: return WindowState()
    return WindowState(
        placement = if (saved.maximized) WindowPlacement.Maximized else WindowPlacement.Floating,
        position = WindowPosition(fitted.x.dp, fitted.y.dp),
        size = DpSize(fitted.width.dp, fitted.height.dp),
    )
}

internal fun saveDesktopWindowState(
    state: WindowState,
    lastFloatingBounds: Rectangle?,
    store: SettingsStore = desktopSettingsStore(),
) {
    if (state.placement == WindowPlacement.Fullscreen) return
    val bounds = if (state.placement == WindowPlacement.Floating) {
        state.toFloatingRectangleOrNull() ?: lastFloatingBounds
    } else {
        lastFloatingBounds
    } ?: return
    runCatching {
        store.putString(
            DESKTOP_WINDOW_PLACEMENT_KEY,
            encodeDesktopWindowPlacement(
                SavedWindowPlacement(
                    x = bounds.x,
                    y = bounds.y,
                    width = bounds.width,
                    height = bounds.height,
                    maximized = state.placement == WindowPlacement.Maximized,
                ),
            ),
        )
    }
}

internal fun WindowState.toFloatingRectangleOrNull(): Rectangle? {
    if (placement != WindowPlacement.Floating) return null
    val pos = position as? WindowPosition.Absolute ?: return null
    val width = size.width.value.roundToInt()
    val height = size.height.value.roundToInt()
    if (width <= 0 || height <= 0) return null
    return Rectangle(pos.x.value.roundToInt(), pos.y.value.roundToInt(), width, height)
}

private fun availableScreenBounds(): List<Rectangle> = runCatching {
    GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }
}.getOrDefault(emptyList())

internal fun fitToScreens(bounds: Rectangle, screens: List<Rectangle>): Rectangle? {
    if (bounds.isEmpty) return null
    val target = screens.firstOrNull { !it.isEmpty && bounds.intersects(it) }
        ?: screens.firstOrNull { !it.isEmpty }
        ?: return null
    val width = minOf(bounds.width, target.width)
    val height = minOf(bounds.height, target.height)
    return Rectangle(
        bounds.x.coerceIn(target.x, target.x + target.width - width),
        bounds.y.coerceIn(target.y, target.y + target.height - height),
        width,
        height,
    )
}
