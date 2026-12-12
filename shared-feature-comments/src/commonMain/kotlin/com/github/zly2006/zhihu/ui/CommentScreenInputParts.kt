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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppCheckbox
import com.github.zly2006.zhihu.ui.components.AppComposerSendButton
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppSelectionDropdownMenu
import com.github.zly2006.zhihu.ui.components.AppSelectionOption
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.appPageActionColor
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.viewmodel.comment.CommentMention
import kotlin.math.min
import kotlin.math.roundToInt

/** 编辑器内次级动作共用无独立玻璃背景的原生按钮和完整触区。 */
@Composable
internal fun CommentComposerAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = appPageActionColor(),
    content: @Composable () -> Unit,
) {
    AppTextButton(
        onClick = onClick,
        modifier = modifier.size(AppDimens.TouchTarget),
        enabled = enabled,
        contentColor = contentColor,
        contentPadding = PaddingValues(0.dp),
    ) { content() }
}

/** 输入行：表情/键盘切换、能渲染 @ 与链接标题的输入框、发送按钮。 */
@Composable
internal fun CommentScreenInputRow(
    commentFieldState: TextFieldState,
    commentInputFocusRequester: FocusRequester,
    commentInputScrollState: ScrollState,
    mentions: List<CommentMention>,
    commentLinkTitles: Map<String, String>,
    requestCommentLinkTitles: (List<String>) -> Unit,
    replyToAuthor: String?,
    showEmojiPicker: Boolean,
    onShowEmojiPickerChange: (Boolean) -> Unit,
    onInputFocusChange: (Boolean) -> Unit,
    isSending: Boolean,
    sendEnabled: Boolean,
    onSend: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val skin = LocalAppSkinTokens.current
    val miuix = settingSkinIsMiuix()
    val commentAccentColor = if (miuix) skin.onSurface else skin.primary
    val mentionNames = remember(mentions) {
        mentions.map { it.name }.filter { it.isNotBlank() }
    }
    val commentLinkTitleMap = commentLinkTitles.toMap()
    val commentInputGuard = remember(mentionNames, commentLinkTitleMap) {
        CommentInputGuardTransformation(
            mentionNames,
            commentLinkTitleMap.keys,
            { urls -> requestCommentLinkTitles(urls) },
        )
    }
    val commentOutputTransformation = remember(
        mentionNames,
        commentAccentColor,
        commentLinkTitleMap,
    ) {
        CommentInputOutputTransformation(
            mentionNames,
            commentAccentColor,
            commentLinkTitleMap,
        )
    }
    val commentInputEmojiRuns = remember(
        commentFieldState.text.toString(),
        commentLinkTitleMap,
    ) {
        planCommentInput(
            commentFieldState.text.toString(),
            commentLinkTitleMap,
        ).emojiRuns
    }
    val emojiInputBitmaps = rememberCommentEmojiBitmaps(
        remember(commentInputEmojiRuns) {
            commentInputEmojiRuns.mapTo(mutableSetOf(), EmojiInputRun::inlineKey)
        },
    )
    var commentInputTextLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = AppDimens.PageHorizontalPadding, end = AppDimens.PageHorizontalPadding, top = AppDimens.Space8),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        verticalAlignment = Alignment.Bottom,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(AppDimens.InputCornerRadius))
                .background(skin.surfaceContainerHigh),
            verticalAlignment = Alignment.Bottom,
        ) {
            CommentComposerAction(
                onClick = {
                    if (showEmojiPicker) {
                        onShowEmojiPickerChange(false)
                        commentInputFocusRequester.requestFocus()
                        keyboardController?.show()
                    } else {
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        onShowEmojiPickerChange(true)
                    }
                },
                modifier = Modifier.testTag(COMMENT_EMOJI_BUTTON_TAG),
                contentColor = if (showEmojiPicker) skin.onSurface else appPageActionColor(),
            ) {
                AppIcon(
                    imageVector = if (showEmojiPicker) {
                        Icons.Outlined.Keyboard
                    } else {
                        Icons.Outlined.EmojiEmotions
                    },
                    contentDescription = if (showEmojiPicker) {
                        CommentsStrings.switchToKeyboard
                    } else {
                        CommentsStrings.chooseEmoji
                    },
                )
            }

            BasicTextField(
                state = commentFieldState,
                cursorBrush = SolidColor(commentAccentColor),
                inputTransformation = commentInputGuard,
                outputTransformation = commentOutputTransformation,
                onTextLayout = { getLayout -> commentInputTextLayout = getLayout() },
                scrollState = commentInputScrollState,
                textStyle = skin.main.copy(color = skin.onSurface),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = AppDimens.TouchTarget, max = 140.dp)
                    .semantics {
                        contentDescription = replyToAuthor?.let { CommentsStrings.replyToCommentDescription(it) } ?: CommentsStrings.commentContent
                    }.focusRequester(commentInputFocusRequester)
                    .onFocusChanged {
                        onInputFocusChange(it.isFocused)
                        if (it.isFocused) onShowEmojiPickerChange(false)
                    }.testTag(COMMENT_INPUT_TAG),
                decorator = TextFieldDecorator { inner ->
                    Box(
                        Modifier.fillMaxWidth().padding(start = AppDimens.Space4, end = AppDimens.Space12, top = AppDimens.Space8, bottom = AppDimens.Space8),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (commentFieldState.text.isEmpty()) {
                            Text(
                                replyToAuthor?.let { CommentsStrings.replyPlaceholder(it) } ?: CommentsStrings.commentPlaceholder,
                                style = skin.main,
                                color = skin.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            Modifier.fillMaxWidth().clipToBounds().drawWithContent {
                                drawContent()
                                val layout = commentInputTextLayout ?: return@drawWithContent
                                val scroll = commentInputScrollState.value
                                for (run in commentInputEmojiRuns) {
                                    if (run.transformedEnd > layout.layoutInput.text.length) continue
                                    val bitmap = emojiInputBitmaps[run.inlineKey] ?: continue
                                    val box = layout.getBoundingBox(run.transformedStart)
                                    val side = min(box.width, box.height)
                                    if (side <= 0f) continue
                                    drawImage(
                                        image = bitmap,
                                        srcOffset = IntOffset.Zero,
                                        srcSize = IntSize(bitmap.width, bitmap.height),
                                        dstOffset = IntOffset(
                                            (box.left + (box.width - side) / 2f).roundToInt(),
                                            (box.top + (box.height - side) / 2f - scroll).roundToInt(),
                                        ),
                                        dstSize = IntSize(side.roundToInt(), side.roundToInt()),
                                        filterQuality = FilterQuality.Medium,
                                    )
                                }
                            },
                        ) { inner() }
                    }
                },
            )
        }
        AppComposerSendButton(
            onClick = onSend,
            label = CommentsStrings.sendComment,
            enabled = sendEnabled,
            sending = isSending,
            modifier = Modifier.testTag(COMMENT_SEND_BUTTON_TAG),
        )
    }
}

