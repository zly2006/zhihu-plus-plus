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

package com.github.zly2006.zhihu.runtime.platform

import androidx.compose.runtime.Composable
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.io.RawSource
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import platform.AppKit.NSModalResponseOK
import platform.AppKit.NSOpenPanel
import platform.UniformTypeIdentifiers.UTType

@Composable
@OptIn(ExperimentalForeignApi::class)
internal actual fun rememberFilePicker(
    title: String,
    mimeTypes: List<String>,
    extensions: List<String>,
    maxBytes: Int?,
    onPicked: (suspend () -> Pair<String, RawSource>) -> Unit,
): () -> Unit = {
    val panel = NSOpenPanel.openPanel()
    panel.title = title
    panel.canChooseFiles = true
    panel.canChooseDirectories = false
    panel.allowsMultipleSelection = false
    val types = extensions
        .mapNotNull { UTType.typeWithFilenameExtension(it) }
        .ifEmpty { mimeTypes.mapNotNull { UTType.typeWithMIMEType(it) } }
    if (types.isNotEmpty()) {
        panel.allowedContentTypes = types
        panel.allowsOtherFileTypes = false
    }
    if (panel.runModal() == NSModalResponseOK) {
        panel.URL?.path?.let { filePath -> onPicked { filePath.substringAfterLast('/') to SystemFileSystem.source(Path(filePath)) } }
    }
}
