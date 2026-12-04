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

package com.github.zly2006.zhihu.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.em
import com.github.zly2006.zhihu.platform.nativeBundledResourcePath
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.serialization.json.Json
import platform.Foundation.NSFileManager
import org.jetbrains.skia.Image as SkiaImage

@Composable
actual fun rememberCommentEmojiInlineContent(emojiKeys: Set<String>): Map<String, InlineTextContent> =
    remember(emojiKeys) {
        emojiKeys
            .mapNotNull { emojiKey ->
                val imageBytes = nativeEmojiBytesByInlineKey(emojiKey) ?: return@mapNotNull null
                emojiKey to InlineTextContent(
                    placeholder = Placeholder(
                        width = 1.3.em,
                        height = 1.3.em,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                    ),
                ) {
                    val image = remember(imageBytes) {
                        runCatching { SkiaImage.makeFromEncoded(imageBytes).toComposeImageBitmap() }.getOrNull()
                    }
                    image?.let {
                        Image(
                            bitmap = it,
                            contentDescription = emojiKey,
                            modifier = Modifier,
                        )
                    }
                }
            }.toMap()
    }

@Composable
actual fun rememberCommentEmojis(): List<CommentEmoji> = remember {
    nativeEmojiMapping.mapNotNull { (placeholder, fileName) ->
        val inlineKey = "emoji_$fileName"
        nativeEmojiBytesByInlineKey(inlineKey)?.let {
            CommentEmoji(placeholder = placeholder, inlineKey = inlineKey)
        }
    }
}

actual fun commentEmojiInlineKey(placeholder: String): String? =
    nativeEmojiMapping[placeholder]?.let { fileName -> "emoji_$fileName" }

@Composable
actual fun rememberCommentEmojiBitmaps(inlineKeys: Set<String>): Map<String, ImageBitmap> =
    remember(inlineKeys) {
        inlineKeys
            .mapNotNull { inlineKey ->
                val imageBytes = nativeEmojiBytesByInlineKey(inlineKey) ?: return@mapNotNull null
                val bitmap = runCatching { SkiaImage.makeFromEncoded(imageBytes).toComposeImageBitmap() }.getOrNull()
                bitmap?.let { inlineKey to it }
            }.toMap()
    }

actual fun Modifier.commentSelectionWorkaround(): Modifier = this

private val nativeEmojiMapping: Map<String, String> by lazy {
    val mappingPath = nativeBundledResourcePath("misc/emoji_mapping.json") ?: return@lazy emptyMap()
    val mappingBytes = readNativeFileBytes(mappingPath) ?: return@lazy emptyMap()
    runCatching {
        Json.decodeFromString<Map<String, String>>(mappingBytes.decodeToString())
    }.getOrDefault(emptyMap())
}

private fun nativeEmojiBytesByInlineKey(emojiKey: String): ByteArray? {
    val fileName = emojiKey.removePrefix("emoji_")
    val imagePath = nativeBundledResourcePath("misc/emojis/$fileName") ?: return null
    return readNativeFileBytes(imagePath)
}

@OptIn(ExperimentalForeignApi::class)
private fun readNativeFileBytes(filePath: String): ByteArray? {
    val data = NSFileManager.defaultManager.contentsAtPath(filePath) ?: return null
    return data.bytes?.reinterpret<ByteVar>()?.readBytes(data.length.toInt())
}
