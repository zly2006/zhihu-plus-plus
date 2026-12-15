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

import android.content.ActivityNotFoundException
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.github.zly2006.zhihu.i18n.EditorStrings
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible

@Composable
actual fun rememberImagePickerLauncher(onPicked: (PickedImage) -> Unit): ImagePickerLauncher {
    val contentResolver = LocalContext.current.contentResolver
    val userMessages = rememberUserMessageSink()

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        onPicked(
            PickedImage {
                val context = currentCoroutineContext()
                runInterruptible(Dispatchers.IO) {
                    val bytes = runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() ?: ByteArray(0)
                    context.ensureActive()
                    if (bytes.isEmpty()) return@runInterruptible PickedImage.Content(bytes, null, null)
                    val mime = runCatching { contentResolver.getType(uri) }.getOrNull()
                    val fileName = runCatching { queryDisplayName(contentResolver.query(uri, null, null, null, null)) }.getOrNull()
                    PickedImage.Content(bytes, mime, fileName)
                }
            },
        )
    }
    return object : ImagePickerLauncher {
        override fun launch() {
            try {
                launcher.launch("image/*")
            } catch (_: ActivityNotFoundException) {
                userMessages.showShortMessage(EditorStrings.imagePickerMissing)
            } catch (_: SecurityException) {
                userMessages.showShortMessage(EditorStrings.imagePickerDenied)
            }
        }
    }
}

private fun queryDisplayName(cursor: Cursor?): String? {
    cursor ?: return null
    cursor.use {
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index < 0) return null
        if (!cursor.moveToFirst()) return null
        return cursor.getString(index)
    }
}
