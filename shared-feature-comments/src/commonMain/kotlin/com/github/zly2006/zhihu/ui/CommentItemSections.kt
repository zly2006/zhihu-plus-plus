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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppMoreMenu
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.LocalFeedItemSurfaceColor
import com.github.zly2006.zhihu.ui.components.RecordedVoiceComment
import com.github.zly2006.zhihu.ui.components.VoiceCommentPlayer
import com.github.zly2006.zhihu.ui.components.contentClickable
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.util.formatCompactCount
import com.github.zly2006.zhihu.viewmodel.CommentItem
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Composable
internal fun CommentItemHeader(
    comment: CommentItem,
    authorPerson: Person,
    quotedSentence: String?,
    onNavigate: (NavDestination) -> Unit,
) {
    val commentData = comment.item
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space4),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        CommentAuthorName(
            text = commentData.author.name,
            modifier = Modifier
                .testTag("comment_author_${commentData.id}")
                .contentClickable(onClickLabel = CommentsStrings.openProfile) { onNavigate(authorPerson) },
        )

        val authorTag = comment.item.authorTag
            .firstOrNull()
            ?.get("text")
            ?.jsonPrimitive
            ?.contentOrNull

        if (authorTag != null) {
            AuthorTag(authorTag)
        }

        val replyToAuthor = commentData.replyToAuthor
        if (replyToAuthor != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space4), verticalAlignment = Alignment.CenterVertically) {
                Text(CommentsStrings.reply, style = LocalAppSkinTokens.current.body2, color = LocalAppSkinTokens.current.onSurfaceVariantSummary)
                CommentAuthorName(
                    text = replyToAuthor.name,
                    modifier = Modifier
                        .testTag("comment_reply_to_author_${commentData.id}")
                        .contentClickable(onClickLabel = CommentsStrings.openProfile) {
                            onNavigate(Person(id = replyToAuthor.id, name = replyToAuthor.name, urlToken = replyToAuthor.urlToken))
                        },
                )
            }
        }
    }

    if (!quotedSentence.isNullOrBlank()) {
        Surface(
            color = LocalAppSkinTokens.current.surfaceContainerHigh,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().padding(vertical = AppDimens.Space8),
        ) {
            Text(
                text = "“$quotedSentence”",
                style = LocalAppSkinTokens.current.footnote1,
                color = LocalAppSkinTokens.current.onSurfaceVariantSummary,
                modifier = Modifier.padding(AppDimens.Space12).testTag("comment_sentence_quote_${commentData.id}"),
            )
        }
    }
}

@Composable
internal fun CommentAuthorName(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, fontWeight = FontWeight.Bold, fontSize = 16.sp)
}

@Composable
internal fun CommentItemText(
    commentId: String,
    string: AnnotatedString,
    inlineContent: Map<String, InlineTextContent>,
    textStyle: TextStyle,
    density: Density,
    canExpand: Boolean,
    isFolded: Boolean,
    collapsedTextHeight: Int,
    isContentExpanded: Boolean,
    onTextLayout: (TextLayoutResult) -> Unit,
    onToggleExpanded: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth().animateContentSize().clipToBounds()) {
        SelectionContainer(
            modifier = Modifier.commentSelectionWorkaround().then(if (canExpand) Modifier.padding(bottom = 32.dp) else Modifier),
        ) {
            Text(
                text = string,
                style = textStyle,
                inlineContent = inlineContent,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isFolded && collapsedTextHeight > 0) {
                            Modifier.height(with(density) { collapsedTextHeight.toDp() })
                        } else {
                            Modifier
                        },
                    ),
                onTextLayout = onTextLayout,
            )
        }
        if (isFolded) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(with(density) { collapsedTextHeight.toDp() })
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, LocalFeedItemSurfaceColor.current),
                        ),
                    ),
            )
        }
        if (canExpand) {
            AppTextButton(
                text = if (isContentExpanded) CommentsStrings.collapse else CommentsStrings.expand,
                onClick = onToggleExpanded,
                modifier = Modifier.align(Alignment.BottomStart).testTag("comment_expand_$commentId"),
            )
        }
    }
}

