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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node
import com.fleeksoft.ksoup.nodes.TextNode
import com.github.zly2006.zhihu.account.ZhihuAccountProfileSnapshot
import com.github.zly2006.zhihu.account.ZhihuAccountSession
import com.github.zly2006.zhihu.account.ZhihuRequestProfile
import com.github.zly2006.zhihu.account.createAccountHttpClient
import com.github.zly2006.zhihu.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.editor.UnknownImageFormatException
import com.github.zly2006.zhihu.editor.ZhihuImageUploadSource
import com.github.zly2006.zhihu.editor.isImagePickerSupported
import com.github.zly2006.zhihu.editor.rememberImagePickerLauncher
import com.github.zly2006.zhihu.editor.uploadZhihuImage
import com.github.zly2006.zhihu.markdown.rememberMarkdownImageModel
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.navigation.resolveContent
import com.github.zly2006.zhihu.platform.PlatformBackHandler
import com.github.zly2006.zhihu.platform.rememberExternalUrlOpener
import com.github.zly2006.zhihu.platform.rememberImagePreviewOpener
import com.github.zly2006.zhihu.platform.rememberImageSaver
import com.github.zly2006.zhihu.platform.rememberImageSharer
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.reading.ReadingCommentOrder
import com.github.zly2006.zhihu.reading.loadReadingPreferences
import com.github.zly2006.zhihu.reading.saveReadingPreferences
import com.github.zly2006.zhihu.ui.comment.CommentComposerDock
import com.github.zly2006.zhihu.ui.comment.CommentImageDraft
import com.github.zly2006.zhihu.ui.comment.CommentSheetHeader
import com.github.zly2006.zhihu.ui.comment.rememberCommentSheetTokens
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppCircularProgressIndicator
import com.github.zly2006.zhihu.ui.components.AppDropdownMenu
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.CommentAccountSelection
import com.github.zly2006.zhihu.ui.components.PageTurnFab
import com.github.zly2006.zhihu.ui.components.pageTurnContentEndMarker
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.subscreens.PREF_FONT_SIZE
import com.github.zly2006.zhihu.ui.subscreens.PREF_LINE_HEIGHT
import com.github.zly2006.zhihu.util.twoDigitString
import com.github.zly2006.zhihu.viewmodel.CommentItem
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import com.github.zly2006.zhihu.viewmodel.comment.BaseCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.ChildCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.CommentSortOrder
import com.github.zly2006.zhihu.viewmodel.comment.RootCommentViewModel
import com.github.zly2006.zhihu.viewmodel.rememberPaginationEnvironment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant

typealias CommentModel = CommentItem

const val COMMENT_SCREEN_LIST_TAG = "comment_screen_list"
const val COMMENT_REPLY_BANNER_TAG = "comment_reply_banner"
const val COMMENT_CANCEL_REPLY_TAG = "comment_cancel_reply"
const val COMMENT_INPUT_TAG = "comment_input"
const val COMMENT_EMOJI_BUTTON_TAG = "comment_emoji_button"
const val COMMENT_EMOJI_PICKER_TAG = "comment_emoji_picker"
const val COMMENT_EMOJI_ITEM_TAG_PREFIX = "comment_emoji_item_"
const val COMMENT_SEND_BUTTON_TAG = "comment_send_button"
const val COMMENT_SYNC_TO_PIN_TAG = "comment_sync_to_pin"
const val COMMENT_SYNC_TO_PIN_DEFAULT_PREFERENCE_KEY = "commentSyncToPinDefault"
const val COMMENT_STYLE_PREFERENCE_KEY = "commentStyle"
const val COMMENT_STYLE_DEFAULT = "default"
const val COMMENT_STYLE_COMPACT = "compact"
const val COMMENT_SORT_SCORE_TAG = "comment_sort_score"
const val COMMENT_SORT_TIME_TAG = "comment_sort_time"
const val COMMENT_IMAGE_MENU_OPEN_TAG = "comment_image_menu_open"
const val COMMENT_IMAGE_MENU_BROWSER_TAG = "comment_image_menu_browser"
const val COMMENT_IMAGE_MENU_SAVE_TAG = "comment_image_menu_save"
const val COMMENT_IMAGE_MENU_SHARE_TAG = "comment_image_menu_share"
const val COMMENT_DELETE_DIALOG_TAG = "comment_delete_dialog"
const val COMMENT_DELETE_CONFIRM_TAG = "comment_delete_confirm"
const val COMMENT_DELETE_CANCEL_TAG = "comment_delete_cancel"

enum class CommentImageMenuAction {
    Open,
    OpenInBrowser,
    Save,
    Share,
}

