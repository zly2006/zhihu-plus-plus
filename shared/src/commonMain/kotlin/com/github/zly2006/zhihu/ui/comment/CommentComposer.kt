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

package com.github.zly2006.zhihu.ui.comment

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.editor.PickedImage
import com.github.zly2006.zhihu.editor.UploadedZhihuImage
import com.github.zly2006.zhihu.markdown.rememberMarkdownImageModel
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens
import com.github.zly2006.zhihu.ui.COMMENT_CANCEL_REPLY_TAG
import com.github.zly2006.zhihu.ui.COMMENT_EMOJI_BUTTON_TAG
import com.github.zly2006.zhihu.ui.COMMENT_EMOJI_ITEM_TAG_PREFIX
import com.github.zly2006.zhihu.ui.COMMENT_EMOJI_PICKER_TAG
import com.github.zly2006.zhihu.ui.COMMENT_INPUT_TAG
import com.github.zly2006.zhihu.ui.COMMENT_REPLY_BANNER_TAG
import com.github.zly2006.zhihu.ui.COMMENT_SEND_BUTTON_TAG
import com.github.zly2006.zhihu.ui.COMMENT_SORT_SCORE_TAG
import com.github.zly2006.zhihu.ui.COMMENT_SORT_TIME_TAG
import com.github.zly2006.zhihu.ui.COMMENT_SYNC_TO_PIN_TAG
import com.github.zly2006.zhihu.ui.CommentEmoji
import com.github.zly2006.zhihu.ui.components.AppCircularProgressIndicator
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.CommentAccountSelection
import com.github.zly2006.zhihu.ui.components.CommentAccountSelector
import com.github.zly2006.zhihu.ui.components.replaceSelection
import com.github.zly2006.zhihu.viewmodel.comment.CommentEditorImageConfig
import com.github.zly2006.zhihu.viewmodel.comment.CommentSortOrder
import top.yukonga.miuix.kmp.theme.MiuixTheme

const val COMMENT_IMAGE_BUTTON_TAG = "comment_image_button"
const val COMMENT_IMAGE_PREVIEW_STRIP_TAG = "comment_image_preview_strip"

data class CommentImageDraft(
    val id: String,
    val picked: PickedImage,
    val uploaded: UploadedZhihuImage? = null,
    val isUploading: Boolean = false,
    val errorMessage: String? = null,
) {
    val isGif: Boolean
        get() = uploaded?.isGif == true ||
            picked.mimeType.equals("image/gif", ignoreCase = true) ||
            picked.fileName?.endsWith(".gif", ignoreCase = true) == true
}

@Immutable
internal data class CommentSheetTokens(
    val sheetBackground: Color,
    val composerDockBackground: Color,
    val inputCardColor: Color,
    val inputCardFocusedBorder: Color,
    val inputCardUnfocusedBorder: Color,
    val inputCardShape: Shape,
    val segmentedContainer: Color,
    val segmentedSelected: Color,
    val segmentedSelectedContent: Color,
    val nestedReplyContainer: Color,
    val nestedReplyShape: Shape,
    val pillContainer: Color,
    val pillBorder: Color,
    val pillSelectedContainer: Color,
    val pillSelectedContent: Color,
    val sendButtonShape: Shape,
    val separatorColor: Color,
    val emojiPanelBackground: Color,
    val authorTagContainer: Color,
    val authorTagContent: Color,
)

