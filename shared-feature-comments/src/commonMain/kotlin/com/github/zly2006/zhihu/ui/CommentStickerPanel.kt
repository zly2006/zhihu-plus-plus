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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.viewmodel.comment.CommentSticker

/** 表情面板内容：默认表情、收藏和各贴纸分组。 */
@Composable
internal fun CommentScreenEmojiPanel(
    panel: CommentStickerPanelState,
    commentEmojis: List<CommentEmoji>,
    emojiInlineContent: Map<String, InlineTextContent>,
    onEmojiClick: (String) -> Unit,
    onStickerClick: (CommentSticker) -> Unit,
    onUpload: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .testTag(COMMENT_EMOJI_PICKER_TAG),
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "default") {
                EmojiPanelChip(
                    selected = panel.emojiEntry == EmojiPanelEntry.Default,
                    label = CommentsStrings.defaultEmojis,
                    onClick = { panel.emojiEntry = EmojiPanelEntry.Default },
                    testTag = COMMENT_EMOJI_TAB_TAG_PREFIX + "default",
                )
            }
            item(key = "favorites") {
                EmojiPanelChip(
                    selected = panel.emojiEntry == EmojiPanelEntry.Favorites,
                    label = CommentsStrings.saved,
                    icon = Icons.Filled.Favorite,
                    onClick = { panel.emojiEntry = EmojiPanelEntry.Favorites },
                    testTag = COMMENT_EMOJI_TAB_TAG_PREFIX + "favorites",
                )
            }
            items(
                items = panel.stickerGroups.filter { !it.isVip && it.type != "emoji" },
                key = { "group_${it.id}" },
            ) { group ->
                EmojiPanelChip(
                    selected = (panel.emojiEntry as? EmojiPanelEntry.Group)
                        ?.group
                        ?.id == group.id,
                    label = group.title.ifBlank { CommentsStrings.sticker },
                    onClick = { panel.emojiEntry = EmojiPanelEntry.Group(group) },
                    testTag = COMMENT_EMOJI_TAB_TAG_PREFIX + "group_${group.id}",
                )
            }
            items(
                items = panel.stickerGroups.filter { it.isVip },
                key = { "vip_${it.id}" },
            ) { group ->
                EmojiPanelChip(
                    selected = (panel.emojiEntry as? EmojiPanelEntry.Group)
                        ?.group
                        ?.id == group.id,
                    label = group.title.ifBlank { CommentsStrings.memberStickers },
                    isVip = true,
                    onClick = { panel.emojiEntry = EmojiPanelEntry.Group(group) },
                    testTag = COMMENT_EMOJI_TAB_TAG_PREFIX + "vip_${group.id}",
                )
            }
        }

        if (panel.emojiPanelLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                AppSpinner(size = 24.dp)
            }
        } else {
            when (val entry = panel.emojiEntry) {
                EmojiPanelEntry.Default -> {
                    DefaultCommentEmojiGrid(
                        emojis = commentEmojis,
                        emojiInlineContent = emojiInlineContent,
                        onEmojiClick = { emoji ->
                            onEmojiClick(emoji.placeholder)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }

                EmojiPanelEntry.Favorites -> {
                    FavoritesStickerPanel(
                        collected = panel.collectedStickers,
                        recommended = panel.recommendedStickers,
                        isUploading = panel.isUploadingSticker,
                        onUpload = onUpload,
                        onCollectedClick = { sticker ->
                            onStickerClick(sticker)
                        },
                        onCollectedLongClick = panel::removeCollectedSticker,
                        onRecommendedClick = { sticker ->
                            onStickerClick(sticker)
                        },
                        onRecommendedLongClick = panel::collectSticker,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }

                is EmojiPanelEntry.Group -> {
                    StickerGrid(
                        stickers = panel.groupStickers,
                        showTitles = true,
                        onClick = { sticker ->
                            onStickerClick(sticker)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
            }
        }
    }
}