@Composable
fun SwipeToReplyContainer(
    modifier: Modifier = Modifier,
    onArchive: (() -> Unit)? = null, // 向右滑触发，传 null 则禁向右滑
    onReply: (() -> Unit)? = null, // 向左滑触发，传 null 则禁向左滑
    archiveIcon: ImageVector = Icons.Default.Archive,
    replyIcon: ImageVector = Icons.AutoMirrored.Filled.Reply,
    content: @Composable () -> Unit,
) {
    val offsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val density = LocalDensity.current
    val hapticFeedback = LocalHapticFeedback.current

    // 触发阈值 (60dp)
    val triggerThreshold = with(density) { 60.dp.toPx() }
    // 最大滑动距离 (100dp)
    val maxDragDistance = with(density) { 100.dp.toPx() }

    var hasVibrated by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxWidth(),
    ) {
        // --- 背景层 (图标) ---
        // 只有在发生位移时才计算显示逻辑
        if (offsetX.value != 0f) {
            val isRightSwipe = offsetX.value > 0

            // 计算进度 (0.0 ~ 1.0)
            val progress = (abs(offsetX.value) / triggerThreshold).coerceIn(0f, 1f)

            val iconScale = 0.5f + (0.5f * progress)

            // 决定背景颜色和对齐方式
            val align = if (isRightSwipe) Alignment.CenterStart else Alignment.CenterEnd
            val icon = if (isRightSwipe) archiveIcon else replyIcon
            val iconTint = if (isRightSwipe) Color.Gray else MaterialTheme.colorScheme.primary

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 16.dp),
                contentAlignment = align,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                        alpha = progress
                    },
                )
            }
        }

        // --- 前景层 (内容) ---
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .draggable(
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            val current = offsetX.value
                            // 加上阻尼系数 0.5
                            val target = current + delta * 0.5f

                            // --- 核心逻辑：判断是否允许滑动 ---
                            val isTryingToSwipeRight = target > 0
                            val isTryingToSwipeLeft = target < 0

                            val canSwipeRight = onArchive != null
                            val canSwipeLeft = onReply != null

                            // 如果试图向右滑但 onReply 为空 -> 强制为 0 (或保持在非正数)
                            // 如果试图向左滑但 onArchive 为空 -> 强制为 0 (或保持在非负数)
                            var newOffset = target

                            if (isTryingToSwipeRight && !canSwipeRight) {
                                newOffset = 0f
                            }
                            if (isTryingToSwipeLeft && !canSwipeLeft) {
                                newOffset = 0f
                            }

                            // 限制最大滑动距离 (正负方向)
                            if (newOffset > maxDragDistance) newOffset = maxDragDistance
                            if (newOffset < -maxDragDistance) newOffset = -maxDragDistance

                            // 应用位移
                            offsetX.snapTo(newOffset)

                            // --- 震动反馈逻辑 ---
                            // 绝对值超过阈值
                            if (abs(newOffset) >= triggerThreshold) {
                                if (!hasVibrated) {
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                    hasVibrated = true
                                }
                            } else {
                                hasVibrated = false
                            }
                        }
                    },
                    orientation = Orientation.Horizontal,
                    onDragStopped = {
                        val currentVal = offsetX.value

                        // 判断触发逻辑
                        if (currentVal >= triggerThreshold && onArchive != null) {
                            onArchive()
                        } else if (currentVal <= -triggerThreshold && onReply != null) {
                            onReply()
                        }

                        // 无论如何回弹归零
                        scope.launch {
                            offsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessLow,
                                ),
                            )
                            hasVibrated = false
                        }
                    },
                ),
        ) {
            content()
        }
    }
}

