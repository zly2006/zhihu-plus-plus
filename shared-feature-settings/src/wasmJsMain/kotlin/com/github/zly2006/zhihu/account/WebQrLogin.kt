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

package com.github.zly2006.zhihu.account

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint

/** 在内存中绘制登录二维码，保留四周四个模块的静区。 */
internal fun webQrLoginBitmap(content: String): ImageBitmap {
    val matrix = qrcode(0, "M")
    matrix.addData(content)
    matrix.make()
    val modules = matrix.getModuleCount()
    val size = modules + 8
    val bitmap = ImageBitmap(size, size)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply {
        color = Color.White
        isAntiAlias = false
    }
    canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
    paint.color = Color.Black
    for (y in 0 until modules) {
        for (x in 0 until modules) {
            if (matrix.isDark(y, x)) canvas.drawRect(x + 4f, y + 4f, x + 5f, y + 5f, paint)
        }
    }
    return bitmap
}