@Composable
internal fun rememberCommentSheetTokens(): CommentSheetTokens = when (LocalUiStyle.current) {
    UiStyle.Material3 -> {
        val cs = MaterialTheme.colorScheme
        CommentSheetTokens(
            sheetBackground = cs.surfaceContainerLow,
            composerDockBackground = cs.surfaceContainerLow,
            inputCardColor = cs.surfaceContainerHigh,
            inputCardFocusedBorder = cs.primary.copy(alpha = 0.55f),
            inputCardUnfocusedBorder = cs.outlineVariant.copy(alpha = 0.45f),
            inputCardShape = RoundedCornerShape(22.dp),
            segmentedContainer = cs.surfaceContainerHigh,
            segmentedSelected = cs.secondaryContainer,
            segmentedSelectedContent = cs.onSecondaryContainer,
            nestedReplyContainer = cs.surfaceContainer,
            nestedReplyShape = RoundedCornerShape(14.dp),
            pillContainer = cs.surfaceContainerHigh,
            pillBorder = cs.outlineVariant.copy(alpha = 0.6f),
            pillSelectedContainer = cs.secondaryContainer,
            pillSelectedContent = cs.onSecondaryContainer,
            sendButtonShape = CircleShape,
            separatorColor = cs.outlineVariant.copy(alpha = 0.5f),
            emojiPanelBackground = cs.surfaceContainer,
            authorTagContainer = cs.secondaryContainer.copy(alpha = 0.72f),
            authorTagContent = cs.onSecondaryContainer,
        )
    }

    UiStyle.Miuix -> {
        val mc = MiuixTheme.colorScheme
        CommentSheetTokens(
            sheetBackground = mc.surface,
            composerDockBackground = mc.surface,
            inputCardColor = mc.surfaceContainerHigh,
            inputCardFocusedBorder = mc.primary.copy(alpha = 0.65f),
            inputCardUnfocusedBorder = Color.Transparent,
            inputCardShape = RoundedCornerShape(18.dp),
            segmentedContainer = mc.surfaceContainerHigh,
            segmentedSelected = mc.surface,
            segmentedSelectedContent = mc.primary,
            nestedReplyContainer = mc.surfaceContainer,
            nestedReplyShape = RoundedCornerShape(16.dp),
            pillContainer = mc.surfaceContainerHigh,
            pillBorder = Color.Transparent,
            pillSelectedContainer = mc.primaryContainer,
            pillSelectedContent = mc.primary,
            sendButtonShape = RoundedCornerShape(14.dp),
            separatorColor = mc.outline.copy(alpha = 0.35f),
            emojiPanelBackground = mc.surfaceContainer,
            authorTagContainer = mc.surfaceContainerHigh,
            authorTagContent = mc.onSurfaceSecondary,
        )
    }

    UiStyle.LiquidGlass -> {
        val cs = MaterialTheme.colorScheme
        val gt = liquidGlassSemanticTokens()
        CommentSheetTokens(
            sheetBackground = gt.modalCanvas,
            composerDockBackground = gt.modalCanvas,
            inputCardColor = gt.contentSurface,
            inputCardFocusedBorder = cs.primary.copy(alpha = 0.65f),
            inputCardUnfocusedBorder = gt.separator,
            inputCardShape = RoundedCornerShape(24.dp),
            segmentedContainer = gt.segmentedContainer,
            segmentedSelected = gt.segmentedSelectedSurface,
            segmentedSelectedContent = cs.onSurface,
            nestedReplyContainer = gt.contentSurface,
            nestedReplyShape = RoundedCornerShape(18.dp),
            pillContainer = gt.segmentedContainer,
            pillBorder = gt.separator,
            pillSelectedContainer = cs.primary.copy(alpha = 0.16f),
            pillSelectedContent = cs.primary,
            sendButtonShape = CircleShape,
            separatorColor = gt.separator,
            emojiPanelBackground = gt.contentSurface,
            authorTagContainer = gt.segmentedContainer,
            authorTagContent = cs.onSurfaceVariant,
        )
    }
}

@Composable
internal fun CommentSheetHeader(
    title: String?,
    showSortSwitcher: Boolean,
    sortOrder: CommentSortOrder,
    onSortOrderChange: (CommentSortOrder) -> Unit,
    showBottomDivider: Boolean,
    tokens: CommentSheetTokens,
    modifier: Modifier = Modifier,
) {
    if (title == null && !showSortSwitcher) return
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                Spacer(Modifier.width(1.dp))
            }

            if (showSortSwitcher) {
                CommentSortSegmentedControl(
                    sortOrder = sortOrder,
                    onSortOrderChange = onSortOrderChange,
                    tokens = tokens,
                )
            }
        }
        if (showBottomDivider) {
            HorizontalDivider(thickness = 0.5.dp, color = tokens.separatorColor)
        }
    }
}

@Composable
private fun CommentSortSegmentedControl(
    sortOrder: CommentSortOrder,
    onSortOrderChange: (CommentSortOrder) -> Unit,
    tokens: CommentSheetTokens,
) {
    Surface(
        shape = CircleShape,
        color = tokens.segmentedContainer,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CommentSortSegment(
                label = "最热",
                selected = sortOrder == CommentSortOrder.SCORE,
                tag = COMMENT_SORT_SCORE_TAG,
                tokens = tokens,
                onClick = { onSortOrderChange(CommentSortOrder.SCORE) },
            )
            CommentSortSegment(
                label = "最新",
                selected = sortOrder == CommentSortOrder.TIME,
                tag = COMMENT_SORT_TIME_TAG,
                tokens = tokens,
                onClick = { onSortOrderChange(CommentSortOrder.TIME) },
            )
        }
    }
}