/**
 * 可点击的图片组件，支持点击查看和长按显示菜单
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ClickableImageWithMenu(
    imageUrl: String,
    modifier: Modifier = Modifier,
    contentDescription: String = "图片",
    contentScale: ContentScale = ContentScale.Fit,
    onAction: ((CommentImageMenuAction, String) -> Unit)? = null,
) {
    var showContextMenu by remember { mutableStateOf(false) }
    val openImagePreview = rememberImagePreviewOpener()
    val openExternalUrl = rememberExternalUrlOpener()
    val saveImage = rememberImageSaver()
    val shareImage = rememberImageSharer()

    PlatformBackHandler(enabled = showContextMenu) {
        showContextMenu = false
    }

    fun handleAction(action: CommentImageMenuAction) {
        if (onAction != null) {
            onAction(action, imageUrl)
            return
        }
        when (action) {
            CommentImageMenuAction.Open -> openImagePreview(imageUrl)
            CommentImageMenuAction.OpenInBrowser -> openExternalUrl(imageUrl)
            CommentImageMenuAction.Save -> saveImage(imageUrl)
            CommentImageMenuAction.Share -> shareImage(imageUrl)
        }
    }

    Box(
        modifier = modifier.combinedClickable(
            onClick = { handleAction(CommentImageMenuAction.Open) },
            onLongClick = { showContextMenu = true },
        ),
    ) {
        AsyncImage(
            model = rememberMarkdownImageModel(imageUrl),
            contentDescription = contentDescription,
            contentScale = contentScale,
            alignment = if (contentScale == ContentScale.Fit) Alignment.CenterStart else Alignment.Center,
            modifier = Modifier.fillMaxSize(),
        )

        AppDropdownMenu(
            expanded = showContextMenu,
            onDismissRequest = { showContextMenu = false },
        ) {
            AppDropdownMenuItem(
                modifier = Modifier.testTag(COMMENT_IMAGE_MENU_OPEN_TAG),
                text = { Text("查看图片") },
                onClick = {
                    handleAction(CommentImageMenuAction.Open)
                    showContextMenu = false
                },
            )
            AppDropdownMenuItem(
                modifier = Modifier.testTag(COMMENT_IMAGE_MENU_BROWSER_TAG),
                text = { Text("在浏览器中打开") },
                onClick = {
                    handleAction(CommentImageMenuAction.OpenInBrowser)
                    showContextMenu = false
                },
            )
            AppDropdownMenuItem(
                modifier = Modifier.testTag(COMMENT_IMAGE_MENU_SAVE_TAG),
                text = { Text("保存图片") },
                onClick = {
                    handleAction(CommentImageMenuAction.Save)
                    showContextMenu = false
                },
            )
            AppDropdownMenuItem(
                modifier = Modifier.testTag(COMMENT_IMAGE_MENU_SHARE_TAG),
                text = { Text("分享图片") },
                onClick = {
                    showContextMenu = false
                    handleAction(CommentImageMenuAction.Share)
                },
            )
        }
    }
}

/**
 * 评论列表与回复页面。
 *
 * 页面根据 [content] 指向的文章、问题、想法或片段选择对应评论 ViewModel，展示父评论和子评论层级，并提供发送回复、图片预览、
 * 长按图片菜单等交互。因为评论页经常以底部弹窗形式被其他页面嵌入，布局和状态不能假设自己拥有完整 NavHost。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentScreen(
    content: () -> NavDestination,
    sheetTitle: String? = null,
    initialCommentId: String? = null,
    activeCommentItem: CommentModel? = null,
    onChildCommentClick: (CommentModel) -> Unit,
    commentInput: String,
    onCommentInputChange: (String) -> Unit,
    attachedImages: List<CommentImageDraft> = emptyList(),
    onAttachedImagesChange: ((List<CommentImageDraft>) -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    initialComment: DataHolder.Comment? = null,
    onInitialChildCommentResolved: (CommentModel, DataHolder.Comment) -> Unit = { _, _ -> },
    pageTurnEnabled: Boolean = false,
    showPageTurnFab: Boolean = false,
) {
    val paginationEnvironment = rememberPaginationEnvironment(allowGuestAccess = false)
    val readingSettings = rememberSettingsStore()
    val commentStyle by rememberObservedSetting(readingSettings, COMMENT_STYLE_PREFERENCE_KEY) {
        getString(COMMENT_STYLE_PREFERENCE_KEY, COMMENT_STYLE_DEFAULT)
    }
    val isCompactCommentStyle = commentStyle == COMMENT_STYLE_COMPACT
    val defaultSyncToPin by rememberObservedSetting(readingSettings, COMMENT_SYNC_TO_PIN_DEFAULT_PREFERENCE_KEY) {
        getBoolean(COMMENT_SYNC_TO_PIN_DEFAULT_PREFERENCE_KEY, false)
    }
    val resolvedContent = content()
    val threadKey = resolvedContent.commentThreadKey()
    var localAttachedImages by remember(threadKey) {
        mutableStateOf(attachedImages)
    }
    val currentAttachedImages = if (onAttachedImagesChange != null) attachedImages else localAttachedImages
    val latestAttachedImages by rememberUpdatedState(currentAttachedImages)
    val latestOnAttachedImagesChange by rememberUpdatedState(onAttachedImagesChange)

    fun updateAttachedImages(transform: (List<CommentImageDraft>) -> List<CommentImageDraft>) {
        val next = transform(latestAttachedImages)
        val externalSetter = latestOnAttachedImagesChange
        if (externalSetter != null) {
            externalSetter(next)
        } else {
            localAttachedImages = next
        }
    }
    var nextAttachmentId by remember(threadKey) { mutableIntStateOf(0) }
    var syncToPin by remember(threadKey, defaultSyncToPin) {
        mutableStateOf(defaultSyncToPin)
    }
    val initialReadingCommentOrder = remember(readingSettings) {
        loadReadingPreferences(readingSettings).commentOrder
    }
    var isSending by remember { mutableStateOf(false) }
    val accountStore = rememberZhihuAccountStore()
    val userMessages = rememberUserMessageSink()
    val openImagePreview = rememberImagePreviewOpener()
    var selectedCommentAccount by remember(threadKey) {
        mutableStateOf<CommentAccountSelection?>(null)
    }
    var replyToComment by remember { mutableStateOf<CommentModel?>(null) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var commentPendingDeletion by remember { mutableStateOf<CommentModel?>(null) }
    var isDeletingComment by remember { mutableStateOf(false) }
    var deleteCommentError by remember { mutableStateOf<String?>(null) }
    var isCommentInputFocused by remember { mutableStateOf(false) }
    val pageTurnActive = pageTurnEnabled &&
        !showEmojiPicker &&
        !isCommentInputFocused &&
        commentPendingDeletion == null
    val pageTurnTarget = rememberPageTurnTarget(
        listState = listState,
        enabled = pageTurnActive,
    )
    val initialTargetId = initialCommentId ?: initialComment?.id
    val viewModelKey = resolvedContent.commentThreadKey() + initialTargetId?.let { ":initial:$it" }.orEmpty()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val commentInputFocusRequester = remember { FocusRequester() }
    var commentFieldValue by remember(resolvedContent) {
        mutableStateOf(
            TextFieldValue(
                text = commentInput,
                selection = TextRange(commentInput.length),
            ),
        )
    }
    val commentEmojis = rememberCommentEmojis()
    val emojiInlineContent = rememberCommentEmojiInlineContent(
        remember(commentEmojis) { commentEmojis.mapTo(mutableSetOf(), CommentEmoji::inlineKey) },
    )

    LaunchedEffect(commentInput) {
        if (commentInput != commentFieldValue.text) {
            commentFieldValue = TextFieldValue(
                text = commentInput,
                selection = TextRange(commentInput.length),
            )
        }
    }

    PlatformBackHandler(enabled = showEmojiPicker) {
        showEmojiPicker = false
    }

    // 根据内容类型选择合适的ViewModel
    val viewModel: BaseCommentViewModel = when (resolvedContent) {
        is CommentHolder -> remember(viewModelKey) {
            // 子评论不进行状态保存
            ChildCommentViewModel(resolvedContent, initialComment)
        }

        else -> viewModel(key = viewModelKey) {
            RootCommentViewModel(resolvedContent, initialCommentId).apply {
                sortOrder = when (initialReadingCommentOrder) {
                    ReadingCommentOrder.Score -> CommentSortOrder.SCORE
                    ReadingCommentOrder.Time -> CommentSortOrder.TIME
                }
            }
        }
    }
    val restoredListPosition = remember(resolvedContent) {
        listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
    }
    var restoredListPositionApplied by remember(resolvedContent) {
        mutableStateOf(restoredListPosition.first == 0 && restoredListPosition.second == 0)
    }
    LaunchedEffect(viewModel.allData.size) {
        if (!restoredListPositionApplied && viewModel.allData.isNotEmpty()) {
            // 子评论 ViewModel 异步重建且列表仍为空时，恢复的 LazyListState 会先被压回顶部；
            // 等回复数据到达后必须重新应用原位置。
            listState.scrollToItem(
                restoredListPosition.first.coerceAtMost(viewModel.allData.size),
                restoredListPosition.second,
            )
            restoredListPositionApplied = true
        }
    }
    val rootContent = when (resolvedContent) {
        is CommentHolder -> resolvedContent.article
        else -> resolvedContent
    }
    val initialChildComment = (viewModel as? RootCommentViewModel)?.initialChildComment
    var initialChildCommentHandled by remember(viewModelKey) { mutableStateOf(false) }
    LaunchedEffect(initialChildComment?.id, viewModel.allData.size) {
        if (!initialChildCommentHandled && initialChildComment != null) {
            val rootCommentId = initialChildComment.replyRootCommentId
            val rootComment = viewModel.allData.firstOrNull { it.id == rootCommentId }
            if (rootComment != null) {
                initialChildCommentHandled = true
                onInitialChildCommentResolved(
                    viewModel.createCommentItem(rootComment, rootContent),
                    initialChildComment,
                )
            }
        }
    }
    val tokens = rememberCommentSheetTokens()

    commentPendingDeletion?.let { target ->
        AppAlertDialog(
            modifier = Modifier.testTag(COMMENT_DELETE_DIALOG_TAG),
            onDismissRequest = {
                if (!isDeletingComment) {
                    commentPendingDeletion = null
                    deleteCommentError = null
                }
            },
            title = { Text("删除评论") },
            text = {
                Column {
                    Text("删除后无法恢复，确认删除这条评论吗？")
                    deleteCommentError?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                AppTextButton(
                    modifier = Modifier.testTag(COMMENT_DELETE_CONFIRM_TAG),
                    enabled = !isDeletingComment,
                    onClick = {
                        isDeletingComment = true
                        deleteCommentError = null
                        viewModel.deleteComment(
                            commentData = target.item,
                            environment = paginationEnvironment,
                            onSuccess = {
                                isDeletingComment = false
                                commentPendingDeletion = null
                            },
                            onFailure = { message ->
                                isDeletingComment = false
                                deleteCommentError = message
                            },
                        )
                    },
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                AppTextButton(
                    modifier = Modifier.testTag(COMMENT_DELETE_CANCEL_TAG),
                    enabled = !isDeletingComment,
                    onClick = {
                        commentPendingDeletion = null
                        deleteCommentError = null
                    },
                ) {
                    Text("取消")
                }
            },
        )
    }

    // 监控滚动位置以实现加载更多
    val loadMore = remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItemsCount = layoutInfo.totalItemsCount
            val lastVisibleItemIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0

            lastVisibleItemIndex >= totalItemsCount - 3 && !viewModel.isLoading && !viewModel.isEnd
        }
    }

    // 监控滚动加载更多
    LaunchedEffect(loadMore.value) {
        if (loadMore.value && viewModel.errorMessage == null) {
            viewModel.loadMore(paginationEnvironment)
        }
    }

    // 初始加载评论；若上次加载失败且列表为空，重开面板时自动重新请求。
    LaunchedEffect(resolvedContent) {
        if (viewModel.article.commentThreadKey() != resolvedContent.commentThreadKey()) {
            error("Internal Error: Detected content mismatch")
        }
        if (viewModel.errorMessage != null && viewModel.allData.isEmpty()) {
            viewModel.refresh(paginationEnvironment)
        } else if (viewModel.errorMessage == null) {
            viewModel.loadMore(paginationEnvironment)
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.loadEditorImageConfig(paginationEnvironment)
    }

    val coroutineScope = rememberCoroutineScope()

    fun uploadDraftImage(draft: CommentImageDraft) {
        coroutineScope.launch {
            runCatching {
                uploadZhihuImage(
                    environment = paginationEnvironment,
                    bytes = draft.picked.bytes,
                    mimeType = draft.picked.mimeType,
                    fileName = draft.picked.fileName,
                    source = ZhihuImageUploadSource.Comment,
                )
            }.onSuccess { uploaded ->
                updateAttachedImages { list ->
                    list.map { item ->
                        if (item.id == draft.id) {
                            item.copy(uploaded = uploaded, isUploading = false, errorMessage = null)
                        } else {
                            item
                        }
                    }
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                val message = if (error is UnknownImageFormatException) {
                    error.message ?: "无法识别图片格式"
                } else {
                    error.message ?: "图片上传失败"
                }
                userMessages.showShortMessage(message)
                updateAttachedImages { list ->
                    if (error is UnknownImageFormatException) {
                        list.filterNot { it.id == draft.id }
                    } else {
                        list.map { item ->
                            if (item.id == draft.id) {
                                item.copy(isUploading = false, errorMessage = message)
                            } else {
                                item
                            }
                        }
                    }
                }
            }
        }
    }

    val imagePickerLauncher = if (isImagePickerSupported) {
        rememberImagePickerLauncher { picked ->
            val maxCount = viewModel.editorImageConfig.pictureMaxCount
            if (maxCount <= 0) return@rememberImagePickerLauncher
            if (latestAttachedImages.size >= maxCount) {
                userMessages.showShortMessage("最多选取 $maxCount 张图片")
                return@rememberImagePickerLauncher
            }
            nextAttachmentId += 1
            val draft = CommentImageDraft(
                id = "img_$nextAttachmentId",
                picked = picked,
                isUploading = true,
            )
            updateAttachedImages { it + draft }
            uploadDraftImage(draft)
        }
    } else {
        null
    }

    fun handlePickImageClick() {
        val config = viewModel.editorImageConfig
        if (!config.canUploadPicture) {
            userMessages.showShortMessage(config.picturePermissionToast ?: "当前评论暂不支持发送图片")
            return
        }
        if (currentAttachedImages.size >= config.pictureMaxCount) {
            userMessages.showShortMessage("最多选取 ${config.pictureMaxCount} 张图片")
            return
        }
        imagePickerLauncher?.launch()
    }

    fun retryImageUpload(draftId: String) {
        val target = currentAttachedImages.firstOrNull { it.id == draftId } ?: return
        if (target.isUploading) return
        val retrying = target.copy(isUploading = true, errorMessage = null)
        updateAttachedImages { list -> list.map { if (it.id == draftId) retrying else it } }
        uploadDraftImage(retrying)
    }

    val hasPendingImageUpload = currentAttachedImages.any { it.isUploading }
    val hasFailedImageUpload = currentAttachedImages.any { it.errorMessage != null }
    val uploadedCommentImages = currentAttachedImages.mapNotNull { it.uploaded }
    val canSendComment = !isSending &&
        !hasPendingImageUpload &&
        !hasFailedImageUpload &&
        (commentFieldValue.text.isNotBlank() || uploadedCommentImages.isNotEmpty())

    // 发送身份仅包围这次提交；恢复源会话完成之前不允许再次发送。
    fun submitComment() {
        if (!canSendComment) return
        isSending = true
        val target = content()
        val text = commentFieldValue.text
        val imagesSnapshot = uploadedCommentImages
        val replyId = replyToComment?.item?.id
        val selected = if (isCompactCommentStyle) null else selectedCommentAccount
        coroutineScope.launch(Dispatchers.Main.immediate) {
            var sent = false
            try {
                val submit: suspend (ZhihuAccountSession?) -> Unit = { session ->
                    val cookies = session?.cookies?.toMutableMap()
                    val client = session?.let { createAccountHttpClient(requireNotNull(cookies), it.userAgent) }
                    try {
                        val environment = if (client == null) {
                            paginationEnvironment
                        } else {
                            object : ZhihuApiEnvironment {
                                override val accountClient = null

                                override fun httpClient(profile: ZhihuRequestProfile) = client

                                override fun authenticatedCookies(): Map<String, String> = requireNotNull(cookies)

                                override suspend fun handleFetchFailure(tag: String?, error: Exception) =
                                    paginationEnvironment.handleFetchFailure(tag, error)
                            }
                        }
                        sent = viewModel.submitComment(
                            content = target,
                            commentText = text,
                            environment = environment,
                            replyToCommentId = replyId,
                            syncToPin = !isCompactCommentStyle && syncToPin && rootContent !is SegmentCommentHolder,
                            images = imagesSnapshot,
                        )
                    } finally {
                        client?.close()
                    }
                }
                if (selected == null) {
                    submit(null)
                } else {
                    accountStore.withCommentIdentity(
                        selected.sourceAccountId,
                        ZhihuAccountProfileSnapshot(
                            id = selected.identity.id,
                            name = selected.identity.name,
                            urlToken = selected.identity.urlToken,
                            avatarUrl = selected.identity.avatarUrl,
                        ),
                        block = submit,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = if (sent) "评论已发送，恢复原账号失败，请联网后重试" else e.message ?: "评论发送失败"
                userMessages.showLongMessage(message)
            } finally {
                if (sent) {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    commentFieldValue = TextFieldValue("")
                    onCommentInputChange("")
                    updateAttachedImages { emptyList() }
                    syncToPin = defaultSyncToPin
                    replyToComment = null
                    showEmojiPicker = false
                    coroutineScope.launch { listState.animateScrollToItem(0, 0) }
                }
                isSending = false
            }
        }
    }

    val listScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.sheetBackground),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            CommentSheetHeader(
                title = sheetTitle,
                showSortSwitcher = activeCommentItem == null && viewModel.commentClosedMessage == null,
                sortOrder = viewModel.sortOrder,
                onSortOrderChange = { newOrder ->
                    viewModel.changeSortOrder(newOrder, paginationEnvironment)
                    saveReadingPreferences(
                        readingSettings,
                        loadReadingPreferences(readingSettings).copy(
                            commentOrder = when (newOrder) {
                                CommentSortOrder.SCORE -> ReadingCommentOrder.Score
                                CommentSortOrder.TIME -> ReadingCommentOrder.Time
                            },
                        ),
                    )
                },
                showBottomDivider = listScrolled,
                tokens = tokens,
            )

            Box(modifier = Modifier.weight(1f)) {
                when {
                    viewModel.isLoading && viewModel.allData.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            AppCircularProgressIndicator()
                        }
                    }

                    viewModel.errorMessage != null && viewModel.allData.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(viewModel.errorMessage!!, color = MaterialTheme.colorScheme.error)
                        }
                    }

                    activeCommentItem == null && viewModel.allData.isEmpty() -> {
                        // activeCommentItem != null 的空态在下面的 LazyColumn 中处理。
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(viewModel.commentClosedMessage ?: "暂无评论")
                        }
                    }

                    else -> {
                        @Composable
                        fun Comment(
                            commentItem: CommentModel,
                            modifier: Modifier = Modifier,
                            allowDelete: Boolean = true,
                            onChildCommentClick: (CommentModel) -> Unit,
                        ) {
                            var isLiked by remember { mutableStateOf(commentItem.item.liked) }
                            var likeCount by remember { mutableIntStateOf(commentItem.item.likeCount) }
                            var isLikeLoading by remember { mutableStateOf(false) }

                            Column(modifier = modifier) {
                                CommentItem(
                                    comment = commentItem,
                                    isLiked = isLiked,
                                    likeCount = likeCount,
                                    isLikeLoading = isLikeLoading,
                                    toggleLike = {
                                        viewModel.toggleLikeComment(
                                            commentData = commentItem.item,
                                            environment = paginationEnvironment,
                                        ) {
                                            val newLikeState = !isLiked
                                            isLiked = newLikeState
                                            likeCount += if (newLikeState) 1 else -1
                                            commentItem.item.liked = newLikeState
                                            commentItem.item.likeCount = likeCount
                                        }
                                    },
                                    onChildCommentClick = onChildCommentClick,
                                    onDelete = if (allowDelete && commentItem.item.canDelete) {
                                        {
                                            commentPendingDeletion = commentItem
                                            deleteCommentError = null
                                        }
                                    } else {
                                        null
                                    },
                                )

                                // 在根评论区时 子评论预览卡片
                                if (activeCommentItem == null && commentItem.item.childCommentCount > 0) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 44.dp, top = 8.dp),
                                        shape = tokens.nestedReplyShape,
                                        color = tokens.nestedReplyContainer,
                                        tonalElevation = 0.dp,
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            if (commentItem.item.childComments.isNotEmpty()) {
                                                commentItem.item.childComments.forEach { childComment ->
                                                    var liked by remember { mutableStateOf(childComment.liked) }
                                                    var likeCount by remember { mutableIntStateOf(childComment.likeCount) }
                                                    val childCommentItem = CommentModel(
                                                        item = childComment,
                                                        clickTarget = null, // 子评论不需要点击跳转
                                                    )
                                                    CommentItem(
                                                        comment = childCommentItem,
                                                        modifier = Modifier.testTag("comment_row_${childComment.id}"),
                                                        isLiked = liked,
                                                        likeCount = likeCount,
                                                        toggleLike = {
                                                            viewModel.toggleLikeComment(
                                                                commentData = childCommentItem.item,
                                                                environment = paginationEnvironment,
                                                            ) {
                                                                val newLikeState = !liked
                                                                liked = newLikeState
                                                                likeCount += if (newLikeState) 1 else -1
                                                                childCommentItem.item.liked = newLikeState
                                                                childCommentItem.item.likeCount = likeCount
                                                            }
                                                        },
                                                        onChildCommentClick = onChildCommentClick,
                                                        onDelete = if (childComment.canDelete) {
                                                            {
                                                                commentPendingDeletion = childCommentItem
                                                                deleteCommentError = null
                                                            }
                                                        } else {
                                                            null
                                                        },
                                                    )
                                                }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onChildCommentClick(commentItem) }
                                                    .testTag("comment_child_button_${commentItem.item.id}")
                                                    .padding(vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "查看全部 ${commentItem.item.childCommentCount} 条回复",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                                Icon(
                                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                    contentDescription = "查看子评论",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .pageTurnViewportWithGuide(pageTurnTarget)
                                .testTag(COMMENT_SCREEN_LIST_TAG),
                            contentPadding = PaddingValues(bottom = 16.dp, start = 16.dp, end = 16.dp, top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (activeCommentItem != null) {
                                item(
                                    key = "active_${activeCommentItem.item.id}",
                                ) {
                                    Column(
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            fadeOutSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            placementSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                            ),
                                        ),
                                    ) {
                                        Comment(activeCommentItem, allowDelete = false) { }
                                        Spacer(Modifier.height(10.dp))
                                        HorizontalDivider(thickness = 0.5.dp, color = tokens.separatorColor)
                                        if (viewModel.allData.isEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 32.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    // activeCommentItem 非空时这里展示的是子评论回复列表。
                                                    "暂无回复",
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            items(
                                items = viewModel.allData,
                                key = { it.id },
                            ) { dto ->
                                val commentItem = viewModel.createCommentItem(dto, article = rootContent)
                                SwipeToReplyContainer(
                                    modifier = Modifier.testTag("comment_row_${dto.id}"),
                                    onReply = {
                                        if (activeCommentItem == null) {
                                            if (commentItem.clickTarget != null) {
                                                onChildCommentClick(commentItem)
                                            }
                                        } else {
                                            // 滑动回复时设置回复目标。
                                            replyToComment = commentItem
                                        }
                                    },
                                ) {
                                    Comment(
                                        commentItem,
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            fadeOutSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            placementSpec = spring(
                                                stiffness = Spring.StiffnessMediumLow,
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                            ),
                                        ),
                                    ) { _ ->
                                        if (activeCommentItem == null) {
                                            if (commentItem.clickTarget != null) {
                                                onChildCommentClick(commentItem)
                                            }
                                        } else {
                                            // 滑动回复时设置回复目标。
                                            replyToComment = commentItem
                                        }
                                    }
                                }
                            }

                            if (viewModel.isEnd && viewModel.allData.isNotEmpty()) {
                                pageTurnContentEndMarker()
                            }

                            if (viewModel.isLoading && viewModel.allData.isNotEmpty()) {
                                item(key = "loading_indicator") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        AppCircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 作者关闭评论后没有可发送的内容，不再保留输入栏。
            if (viewModel.commentClosedMessage != null) return@Column
            CommentComposerDock(
                tokens = tokens,
                isCompact = isCompactCommentStyle,
                replyToAuthorName = replyToComment?.item?.author?.name,
                onCancelReply = { replyToComment = null },
                commentFieldValue = commentFieldValue,
                onCommentFieldValueChange = {
                    commentFieldValue = it
                    onCommentInputChange(it.text)
                },
                focusRequester = commentInputFocusRequester,
                isFocused = isCommentInputFocused,
                onFocusChanged = { focused ->
                    isCommentInputFocused = focused
                    if (focused) showEmojiPicker = false
                },
                attachedImages = currentAttachedImages,
                imageConfig = viewModel.editorImageConfig,
                isImagePickerAvailable = isImagePickerSupported,
                onPickImage = ::handlePickImageClick,
                onRemoveImage = { id ->
                    updateAttachedImages { list -> list.filterNot { it.id == id } }
                },
                onRetryImageUpload = ::retryImageUpload,
                onPreviewUploadedImage = openImagePreview::invoke,
                showEmojiPicker = showEmojiPicker,
                onToggleEmojiPicker = {
                    if (showEmojiPicker) {
                        showEmojiPicker = false
                        commentInputFocusRequester.requestFocus()
                        keyboardController?.show()
                    } else {
                        focusManager.clearFocus(force = true)
                        keyboardController?.hide()
                        showEmojiPicker = true
                    }
                },
                commentEmojis = commentEmojis,
                emojiInlineContent = emojiInlineContent,
                showSyncToPin = rootContent !is SegmentCommentHolder,
                syncToPin = syncToPin,
                onToggleSyncToPin = { syncToPin = it },
                selectedCommentAccount = selectedCommentAccount,
                onSelectCommentAccount = { selectedCommentAccount = it },
                isSending = isSending,
                canSend = canSendComment,
                onSend = { submitComment() },
            )
        }
        if (showPageTurnFab) {
            PageTurnFab(
                preferenceName = "fabPageTurnComment",
            )
        }
    }
}

internal fun NavDestination.commentThreadKey(): String = when (this) {
    is Article -> "article:$type:$id"
    is Pin -> "pin:$id"
    is Question -> "question:$questionId"
    is SegmentCommentHolder -> "segment:$contentType:$contentId:$segmentId"
    is CommentHolder -> "comment:$commentId:${article.commentThreadKey()}"
    else -> "comment:${this::class.qualifiedName}:${hashCode()}"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommentItem(
    comment: CommentModel,
    modifier: Modifier = Modifier,
    isLiked: Boolean = false,
    likeCount: Int = 0,
    isLikeLoading: Boolean = false,
    toggleLike: () -> Unit = {},
    onChildCommentClick: (CommentModel) -> Unit,
    onImageMenuAction: ((CommentImageMenuAction, String) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val navigator = LocalNavigator.current
    val commentData = comment.item
    val authorPerson =
        Person(
            id = commentData.author.id,
            name = commentData.author.name,
            urlToken = commentData.author.urlToken,
        )
    var showMoreMenu by remember(commentData.id) { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        // 作者信息
        Row(
            modifier = Modifier.fillMaxWidth(),
        ) {
            // 头像
            AsyncImage(
                model = commentData.author.avatarUrl,
                contentDescription = "头像",
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { navigator.onNavigate(authorPerson) },
                contentScale = ContentScale.Crop,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(
                verticalArrangement = Arrangement.Top,
                modifier = Modifier,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 作者名
                    Text(
                        text = commentData.author.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        modifier = Modifier
                            .testTag("comment_author_${commentData.id}")
                            .clickable { navigator.onNavigate(authorPerson) },
                    )

                    val authorTag = comment.item.authorTag
                        .firstOrNull()
                        ?.get("text")
                        ?.jsonPrimitive
                        ?.contentOrNull

                    if (authorTag != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        AuthorTag(authorTag)
                    }

                    val replyToAuthor = commentData.replyToAuthor
                    if (replyToAuthor != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "回复",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = replyToAuthor.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            modifier = Modifier
                                .testTag("comment_reply_to_author_${commentData.id}")
                                .clickable {
                                    navigator.onNavigate(
                                        Person(
                                            id = replyToAuthor.id,
                                            name = replyToAuthor.name,
                                            urlToken = replyToAuthor.urlToken,
                                        ),
                                    )
                                },
                        )
                    }
                }

                val document = Ksoup.parseBodyFragment(commentData.content)
                val commentImages = remember(commentData.content) {
                    document
                        .select("a.comment_img, a.comment_gif, a.comment_sticker")
                        .mapNotNull { it.attr("href").takeIf(String::isNotBlank) }
                        .distinct()
                }
                // 收集所有使用的emoji
                val emojisUsed = remember { mutableSetOf<String>() }
                val openExternalUrl = rememberExternalUrlOpener()
                val string = remember(commentData.content) {
                    emojisUsed.clear()
                    buildAnnotatedString {
                        val stripped = document.body().clone()
                        stripped.select("a.comment_img").forEach { it.remove() }
                        stripped.select("a.comment_gif").forEach { it.remove() }
                        stripped.select("a.comment_sticker").forEach { it.remove() }
                        dfsSimple(
                            node = stripped,
                            onNavigate = navigator.onNavigate,
                            openExternalUrl = openExternalUrl::invoke,
                            componentUsed = emojisUsed,
                        )
                    }
                }

                // 创建inlineContent映射
                val inlineContent = rememberCommentEmojiInlineContent(emojisUsed)

                Column {
                    val settings = rememberSettingsStore()
                    val fontSizePercent = remember { settings.getInt(PREF_FONT_SIZE, 100) }
                    val lineHeightPercent = remember { settings.getInt(PREF_LINE_HEIGHT, 160) }
                    if (string.text.isNotBlank()) {
                        SelectionContainer(
                            modifier = Modifier.commentSelectionWorkaround(),
                        ) {
                            Text(
                                text = string,
                                fontSize = 16.sp * fontSizePercent / 100,
                                lineHeight = 16.sp * fontSizePercent / 100 * lineHeightPercent / 100,
                                inlineContent = inlineContent,
                            )
                        }
                    }
                    if (commentImages.size == 1) {
                        ClickableImageWithMenu(
                            imageUrl = commentImages.first(),
                            modifier = Modifier
                                .testTag("comment_image_${commentData.id}")
                                .padding(top = 8.dp)
                                .sizeIn(maxHeight = 140.dp, maxWidth = 240.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentDescription = "评论图片",
                            onAction = onImageMenuAction,
                        )
                    } else if (commentImages.size > 1) {
                        FlowRow(
                            modifier = Modifier.padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            commentImages.forEachIndexed { index, url ->
                                val tag = if (index == 0) {
                                    "comment_image_${commentData.id}"
                                } else {
                                    "comment_image_${commentData.id}_$index"
                                }
                                ClickableImageWithMenu(
                                    imageUrl = url,
                                    modifier = Modifier
                                        .testTag(tag)
                                        .size(92.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentDescription = "评论图片 ${index + 1}",
                                    contentScale = ContentScale.Crop,
                                    onAction = onImageMenuAction,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 底部信息栏
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 44.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // 时间
            val formattedTime = remember(commentData.createdTime) {
                formatCommentTime(commentData.createdTime)
            }

            Text(
                text = formattedTime,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val ipInfo = comment.item.commentTag
                .firstOrNull {
                    it.type == "ip_info"
                }?.text
            if (ipInfo != null) {
                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = ipInfo,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (onDelete != null) {
                Box {
                    AppIconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier
                            .size(24.dp)
                            .testTag("comment_more_button_${commentData.id}"),
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "更多操作",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppDropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                    ) {
                        AppDropdownMenuItem(
                            modifier = Modifier.testTag("comment_delete_menu_item_${commentData.id}"),
                            text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                onDelete()
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            // 回复按钮
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .testTag("comment_reply_button_${commentData.id}")
                    .clickable { onChildCommentClick(comment) },
            ) {
                Spacer(modifier = Modifier.width(4.dp))
                Column(
                    modifier = Modifier.height(24.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Comment,
                        contentDescription = "回复",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                if (comment.item.childCommentCount > 0) {
                    Text(
                        text = comment.item.childCommentCount.toString(),
                        modifier = Modifier.testTag("comment_reply_count_${commentData.id}"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // 点赞
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .testTag("comment_like_button_${commentData.id}")
                    .clickable(enabled = !isLikeLoading) { toggleLike() },
            ) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    if (isLiked) {
                        Icons.Filled.ThumbUp
                    } else {
                        Icons.Outlined.ThumbUp
                    },
                    contentDescription = "点赞",
                    modifier = Modifier.size(16.dp),
                    tint = if (isLiked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = likeCount.toString(),
                    modifier = Modifier.testTag("comment_like_count_${commentData.id}"),
                    fontSize = 12.sp,
                    color = if (isLiked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
        }
    }
}

private fun formatCommentTime(createdTimeSeconds: Long): String {
    val zone = TimeZone.currentSystemDefault()
    val dateTime = Instant.fromEpochSeconds(createdTimeSeconds).toLocalDateTime(zone)
    val now = Clock.System.now().toLocalDateTime(zone)
    return when {
        dateTime.date == now.date -> dateTime.formatHms()
        dateTime.year == now.year -> "${dateTime.month.number.twoDigitString()}-${dateTime.day.twoDigitString()} ${dateTime.formatHms()}"
        else -> "${dateTime.year}-${dateTime.month.number.twoDigitString()}-${dateTime.day.twoDigitString()} ${dateTime.formatHms()}"
    }
}

private fun LocalDateTime.formatHms(): String =
    "${hour.twoDigitString()}:${minute.twoDigitString()}:${second.twoDigitString()}"

private fun AnnotatedString.Builder.processTextWithEmoji(
    text: String,
    componentUsed: MutableSet<String>?,
) {
    var buffer = StringBuilder()
    var emojiBuffer = StringBuilder()
    var isEmoji = false

    for (ch in text) {
        if (ch == '[') {
            if (buffer.isNotEmpty()) {
                append(buffer.toString())
                buffer = StringBuilder()
            }
            isEmoji = true
            emojiBuffer.append(ch)
        } else if (ch == ']') {
            if (isEmoji) {
                emojiBuffer.append(ch)
                val placeholder = emojiBuffer.toString()
                val emojiKey = commentEmojiInlineKey(placeholder)
                if (emojiKey != null) {
                    appendInlineContent(emojiKey, placeholder)
                    componentUsed?.add(emojiKey)
                } else {
                    append(placeholder)
                }
                emojiBuffer = StringBuilder()
                isEmoji = false
            } else {
                buffer.append(ch)
            }
        } else {
            if (isEmoji) {
                emojiBuffer.append(ch)
            } else {
                buffer.append(ch)
            }
        }
    }

    if (buffer.isNotEmpty()) {
        append(buffer.toString())
    }
    if (isEmoji && emojiBuffer.isNotEmpty()) {
        append(emojiBuffer.toString())
    }
}

fun AnnotatedString.Builder.dfsSimple(
    node: Node,
    onNavigate: (NavDestination) -> Unit,
    openExternalUrl: (String) -> Unit,
    componentUsed: MutableSet<String>? = null,
) {
    when (node) {
        is Element -> {
            when (node.tagName()) {
                "br" -> append("\n")
                "a" -> {
                    val href = node.attr("href")
                    val linkText = node.text()
                    if (linkText.isNotEmpty()) {
                        withLink(
                            LinkAnnotation.Clickable(
                                href,
                                TextLinkStyles(style = SpanStyle(color = Color(0xff66CCFF))),
                            ) {
                                resolveContent(href)?.let(onNavigate) ?: openExternalUrl(href)
                            },
                        ) {
                            append(linkText)
                        }
                    }
                }

                else -> node.childNodes().forEach {
                    dfsSimple(it, onNavigate, openExternalUrl, componentUsed)
                }
            }
        }

        is TextNode -> processTextWithEmoji(node.text(), componentUsed)
        else -> append(node.outerHtml())
    }
}

@Composable
fun AuthorTag(authorTag: String) {
    val tokens = rememberCommentSheetTokens()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tokens.authorTagContainer)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = authorTag,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            color = tokens.authorTagContent,
        )
    }
}