/** 输入行下方的选项行：同步到想法、最近用过的表情、展开评论工具。 */
@Composable
internal fun CommentScreenOptionsRow(
    syncToPin: Boolean?,
    defaultSyncToPin: Boolean,
    enabled: Boolean,
    onSyncToPinChange: (syncThis: Boolean, syncByDefault: Boolean) -> Unit,
    senderMenu: @Composable () -> Unit,
    recentEmojis: List<String>,
    emojiInlineContent: Map<String, InlineTextContent>,
    onEmojiClick: (String) -> Unit,
    showCommentTools: Boolean,
    /** 有录音或附件时工具必须保持展开，按钮禁用。 */
    commentToolsRequired: Boolean,
    commentToolsVisible: Boolean,
    onToggleCommentTools: () -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("comment_options_row")
            .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space4),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (syncToPin != null) {
                var showRange by remember { mutableStateOf(false) }
                Box {
                    Row(
                        modifier = Modifier
                            .heightIn(min = AppDimens.TouchTarget)
                            .clip(RoundedCornerShape(AppDimens.InputCornerRadius))
                            .testTag(COMMENT_SYNC_PIN_TAG)
                            .toggleable(value = syncToPin || showRange, enabled = enabled, role = Role.Checkbox) { checked ->
                                if (checked) showRange = true else onSyncToPinChange(false, false)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppCheckbox(
                            checked = syncToPin || showRange,
                            onCheckedChange = null,
                            enabled = enabled,
                            modifier = Modifier.size(AppDimens.IconSizeMedium).clearAndSetSemantics {},
                        )
                        Text(
                            CommentsStrings.alsoPublishAsPin,
                            modifier = Modifier.padding(horizontal = AppDimens.Space4),
                            style = skin.footnote1,
                            color = if (enabled) skin.onSurfaceVariantSummary else skin.disabledOnSurface,
                        )
                    }
                    AppSelectionDropdownMenu(
                        expanded = showRange,
                        onDismissRequest = { showRange = false },
                        options = listOf(
                            AppSelectionOption(CommentsStrings.syncOnce, "comment_sync_default_off"),
                            AppSelectionOption(CommentsStrings.syncByDefault, "comment_sync_default_on"),
                        ),
                        selectedIndex = if (defaultSyncToPin) 1 else 0,
                        onSelect = { index ->
                            showRange = false
                            onSyncToPinChange(true, index == 1)
                        },
                        renderInRootScaffold = false,
                    )
                }
            }
            senderMenu()
            if (recentEmojis.isNotEmpty()) {
                Row(
                    modifier = Modifier.weight(1f).widthIn(min = AppDimens.TouchTarget).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                ) {
                    recentEmojis.take(6).forEach { placeholder ->
                        CommentComposerAction(onClick = { onEmojiClick(placeholder) }) {
                            Text(
                                text = buildAnnotatedString {
                                    val key = commentEmojiInlineKey(placeholder)
                                    if (key != null) appendInlineContent(key, placeholder) else append(placeholder)
                                },
                                inlineContent = emojiInlineContent,
                                fontSize = 22.sp,
                            )
                        }
                    }
                }
            }
        }
        CommentComposerAction(
            onClick = onToggleCommentTools,
            enabled = !commentToolsRequired,
            contentColor = if (commentToolsVisible) skin.onSurface else appPageActionColor(),
            modifier = Modifier.testTag(COMMENT_TOOLS_BUTTON_TAG).semantics {
                stateDescription = when {
                    commentToolsRequired -> CommentsStrings.toolsRequired
                    showCommentTools -> CommentsStrings.expanded
                    else -> CommentsStrings.collapsed
                }
            },
        ) {
            AppIcon(
                imageVector = when {
                    commentToolsRequired -> Icons.Filled.MoreVert
                    showCommentTools -> Icons.Filled.Close
                    else -> Icons.Filled.Add
                },
                contentDescription = when {
                    commentToolsRequired -> CommentsStrings.toolsExpanded
                    showCommentTools -> CommentsStrings.collapseTools
                    else -> CommentsStrings.moreTools
                },
            )
        }
    }
}
