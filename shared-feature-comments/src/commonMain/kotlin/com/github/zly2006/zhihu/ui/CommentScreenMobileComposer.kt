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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppBottomSheet
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.VoiceCommentRecorder
import com.github.zly2006.zhihu.ui.components.rememberAppBottomSheetState
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.ui.platform.isSoftwareKeyboardVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 移动端的评论入口条和编辑底部面板；录音期间面板不能关闭。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommentScreenMobileComposer(
    editorTitle: String,
    entryDraft: TextFieldState,
    replyAuthor: String?,
    composerOpen: Boolean,
    onOpen: () -> Unit,
    /** 面板关闭后的收尾：停止试听、收起表情面板、清除输入焦点标记。 */
    onClose: () -> Unit,
    showEmojiPicker: Boolean,
    onHideEmojiPicker: () -> Unit,
    voiceRecorder: VoiceCommentRecorder,
    commentInputFocusRequester: FocusRequester,
    commentInputBarColor: Color,
    titleStyle: TextStyle,
    userMessages: UserMessageSink,
    coroutineScope: CoroutineScope,
    editor: @Composable () -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    AppButton(
        onClick = onOpen,
        shape = RoundedCornerShape(AppDimens.InputCornerRadius),
        containerColor = skin.surfaceContainerHigh,
        contentColor = skin.onSurface,
        contentPadding = PaddingValues(horizontal = AppDimens.Space12, vertical = AppDimens.Space8),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space8)
            .heightIn(min = AppDimens.TouchTarget)
            .testTag(COMMENT_COMPOSER_ENTRY_TAG)
            .semantics { onClick(label = replyAuthor?.let { CommentsStrings.replyToCommentDescription(it) } ?: editorTitle, action = null) },
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(Icons.AutoMirrored.Outlined.Comment, contentDescription = null, modifier = Modifier.size(AppDimens.IconSizeMedium))
            val preview = if (composerOpen) {
                null
            } else {
                entryDraft.text
                    .lineSequence()
                    .firstOrNull(String::isNotBlank)
                    ?.trim()
            }
            Text(
                preview ?: replyAuthor?.let { CommentsStrings.replyPlaceholder(it) } ?: editorTitle,
                style = skin.main,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (composerOpen) {
        val recording by rememberUpdatedState(voiceRecorder.isRecording || voiceRecorder.isBusy)
        val sheetState = rememberAppBottomSheetState(
            skipPartiallyExpanded = true,
            confirmDismiss = { !recording },
        )
        AppBottomSheet(
            onDismissRequest = onClose,
            modifier = Modifier.testTag(COMMENT_COMPOSER_SHEET_TAG).semantics { paneTitle = editorTitle },
            sheetState = sheetState,
            dismissOnBackPress = platformName != "Android",
            containerColor = if (settingSkinIsMiuix()) Color.Unspecified else commentInputBarColor,
        ) {
            val keyboard = LocalSoftwareKeyboardController.current
            val focus = LocalFocusManager.current
            val keyboardVisible = isSoftwareKeyboardVisible()

            fun closeSheet() {
                if (recording) {
                    userMessages.showShortMessage(CommentsStrings.stopRecordingFirst)
                } else {
                    focus.clearFocus(force = true)
                    keyboard?.hide()
                    coroutineScope.launch {
                        if (sheetState.hide()) onClose()
                    }
                }
            }
            if (platformName == "Android") {
                NavigationBackHandler(
                    state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
                    isBackEnabled = true,
                    onBackCompleted = {
                        // 手动切表情已释放输入焦点，IME 可见状态可能晚于面板切换更新。
                        when {
                            showEmojiPicker -> {
                                onHideEmojiPicker()
                            }

                            keyboardVisible -> {
                                focus.clearFocus(force = true)
                                keyboard?.hide()
                            }

                            else -> {
                                closeSheet()
                            }
                        }
                    },
                )
            }
            LaunchedEffect(sheetState) {
                sheetState.awaitReadyForInput()
                commentInputFocusRequester.requestFocus()
                keyboard?.show()
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageHorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(editorTitle, modifier = Modifier.weight(1f), style = titleStyle, color = skin.onSurface)
                CommentComposerAction(onClick = ::closeSheet) {
                    AppIcon(Icons.Filled.Close, contentDescription = CommentsStrings.closeEditor)
                }
            }
            Column(Modifier.verticalScroll(rememberScrollState())) { editor() }
        }
    }
}
