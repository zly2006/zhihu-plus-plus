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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.account.CommentSender
import com.github.zly2006.zhihu.viewmodel.comment.CommentImageAttachment
import com.github.zly2006.zhihu.viewmodel.comment.CommentMention
import com.github.zly2006.zhihu.viewmodel.comment.CommentSticker

internal class CommentComposerAttachments {
    var images by mutableStateOf<List<CommentImageAttachment>>(emptyList())
    var stickers by mutableStateOf<List<CommentSticker>>(emptyList())
    var mentions by mutableStateOf<List<CommentMention>>(emptyList())
    var uploadingImage by mutableStateOf(false)
    var sender by mutableStateOf<CommentSender?>(null)
    var syncOnce by mutableStateOf(false)

    fun clearAfterSend(submittedStickers: List<CommentSticker>, remainingText: CharSequence) {
        // 发送期间禁止上传图片，但仍允许在表情面板选另一张贴纸。
        images = emptyList()
        if (stickers == submittedStickers) stickers = emptyList()
        mentions = if (remainingText.isEmpty()) emptyList() else mentions.filter { "@${it.name} " in remainingText }
        syncOnce = false
    }
}
