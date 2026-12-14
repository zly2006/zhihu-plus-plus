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
import com.github.zly2006.zhihu.platform.SettingValue
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.desktopSettingsStore
import java.awt.EventQueue
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowStateListener
import javax.swing.Timer

/** JVM 桌面主窗的采样、延迟写入与退出写入均在 EDT 上串行执行。 */
internal class DesktopWindowPlacement(
    private val store: SettingsStore = desktopSettingsStore("desktop-window.properties"),
) {
    private var lastSaved = try {
        store.snapshot().savedWindowPlacement()
    } catch (_: Exception) {
        null
    }
    private var latest = lastSaved?.let { saved ->
        constrainDesktopWindowBounds(saved.normalBounds, screenWorkAreas())?.let { bounds ->
            saved.copy(normalBounds = bounds)
        }
    }

    val initialState: WindowState? = latest?.let { (bounds, maximized) ->
        WindowState(
            placement = if (maximized) WindowPlacement.Maximized else WindowPlacement.Floating,
            position = WindowPosition(bounds.x.dp, bounds.y.dp),
            size = DpSize(bounds.width.dp, bounds.height.dp),
        )
    }

    private var frame: Frame? = null
    private var readQueued = false
    private var closing = false
    private val saveTimer = Timer(400) {
        if (!closing && frame != null) save()
    }.apply { isRepeats = false }
    private val componentListener = object : ComponentAdapter() {
        override fun componentShown(e: ComponentEvent) = scheduleRead()

        override fun componentMoved(e: ComponentEvent) = scheduleRead()

        override fun componentResized(e: ComponentEvent) = scheduleRead()
    }
    private val stateListener = WindowStateListener { scheduleRead() }

    fun attach(frame: Frame) {
        assert(EventQueue.isDispatchThread())
        this.frame = frame
        frame.addComponentListener(componentListener)
        frame.addWindowStateListener(stateListener)
        scheduleRead()
    }

    fun detach() {
        assert(EventQueue.isDispatchThread())
        saveTimer.stop()
        frame?.removeComponentListener(componentListener)
        frame?.removeWindowStateListener(stateListener)
        frame = null
    }

    fun saveOnClose() {
        assert(EventQueue.isDispatchThread())
        closing = true
        saveTimer.stop()
        frame?.takeIf { it.isShowing }?.let(::readFrame)
        save()
    }

    private fun scheduleRead() {
        if (closing || readQueued) return
        readQueued = true
        // 移动、缩放和状态事件可能分开到达；合并后读取 Frame 的实际状态。
        EventQueue.invokeLater {
            readQueued = false
            val currentFrame = frame
            if (!closing && currentFrame?.isShowing == true) {
                readFrame(currentFrame)
                if (latest != lastSaved) saveTimer.restart()
            }
        }
    }

    private fun readFrame(frame: Frame) {
        val state = frame.extendedState
        when {
            state == Frame.NORMAL -> {
                val bounds = frame.bounds
                if (!bounds.isEmpty) latest = SavedWindowPlacement(bounds, maximized = false)
            }

            state and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH -> {
                latest = latest?.copy(maximized = true)
            }
        }
    }

    private fun save() {
        val placement = latest ?: return
        if (placement == lastSaved) return
        val (bounds, maximized) = placement
        try {
            store.putAll(
                mapOf(
                    "x" to SettingValue.IntValue(bounds.x),
                    "y" to SettingValue.IntValue(bounds.y),
                    "width" to SettingValue.IntValue(bounds.width),
                    "height" to SettingValue.IntValue(bounds.height),
                    "maximized" to SettingValue.BooleanValue(maximized),
                ),
            )
            lastSaved = placement
        } catch (_: Exception) {
            // 不推进已保存状态，后续事件或关闭时仍可重试。
        }
    }
}

private data class SavedWindowPlacement(
    val normalBounds: Rectangle,
    val maximized: Boolean,
)

private fun Map<String, SettingValue>.savedWindowPlacement(): SavedWindowPlacement? {
    fun int(key: String) = (this[key] as? SettingValue.IntValue)?.value
    val bounds = Rectangle(
        int("x") ?: return null,
        int("y") ?: return null,
        int("width") ?: return null,
        int("height") ?: return null,
    )
    if (bounds.isEmpty) return null
    val maximized = (this["maximized"] as? SettingValue.BooleanValue)?.value ?: return null
    return SavedWindowPlacement(bounds, maximized)
}

private fun screenWorkAreas(): List<Rectangle> {
    val environment = GraphicsEnvironment.getLocalGraphicsEnvironment()
    val primary = environment.defaultScreenDevice
    val toolkit = Toolkit.getDefaultToolkit()
    return (listOf(primary) + environment.screenDevices.filter { it != primary }).map { device ->
        val configuration = device.defaultConfiguration
        val bounds = configuration.bounds
        val insets = toolkit.getScreenInsets(configuration)
        Rectangle(
            bounds.x + insets.left,
            bounds.y + insets.top,
            bounds.width - insets.left - insets.right,
            bounds.height - insets.top - insets.bottom,
        )
    }
}

/** 工作区以主屏为首。选重叠最大的屏；完全离屏时回到主屏中央。 */
internal fun constrainDesktopWindowBounds(bounds: Rectangle, workAreas: List<Rectangle>): Rectangle? {
    if (bounds.isEmpty) return null
    var target = workAreas.firstOrNull { !it.isEmpty } ?: return null
    var largestOverlap = 0L
    for (area in workAreas) {
        val overlap = bounds.intersection(area)
        if (overlap.isEmpty) continue
        val size = overlap.width.toLong() * overlap.height
        if (size > largestOverlap) {
            target = area
            largestOverlap = size
        }
    }
    val width = minOf(bounds.width, target.width)
    val height = minOf(bounds.height, target.height)
    val maxX = target.width - width
    val maxY = target.height - height
    return if (largestOverlap == 0L) {
        Rectangle(target.x + maxX / 2, target.y + maxY / 2, width, height)
    } else {
        Rectangle(bounds.x.coerceIn(target.x, target.x + maxX), bounds.y.coerceIn(target.y, target.y + maxY), width, height)
    }
}
