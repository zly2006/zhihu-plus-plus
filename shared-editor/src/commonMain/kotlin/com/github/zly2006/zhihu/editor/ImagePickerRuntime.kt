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

package com.github.zly2006.zhihu.editor

import androidx.compose.runtime.Composable

/** 在原账号的上传协程中读取所选图片。已取得字节的宿主可以直接传入内容。 */
class PickedImage(
    private val readContent: suspend () -> Content,
) {
    data class Content(
        val bytes: ByteArray,
        val mimeType: String?,
        val fileName: String?,
    )

    constructor(bytes: ByteArray, mimeType: String?, fileName: String?) : this({ Content(bytes, mimeType, fileName) })

    suspend fun read(): Content = readContent()
}

fun interface ImagePickerLauncher {
    fun launch()
}

@Composable
expect fun rememberImagePickerLauncher(onPicked: (PickedImage) -> Unit): ImagePickerLauncher
