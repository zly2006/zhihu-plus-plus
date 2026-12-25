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

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.CommentScreen
import com.github.zly2006.zhihu.ui.comment.CommentImageDraft
import com.github.zly2006.zhihu.ui.comment.rememberCommentSheetTokens
import com.github.zly2006.zhihu.ui.commentThreadKey
import com.github.zly2006.zhihu.ui.consumePendingCommentId
import com.github.zly2006.zhihu.viewmodel.CommentItem
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

/**
 * 最好不要在 if 或者其他条件语句中使用，这会导致本组件内部状态丢失。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentScreenComponent(
    showComments: Boolean,
    onDismiss: () -> Unit,
    content: NavDestination,
    isZhPlusAuthorContent: Boolean = false,
) {
    val settings = rememberSettingsStore()
    val initialPendingCommentId = consumePendingCommentId(content)
    var pendingCommentId by remember(content) {
        mutableStateOf(initialPendingCommentId)
    }
    val commentsVisible = showComments || pendingCommentId != null
    var authorCommentPolicyAcknowledged by remember {
        mutableStateOf(settings.getBoolean(ZH_PLUS_AUTHOR_COMMENT_POLICY_ACKNOWLEDGED_KEY, false))
    }
    val contentStateKey = content.commentThreadKey()
    var activeChildComment by rememberSaveable(contentStateKey, saver = activeChildCommentSaver) {
        mutableStateOf<CommentItem?>(null)
    }
    var pendingChildComment by remember(contentStateKey) {
        mutableStateOf<DataHolder.Comment?>(null)
    }
    var commentDrafts by rememberSaveable(contentStateKey) {
        mutableStateOf<Map<String, String>>(emptyMap())
    }
    var commentImageDrafts by remember(contentStateKey) {
        mutableStateOf<Map<String, List<CommentImageDraft>>>(emptyMap())
    }
    val sheetTokens = rememberCommentSheetTokens()
    var rootListResetToken by rememberSaveable(contentStateKey) { mutableIntStateOf(0) }
    val rootListState = rememberSaveable(
        contentStateKey,
        rootListResetToken,
        saver = LazyListState.Saver,
    ) {
        LazyListState()
    }
    val rootSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val childSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val childTarget = activeChildComment?.clickTarget
    val childDraftKey = childTarget?.commentThreadKey()
    var childListResetToken by rememberSaveable(contentStateKey) { mutableIntStateOf(0) }
    val childListState = rememberSaveable(
        contentStateKey,
        childDraftKey,
        childListResetToken,
        saver = LazyListState.Saver,
    ) {
        LazyListState()
    }

    fun dismissRootComments() {
        pendingCommentId = null
        pendingChildComment = null
        activeChildComment = null
        rootListResetToken += 1
        childListResetToken += 1
        onDismiss()
    }

    fun updateCommentDraft(key: String, value: String) {
        commentDrafts = if (value.isEmpty()) {
            commentDrafts - key
        } else {
            commentDrafts + (key to value)
        }
    }

    fun updateCommentImageDrafts(key: String, value: List<CommentImageDraft>) {
        commentImageDrafts = if (value.isEmpty()) {
            commentImageDrafts - key
        } else {
            commentImageDrafts + (key to value)
        }
    }

    if (commentsVisible) {
        // 独立窗口会盖住主窗口里的全局翻页按钮，因此用独立窗口时要在弹层内显示翻页按钮。
        val rootUsesPlatformWindow = content !is Article
        MyModalBottomSheet(
            onDismissRequest = { dismissRootComments() },
            sheetState = rootSheetState,
            containerColor = sheetTokens.sheetBackground,
            properties = ModalBottomSheetProperties(
                shouldDismissOnBackPress = true,
                shouldDismissOnClickOutside = true,
            ),
            usePlatformWindow = rootUsesPlatformWindow,
        ) {
            CommentScreen(
                content = { content },
                sheetTitle = "评论",
                initialCommentId = pendingCommentId,
                onChildCommentClick = { commentItem ->
                    if (commentItem.clickTarget != null) {
                        pendingChildComment = null
                        activeChildComment = commentItem
                    }
                },
                commentInput = commentDrafts[contentStateKey].orEmpty(),
                onCommentInputChange = { updateCommentDraft(contentStateKey, it) },
                attachedImages = commentImageDrafts[contentStateKey].orEmpty(),
                onAttachedImagesChange = { updateCommentImageDrafts(contentStateKey, it) },
                listState = rootListState,
                pageTurnEnabled =
                    activeChildComment == null &&
                        (authorCommentPolicyAcknowledged || !isZhPlusAuthorContent),
                showPageTurnFab = rootUsesPlatformWindow,
                onInitialChildCommentResolved = { rootComment, childComment ->
                    pendingChildComment = childComment
                    activeChildComment = rootComment
                },
            )
        }
    }

    if (commentsVisible && activeChildComment != null && childTarget != null && childDraftKey != null) {
        val childUsesPlatformWindow = childTarget.article !is Article
        MyModalBottomSheet(
            onDismissRequest = {
                pendingChildComment = null
                activeChildComment = null
                childListResetToken += 1
            },
            sheetState = childSheetState,
            containerColor = sheetTokens.sheetBackground,
            properties = ModalBottomSheetProperties(
                shouldDismissOnBackPress = true,
                shouldDismissOnClickOutside = true,
            ),
            usePlatformWindow = childUsesPlatformWindow,
        ) {
            CommentScreen(
                content = { childTarget },
                sheetTitle = "回复",
                activeCommentItem = activeChildComment,
                onChildCommentClick = { },
                commentInput = commentDrafts[childDraftKey].orEmpty(),
                onCommentInputChange = { updateCommentDraft(childDraftKey, it) },
                attachedImages = commentImageDrafts[childDraftKey].orEmpty(),
                onAttachedImagesChange = { updateCommentImageDrafts(childDraftKey, it) },
                listState = childListState,
                initialComment = pendingChildComment,
                pageTurnEnabled = true,
                showPageTurnFab = childUsesPlatformWindow,
            )
        }
    }

    if (commentsVisible && isZhPlusAuthorContent && !authorCommentPolicyAcknowledged) {
        AppAlertDialog(
            modifier = Modifier.testTag(ZH_PLUS_AUTHOR_COMMENT_POLICY_DIALOG_TAG),
            onDismissRequest = {},
            title = { Text("评论区使用须知") },
            text = {
                Column {
                    Text(
                        "请勿通过知乎提交任何 Bug 反馈或功能建议。所有反馈仅在 GitHub Issues 处理；" +
                            "不要发送到任何交流群，也不要发送到知乎++作者的回答或想法评论区。",
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "评论区只可发布与当前回答或想法相关的内容。无关内容将被无视，严重时会被直接拉黑。",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            confirmButton = {
                AppTextButton(
                    modifier = Modifier.testTag(ZH_PLUS_AUTHOR_COMMENT_POLICY_CONFIRM_TAG),
                    onClick = {
                        settings.putBoolean(ZH_PLUS_AUTHOR_COMMENT_POLICY_ACKNOWLEDGED_KEY, true)
                        authorCommentPolicyAcknowledged = true
                    },
                ) {
                    Text("我已知晓并确认")
                }
            },
        )
    }
}

const val ZH_PLUS_AUTHOR_COMMENT_POLICY_ACKNOWLEDGED_KEY = "zhPlusAuthorCommentPolicyAcknowledged"
const val ZH_PLUS_AUTHOR_COMMENT_POLICY_DIALOG_TAG = "zh_plus_author_comment_policy_dialog"
const val ZH_PLUS_AUTHOR_COMMENT_POLICY_CONFIRM_TAG = "zh_plus_author_comment_policy_confirm"

private val activeChildCommentSaver = Saver<MutableState<CommentItem?>, List<String>>(
    save = { state ->
        val commentItem = state.value
        val target = commentItem?.clickTarget
        if (commentItem == null || target == null) {
            emptyList()
        } else {
            listOf(
                ZhihuJson.json.encodeToString(commentItem.item),
                ZhihuJson.json.encodeToString(target),
            )
        }
    },
    restore = { saved ->
        mutableStateOf(
            if (saved.size != 2) {
                null
            } else {
                runCatching {
                    CommentItem(
                        item = ZhihuJson.json.decodeFromString<DataHolder.Comment>(saved[0]),
                        clickTarget = ZhihuJson.json.decodeFromString<CommentHolder>(saved[1]),
                    )
                }.getOrNull()
            },
        )
    },
)
