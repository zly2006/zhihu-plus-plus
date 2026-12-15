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

import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.util.downloadImageForDelivery
import com.github.zly2006.zhihu.viewmodel.ensureExportAccountActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

internal suspend fun ZhihuAccountClient.downloadDesktopImage(
    url: String,
    directory: File,
    filePrefix: String,
): File = withContext(Dispatchers.IO) {
    ensureExportAccountActive()
    val image = downloadImageForDelivery(httpClient(), url)
    val extension = image.fileExtension
    Files.createDirectories(directory.toPath())
    val temporary = Files.createTempFile(directory.toPath(), ".image-", ".partial")
    try {
        Files.write(temporary, image.bytes)
        currentCoroutineContext().ensureActive()
        val name = "${filePrefix}_${temporary.fileName.toString().removePrefix(".image-").removeSuffix(".partial")}.$extension"
        ensureExportAccountActive()
        Files.move(temporary, directory.toPath().resolve(name)).toFile()
    } finally {
        Files.deleteIfExists(temporary)
    }
}