@Composable
internal fun ColumnScope.CommentItemMedia(
    comment: CommentItem,
    commentImages: List<CommentImageItem>,
    commentStickers: List<String>,
    isFolded: Boolean,
    localVoice: RecordedVoiceComment?,
    voicePlayer: VoiceCommentPlayer,
) {
    val commentData = comment.item
    AnimatedVisibility(visible = !isFolded) {
        Column {
            if (commentStickers.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    commentStickers.forEach { stickerUrl ->
                        ClickableImageWithMenu(
                            imageUrl = stickerUrl,
                            modifier = Modifier
                                .size(120.dp)
                                .clip(RoundedCornerShape(6.dp)),
                            contentDescription = CommentsStrings.commentSticker,
                        )
                    }
                }
            }
            CommentImageGrid(
                images = commentImages,
                modifier = Modifier
                    .testTag("comment_image_${commentData.id}")
                    .padding(top = 8.dp),
            )
            commentData.voiceInfo?.let { voice -> VoiceCommentBubble(voice, localVoice, voicePlayer) }
        }
    }
}

@Composable
private fun CommentItemMoreMenu(
    id: String,
    tagPrefix: String,
    deleteEnabled: Boolean,
    onDelete: (() -> Unit)?,
    onReport: (() -> Unit)?,
    onViewContent: (() -> Unit)?,
) {
    var expanded by remember(tagPrefix, id) { mutableStateOf(false) }
    AppMoreMenu(
        expanded = expanded,
        onExpand = { expanded = true },
        onDismissRequest = { expanded = false },
        enabled = onDelete != null || onReport != null || onViewContent != null,
        contentDescription = CommentsStrings.moreActions,
        modifier = Modifier.testTag("${tagPrefix}_more_button_$id"),
        menuModifier = Modifier.testTag("${tagPrefix}_more_menu_$id"),
        renderInRootScaffold = false,
    ) {
        if (onViewContent != null) {
            AppDropdownMenuItem(
                modifier = Modifier.testTag("${tagPrefix}_detail_$id"),
                text = { Text(ReaderStrings.viewContent) },
                leadingIcon = { AppIcon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                onClick = {
                    expanded = false
                    onViewContent()
                },
            )
        }
        if (onDelete != null) {
            val deleteColor = if (deleteEnabled) MaterialTheme.colorScheme.error else LocalAppSkinTokens.current.disabledOnSurface
            AppDropdownMenuItem(
                modifier = Modifier.testTag("${tagPrefix}_delete_menu_item_$id"),
                enabled = deleteEnabled,
                text = { Text(CommentsStrings.delete, color = deleteColor) },
                leadingIcon = { AppIcon(Icons.Default.Delete, contentDescription = null, tint = deleteColor) },
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
        if (onReport != null) {
            AppDropdownMenuItem(
                modifier = Modifier.testTag("${tagPrefix}_report_menu_item_$id"),
                text = { Text(CommentsStrings.report) },
                leadingIcon = { AppIcon(Icons.Filled.Report, contentDescription = null) },
                onClick = {
                    expanded = false
                    onReport()
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CommentItemActions(
    id: String,
    isLiked: Boolean?,
    likeCount: Int?,
    onLike: (() -> Unit)?,
    replyCount: Int?,
    replyDescription: String,
    onReplies: (() -> Unit)?,
    onReport: (() -> Unit)?,
    tagPrefix: String = "comment",
    onViewContent: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    deleteEnabled: Boolean = true,
) {
    BoxWithConstraints {
        val tokens = LocalAppSkinTokens.current
        val actionContentColor = if (settingSkinIsMiuix()) tokens.onSurface else tokens.onSurfaceVariantActions
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val likeLabel = likeCount?.let(::formatCompactCount).orEmpty()
        val replyLabel = replyCount?.takeIf { it > 0 }?.let(::formatCompactCount).orEmpty()
        val target = AppDimens.TouchTarget
        val gap = ButtonGroupDefaults.ConnectedSpaceBetween

        fun chipWidth(label: String) = if (label.isEmpty()) {
            target
        } else {
            with(density) {
                val textWidth = measurer
                    .measure(label, tokens.footnote2, softWrap = false)
                    .size.width
                    .toDp()
                maxOf(target, textWidth + AppDimens.Space16 + AppDimens.Space4 + AppDimens.Space8 * 2)
            }
        }
        val likeWidth = chipWidth(likeLabel)
        val replyWidth = chipWidth(replyLabel)
        val showCounts = maxWidth >= target + AppDimens.Space4 + likeWidth + gap + replyWidth
        val minimumWidth = target * 3 + AppDimens.Space4 + gap
        Row(
            modifier = if (maxWidth < minimumWidth) Modifier.horizontalScroll(rememberScrollState()) else Modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CommentItemMoreMenu(id, tagPrefix, deleteEnabled, onDelete, onReport, onViewContent)
            Spacer(Modifier.width(AppDimens.Space4))
            AppButton(
                onClick = { onLike?.invoke() },
                enabled = onLike != null,
                modifier = Modifier
                    .width(if (showCounts) likeWidth else target)
                    .heightIn(min = target)
                    .testTag("${tagPrefix}_like_button_$id")
                    .semantics {
                        contentDescription = if (isLiked == true) CommentsStrings.unlike else CommentsStrings.like
                        if (isLiked != null) selected = isLiked
                        if (likeCount != null) {
                            stateDescription = if (isLiked == true) CommentsStrings.likedCount(likeCount) else likeCount.toString()
                        } else if (isLiked == true) {
                            stateDescription = ContentStrings.liked
                        }
                    },
                shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                containerColor = if (isLiked == true) tokens.primary else tokens.surfaceContainerHigh,
                contentColor = if (isLiked == true) tokens.onPrimary else actionContentColor,
                contentPadding = PaddingValues(horizontal = AppDimens.Space8),
            ) {
                AppIcon(if (isLiked == true) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                if (showCounts && likeLabel.isNotEmpty()) {
                    Spacer(Modifier.width(AppDimens.Space4))
                    Text(likeLabel, Modifier.testTag("${tagPrefix}_like_count_$id"), style = tokens.footnote2, maxLines = 1, softWrap = false)
                }
            }
            Spacer(Modifier.width(gap))
            CommentActionPill(
                onClick = { onReplies?.invoke() },
                enabled = onReplies != null,
                modifier = Modifier
                    .width(if (showCounts) replyWidth else target)
                    .heightIn(min = target)
                    .testTag("${tagPrefix}_reply_button_$id")
                    .semantics {
                        contentDescription = replyDescription
                        if (replyCount != null && replyCount > 0) stateDescription = CommentsStrings.viewChildCommentCount(replyCount)
                    },
                shape = ButtonGroupDefaults.connectedTrailingButtonShape,
            ) {
                AppIcon(Icons.AutoMirrored.Outlined.Comment, contentDescription = null, modifier = Modifier.size(16.dp))
                if (showCounts && replyLabel.isNotEmpty()) {
                    Spacer(Modifier.width(AppDimens.Space4))
                    Text(replyLabel, Modifier.testTag("${tagPrefix}_reply_count_$id"), style = tokens.footnote2, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** 评论行的中性动作；不为没有回调的统计数字提供按钮语义。 */
@Composable
internal fun CommentActionPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(50),
    content: @Composable RowScope.() -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    AppButton(
        onClick = onClick,
        modifier = modifier.sizeIn(minWidth = AppDimens.TouchTarget, minHeight = AppDimens.TouchTarget),
        enabled = enabled,
        shape = shape,
        containerColor = skin.surfaceContainerHigh,
        contentColor = if (settingSkinIsMiuix()) skin.onSurface else skin.onSurfaceVariantActions,
        contentPadding = PaddingValues(horizontal = AppDimens.Space8),
        content = content,
    )
}