@Composable
private fun CommentSortSegment(
    label: String,
    selected: Boolean,
    tag: String,
    tokens: CommentSheetTokens,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) tokens.segmentedSelected else Color.Transparent,
        label = "commentSortSegmentContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) tokens.segmentedSelectedContent else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "commentSortSegmentContent",
    )
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(containerColor)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .testTag(tag)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = contentColor,
        )
    }
}

@Composable
internal fun CommentComposerDock(
    tokens: CommentSheetTokens,
    isCompact: Boolean,
    replyToAuthorName: String?,
    onCancelReply: () -> Unit,
    commentFieldValue: TextFieldValue,
    onCommentFieldValueChange: (TextFieldValue) -> Unit,
    focusRequester: FocusRequester,
    isFocused: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    attachedImages: List<CommentImageDraft>,
    imageConfig: CommentEditorImageConfig,
    isImagePickerAvailable: Boolean,
    onPickImage: () -> Unit,
    onRemoveImage: (String) -> Unit,
    onRetryImageUpload: (String) -> Unit,
    onPreviewUploadedImage: (String) -> Unit,
    showEmojiPicker: Boolean,
    onToggleEmojiPicker: () -> Unit,
    commentEmojis: List<CommentEmoji>,
    emojiInlineContent: Map<String, androidx.compose.foundation.text.InlineTextContent>,
    showSyncToPin: Boolean,
    syncToPin: Boolean,
    onToggleSyncToPin: (Boolean) -> Unit,
    selectedCommentAccount: CommentAccountSelection?,
    onSelectCommentAccount: (CommentAccountSelection?) -> Unit,
    isSending: Boolean,
    canSend: Boolean,
    onSend: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.composerDockBackground),
    ) {
        HorizontalDivider(thickness = 0.5.dp, color = tokens.separatorColor)

        // 回复目标提示条
        AnimatedVisibility(
            visible = replyToAuthorName != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(COMMENT_REPLY_BANNER_TAG),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Reply,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "回复 ${replyToAuthorName.orEmpty()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    AppIconButton(
                        onClick = onCancelReply,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag(COMMENT_CANCEL_REPLY_TAG),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "取消回复",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        val showImageButton = isImagePickerAvailable && imageConfig.pictureMaxCount > 0
        val inputBorderColor by animateColorAsState(
            targetValue = if (isFocused) tokens.inputCardFocusedBorder else tokens.inputCardUnfocusedBorder,
            label = "commentInputBorder",
        )
        val inputBorderWidth = if (isFocused) 1.dp else 0.6.dp

        if (isCompact) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CommentImagePreviewStrip(
                    images = attachedImages,
                    maxCount = imageConfig.pictureMaxCount,
                    canAddMore = showImageButton && attachedImages.size < imageConfig.pictureMaxCount && !isSending,
                    tokens = tokens,
                    onAddClick = onPickImage,
                    onRemove = onRemoveImage,
                    onRetry = onRetryImageUpload,
                    onPreview = onPreviewUploadedImage,
                )

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = tokens.inputCardColor,
                    border = BorderStroke(inputBorderWidth, inputBorderColor),
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp, max = 120.dp)
                            .padding(start = 4.dp, end = 5.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ComposerToolIconButton(
                            icon = if (showEmojiPicker) Icons.Outlined.Keyboard else Icons.Outlined.EmojiEmotions,
                            contentDescription = if (showEmojiPicker) "切换到键盘" else "选择表情",
                            active = showEmojiPicker,
                            enabled = !isSending,
                            size = 36.dp,
                            tag = COMMENT_EMOJI_BUTTON_TAG,
                            onClick = onToggleEmojiPicker,
                        )
                        if (showImageButton) {
                            ComposerToolIconButton(
                                icon = Icons.Outlined.Image,
                                contentDescription = "添加图片",
                                active = attachedImages.isNotEmpty(),
                                enabled = !isSending,
                                size = 36.dp,
                                tag = COMMENT_IMAGE_BUTTON_TAG,
                                onClick = onPickImage,
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        CommentInputField(
                            value = commentFieldValue,
                            onValueChange = onCommentFieldValueChange,
                            placeholder = if (replyToAuthorName != null) "回复 $replyToAuthorName..." else "写下你的评论...",
                            focusRequester = focusRequester,
                            onFocusChanged = onFocusChanged,
                            enabled = !isSending,
                            maxLines = 4,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(6.dp))
                        CommentPrimarySendButton(
                            isSending = isSending,
                            enabled = canSend,
                            shape = tokens.sendButtonShape,
                            buttonSize = 36.dp,
                            onClick = onSend,
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 上层：独立圆角输入卡片（内含已选图片预览条 + 满宽多行输入框）
                Surface(
                    shape = tokens.inputCardShape,
                    color = tokens.inputCardColor,
                    border = BorderStroke(inputBorderWidth, inputBorderColor),
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CommentImagePreviewStrip(
                            images = attachedImages,
                            maxCount = imageConfig.pictureMaxCount,
                            canAddMore = showImageButton && attachedImages.size < imageConfig.pictureMaxCount && !isSending,
                            tokens = tokens,
                            onAddClick = onPickImage,
                            onRemove = onRemoveImage,
                            onRetry = onRetryImageUpload,
                            onPreview = onPreviewUploadedImage,
                        )
                        CommentInputField(
                            value = commentFieldValue,
                            onValueChange = onCommentFieldValueChange,
                            placeholder = if (replyToAuthorName != null) "回复 $replyToAuthorName..." else "友善评论，理性发言...",
                            focusRequester = focusRequester,
                            onFocusChanged = onFocusChanged,
                            enabled = !isSending,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 24.dp, max = 124.dp),
                        )
                    }
                }

                // 下层：均衡单行操作栏（左：马甲号 + 表情 + 图片 | 右：同步想法胶囊 + 主色发送按钮）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CommentAccountSelector(
                            selectedAccount = selectedCommentAccount,
                            enabled = !isSending,
                            onSelected = onSelectCommentAccount,
                        )
                        ComposerToolIconButton(
                            icon = if (showEmojiPicker) Icons.Outlined.Keyboard else Icons.Outlined.EmojiEmotions,
                            contentDescription = if (showEmojiPicker) "切换到键盘" else "选择表情",
                            active = showEmojiPicker,
                            enabled = !isSending,
                            size = 40.dp,
                            tag = COMMENT_EMOJI_BUTTON_TAG,
                            onClick = onToggleEmojiPicker,
                        )
                        if (showImageButton) {
                            ComposerToolIconButton(
                                icon = Icons.Outlined.Image,
                                contentDescription = "添加图片",
                                active = attachedImages.isNotEmpty(),
                                enabled = !isSending,
                                size = 40.dp,
                                tag = COMMENT_IMAGE_BUTTON_TAG,
                                badgeCount = attachedImages.size.takeIf { it > 0 && imageConfig.pictureMaxCount > 1 },
                                onClick = onPickImage,
                            )
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    if (showSyncToPin) {
                        SyncToPinPill(
                            checked = syncToPin,
                            enabled = !isSending,
                            tokens = tokens,
                            onCheckedChange = onToggleSyncToPin,
                        )
                        Spacer(Modifier.width(8.dp))
                    }

                    CommentPrimarySendButton(
                        isSending = isSending,
                        enabled = canSend,
                        shape = tokens.sendButtonShape,
                        buttonSize = 38.dp,
                        onClick = onSend,
                    )
                }
            }
        }

        // 表情面板
        AnimatedVisibility(
            visible = showEmojiPicker,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.emojiPanelBackground),
            ) {
                HorizontalDivider(thickness = 0.5.dp, color = tokens.separatorColor)
                if (commentEmojis.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(228.dp)
                            .testTag(COMMENT_EMOJI_PICKER_TAG),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "暂无可用表情",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 48.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(228.dp)
                            .testTag(COMMENT_EMOJI_PICKER_TAG),
                        contentPadding = PaddingValues(8.dp),
                    ) {
                        items(
                            items = commentEmojis,
                            key = CommentEmoji::placeholder,
                        ) { emoji ->
                            AppIconButton(
                                onClick = {
                                    val updatedValue = commentFieldValue.replaceSelection(
                                        insert = emoji.placeholder,
                                        cursorOffsetInInsert = emoji.placeholder.length,
                                    )
                                    onCommentFieldValueChange(updatedValue)
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag(COMMENT_EMOJI_ITEM_TAG_PREFIX + emoji.placeholder),
                            ) {
                                Text(
                                    text = remember(emoji) {
                                        buildAnnotatedString {
                                            appendInlineContent(emoji.inlineKey, emoji.placeholder)
                                        }
                                    },
                                    inlineContent = emojiInlineContent,
                                    fontSize = 28.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentInputField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    enabled: Boolean,
    maxLines: Int,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        maxLines = maxLines,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged { onFocusChanged(it.isFocused) }
            .testTag(COMMENT_INPUT_TAG),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.text.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        },
        textStyle = TextStyle.Default.copy(
            fontSize = 15.sp,
            lineHeight = 21.sp,
            color = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

@Composable
private fun ComposerToolIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    enabled: Boolean,
    size: androidx.compose.ui.unit.Dp,
    tag: String,
    badgeCount: Int? = null,
    onClick: () -> Unit,
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
        } else {
            Color.Transparent
        },
        label = "composerToolBg",
    )
    val tintColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
            active -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "composerToolTint",
    )
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tintColor,
            modifier = Modifier.size(21.dp),
        )
        if (badgeCount != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeCount.toString(),
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 9.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun SyncToPinPill(
    checked: Boolean,
    enabled: Boolean,
    tokens: CommentSheetTokens,
    onCheckedChange: (Boolean) -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (checked) tokens.pillSelectedContainer else tokens.pillContainer,
        label = "syncPillBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (checked) tokens.pillSelectedContent else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "syncPillContent",
    )
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            ).testTag(COMMENT_SYNC_TO_PIN_TAG),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            border = if (!checked && tokens.pillBorder != Color.Transparent) {
                BorderStroke(0.6.dp, tokens.pillBorder)
            } else {
                null
            },
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (checked) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "同步想法",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                    color = contentColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CommentPrimarySendButton(
    isSending: Boolean,
    enabled: Boolean,
    shape: Shape,
    buttonSize: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = when {
            isSending -> MaterialTheme.colorScheme.primaryContainer
            enabled -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "commentSendBg",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isSending -> MaterialTheme.colorScheme.onPrimaryContainer
            enabled -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        },
        label = "commentSendContent",
    )
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
            .semantics {
                role = Role.Button
                contentDescription = "发送评论"
            }.testTag(COMMENT_SEND_BUTTON_TAG)
            .clickable(enabled = enabled && !isSending, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(buttonSize),
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = 0.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isSending) {
                    AppCircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = contentColor,
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentImagePreviewStrip(
    images: List<CommentImageDraft>,
    maxCount: Int,
    canAddMore: Boolean,
    tokens: CommentSheetTokens,
    onAddClick: () -> Unit,
    onRemove: (String) -> Unit,
    onRetry: (String) -> Unit,
    onPreview: (String) -> Unit,
) {
    AnimatedVisibility(
        visible = images.isNotEmpty(),
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag(COMMENT_IMAGE_PREVIEW_STRIP_TAG),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            images.forEach { draft ->
                val shape = RoundedCornerShape(12.dp)
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .testTag("comment_attached_image_${draft.id}"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(shape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .clickable {
                                when {
                                    draft.errorMessage != null -> onRetry(draft.id)
                                    draft.uploaded != null -> onPreview(draft.uploaded.url)
                                }
                            },
                    ) {
                        val previewModel: Any? = if (draft.picked.bytes.isNotEmpty()) {
                            draft.picked.bytes
                        } else {
                            draft.uploaded?.url?.let { rememberMarkdownImageModel(it) }
                        }
                        AsyncImage(
                            model = previewModel,
                            contentDescription = "待发送的评论图片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )

                        if (draft.isUploading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                AppCircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            }
                        } else if (draft.errorMessage != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "重新上传",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "重试",
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }

                        if (draft.isGif && !draft.isUploading && draft.errorMessage == null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = "GIF",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.66f))
                                .clickable(role = Role.Button) { onRemove(draft.id) }
                                .testTag("comment_attached_image_remove_${draft.id}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "移除图片",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }

            if (canAddMore && maxCount > 1) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.pillContainer,
                    border = BorderStroke(0.8.dp, tokens.separatorColor),
                    modifier = Modifier
                        .size(72.dp)
                        .clickable(role = Role.Button, onClick = onAddClick),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "继续添加图片",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}
