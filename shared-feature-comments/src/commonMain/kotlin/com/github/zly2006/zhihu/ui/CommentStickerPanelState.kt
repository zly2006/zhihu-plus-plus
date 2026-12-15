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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.editor.PickedImage
import com.github.zly2006.zhihu.editor.ZhihuImageUploadSource
import com.github.zly2006.zhihu.editor.uploadZhihuImage
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.comment.CommentSticker
import com.github.zly2006.zhihu.viewmodel.comment.CommentStickerGroup
import com.github.zly2006.zhihu.viewmodel.comment.StickerAlreadyCollectedException
import com.github.zly2006.zhihu.viewmodel.comment.collectCommentSticker
import com.github.zly2006.zhihu.viewmodel.comment.fetchCollectedStickers
import com.github.zly2006.zhihu.viewmodel.comment.fetchGroupStickers
import com.github.zly2006.zhihu.viewmodel.comment.fetchRecommendedStickers
import com.github.zly2006.zhihu.viewmodel.comment.fetchStickerGroups
import com.github.zly2006.zhihu.viewmodel.comment.removeCollectedCommentSticker
import com.github.zly2006.zhihu.viewmodel.comment.uploadCommentSticker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

/** 一个评论账号拥有一份贴纸数据。分组和当前页可独立加载，切换面板只取消对应的读取。 */
internal class CommentStickerPanelState(
    private val paginationEnvironment: PaginationEnvironment,
    private val userMessages: UserMessageSink,
    private val coroutineScope: CoroutineScope,
) {
    var emojiEntry by mutableStateOf<EmojiPanelEntry>(EmojiPanelEntry.Default)
    var collectedStickers by mutableStateOf<List<CommentSticker>>(emptyList())
        private set
    private var recommendations by mutableStateOf<List<CommentSticker>?>(null)
    val recommendedStickers: List<CommentSticker> get() = recommendations.orEmpty()
    var stickerGroups by mutableStateOf<List<CommentStickerGroup>>(emptyList())
        private set
    private val groups = mutableStateMapOf<String, List<CommentSticker>>()
    val groupStickers: List<CommentSticker>
        get() = (emojiEntry as? EmojiPanelEntry.Group)?.let { groups[it.group.id] }.orEmpty()
    private var loadingEntry by mutableStateOf<EmojiPanelEntry?>(null)
    val emojiPanelLoading: Boolean get() = loadingEntry == emojiEntry
    var isUploadingSticker by mutableStateOf(false)
        private set

    suspend fun loadGroups() {
        if (stickerGroups.isNotEmpty()) return
        try {
            stickerGroups = fetchStickerGroups(paginationEnvironment)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            userMessages.showShortMessage(CommentsStrings.stickerGroupsFailed)
        }
    }

    suspend fun loadEntry(entry: EmojiPanelEntry) {
        if (entry == EmojiPanelEntry.Default) return
        if (entry == EmojiPanelEntry.Favorites && recommendations != null) return
        if (entry is EmojiPanelEntry.Group && entry.group.id in groups) return
        loadingEntry = entry
        try {
            when (entry) {
                EmojiPanelEntry.Default -> {}

                EmojiPanelEntry.Favorites -> {
                    supervisorScope {
                        // 推荐失败不应取消自己的收藏，也不能清空已经显示的收藏。
                        val recommended = async { fetchRecommendedStickers(paginationEnvironment).stickers }
                        collectedStickers = fetchCollectedStickers(paginationEnvironment).stickers
                        recommendations = recommended.await()
                    }
                }

                is EmojiPanelEntry.Group -> {
                    val stickers = fetchGroupStickers(paginationEnvironment, entry.group.id)
                    if (stickers.isNotEmpty()) groups[entry.group.id] = stickers
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            userMessages.showShortMessage(if (entry == EmojiPanelEntry.Favorites) CommentsStrings.savedStickersFailed else CommentsStrings.stickersLoadFailed)
        } finally {
            if (loadingEntry == entry) loadingEntry = null
        }
    }

    fun upload(selection: PickedImage) {
        if (isUploadingSticker) return
        isUploadingSticker = true
        coroutineScope.launch {
            try {
                val picked = selection.read()
                val uploaded = uploadZhihuImage(
                    paginationEnvironment,
                    picked.bytes,
                    picked.mimeType,
                    picked.fileName,
                    ZhihuImageUploadSource.Zim,
                )
                val token = uploaded.hash
                    ?: throw IllegalStateException(CommentsStrings.imageTokenMissing)
                val uploadedStickers = uploadCommentSticker(paginationEnvironment, token)
                collectedStickers = (uploadedStickers + collectedStickers).distinctBy { it.id }
                emojiEntry = EmojiPanelEntry.Favorites
                userMessages.showShortMessage(CommentsStrings.stickerUploaded)
            } catch (e: CancellationException) {
                throw e
            } catch (e: StickerAlreadyCollectedException) {
                try {
                    collectedStickers = fetchCollectedStickers(paginationEnvironment).stickers
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    userMessages.showShortMessage(CommentsStrings.refreshStickersFailed)
                }
                emojiEntry = EmojiPanelEntry.Favorites
                userMessages.showShortMessage(CommentsStrings.stickerAlreadySaved)
            } catch (e: Exception) {
                userMessages.showShortMessage(CommentsStrings.stickerUploadFailed(e.message.orEmpty()))
            } finally {
                isUploadingSticker = false
            }
        }
    }

    fun removeCollectedSticker(sticker: CommentSticker) {
        coroutineScope.launch {
            try {
                removeCollectedCommentSticker(
                    paginationEnvironment,
                    sticker.id,
                )
                collectedStickers = collectedStickers - sticker
                userMessages.showShortMessage(CommentsStrings.stickerUnsaved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                userMessages.showShortMessage(CommentsStrings.unsaveStickerFailed(e.message.orEmpty()))
            }
        }
    }

    fun collectSticker(sticker: CommentSticker) {
        coroutineScope.launch {
            try {
                collectCommentSticker(paginationEnvironment, sticker.id)
                recommendations = recommendedStickers.filterNot { it.id == sticker.id }
                collectedStickers = (
                    listOf(sticker.copy(collected = true)) +
                        collectedStickers
                ).distinctBy { it.id }
                userMessages.showShortMessage(CommentsStrings.stickerSaved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                userMessages.showShortMessage(CommentsStrings.saveStickerFailed(e.message.orEmpty()))
            }
        }
    }
}
