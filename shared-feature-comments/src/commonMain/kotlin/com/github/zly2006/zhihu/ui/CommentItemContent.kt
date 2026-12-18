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

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.LocalFeedItemSurfaceColor
import com.github.zly2006.zhihu.ui.components.RecordedVoiceComment
import com.github.zly2006.zhihu.ui.components.VoiceCommentPlayer
import com.github.zly2006.zhihu.ui.components.contentClickable
import com.github.zly2006.zhihu.ui.platform.rememberWebViewUrlOpener
import com.github.zly2006.zhihu.ui.subscreens.rememberReadingTextPreferences
import com.github.zly2006.zhihu.util.twoDigitString
import com.github.zly2006.zhihu.viewmodel.CommentItem
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CommentItem(
    comment: CommentItem,
    readOnly: Boolean,
    voicePlayer: VoiceCommentPlayer,
    modifier: Modifier = Modifier,
    localVoice: RecordedVoiceComment? = null,
    isLiked: Boolean = false,
    likeCount: Int = 0,
    isLikeLoading: Boolean = false,
    toggleLike: () -> Unit = {},
    onChildCommentClick: ((CommentItem) -> Unit)?,
    onDelete: (() -> Unit)? = null,
    quotedSentence: String? = null,
    replyCount: Int? = comment.item.childCommentCount,
) {
    val navigator = LocalNavigator.current
    val openWebUrl = rememberWebViewUrlOpener()
    val commentData = comment.item
    val authorPerson =
        Person(
            id = commentData.author.id,
            name = commentData.author.name,
            urlToken = commentData.author.urlToken,
        )
    var isContentExpanded by rememberSaveable(commentData.id, commentData.content) { mutableStateOf(false) }
    var collapsedTextOverflows by remember(commentData.content) { mutableStateOf(false) }
    var collapsedTextHeight by remember(commentData.content) { mutableIntStateOf(0) }

    val commentActions = buildList {
        if (!readOnly && !isLikeLoading) {
            add(
                CustomAccessibilityAction(if (isLiked) CommentsStrings.unlike else CommentsStrings.like) {
                    toggleLike()
                    true
                },
            )
        }
        onChildCommentClick?.let { openChild ->
            add(
                CustomAccessibilityAction(if (readOnly) CommentsStrings.viewReplies else CommentsStrings.reply) {
                    openChild(comment)
                    true
                },
            )
        }
        authorPerson.name.takeIf(String::isNotBlank)?.let { authorName ->
            add(
                CustomAccessibilityAction(authorName) {
                    navigator.onNavigate(authorPerson)
                    true
                },
            )
        }
    }

    CommentRowLayout(
        tag = "comment_${commentData.id}",
        avatarUrl = commentData.author.avatarUrl,
        onAvatarClick = { navigator.onNavigate(authorPerson) },
        time = commentData.createdTime,
        region = commentData.commentTag.firstOrNull { it.type == "ip_info" }?.text,
        modifier = modifier.semantics(mergeDescendants = true) {
            customActions = commentActions
        },
        actions = {
            CommentItemActions(
                id = commentData.id,
                onDelete = onDelete,
                deleteEnabled = !readOnly,
                onReport = { openWebUrl(reportUrl(commentData.id, "comment")) },
                isLiked = isLiked,
                likeCount = likeCount,
                onLike = toggleLike.takeIf { !readOnly && !isLikeLoading },
                replyCount = replyCount,
                replyDescription = if (readOnly && onChildCommentClick != null) CommentsStrings.viewReplies else CommentsStrings.reply,
                onReplies = onChildCommentClick?.let { { it(comment) } },
            )
        },
    ) {
        CommentItemHeader(
            comment = comment,
            authorPerson = authorPerson,
            quotedSentence = quotedSentence,
            onNavigate = navigator.onNavigate,
        )
        val (body, commentImages, commentStickers) = remember(commentData.content) { parseCommentBody(commentData.content) }
        val uriHandler by rememberUpdatedState(LocalUriHandler.current)
        val linkSkin = LocalAppSkinTokens.current
        val linkBackground = LocalFeedItemSurfaceColor.current
        val accentLuminance = linkSkin.primary.luminance()
        val backgroundLuminance = linkBackground.luminance()
        val linkContrast = (maxOf(accentLuminance, backgroundLuminance) + 0.05f) / (minOf(accentLuminance, backgroundLuminance) + 0.05f)
        val linkColor = if (linkContrast >= 4.5f) linkSkin.primary else linkSkin.onSurface
        val (string, emojisUsed) = remember(body, linkColor) {
            val emojis = mutableSetOf<String>()
            val text = buildAnnotatedString {
                dfsSimple(
                    node = body,
                    onOpenLink = { uriHandler.openUri(it) },
                    linkColor = linkColor,
                    componentUsed = emojis,
                )
            }
            text to emojis
        }
        val inlineContent = rememberCommentEmojiInlineContent(emojisUsed)

        Column {
            val density = LocalDensity.current
            val canExpand = commentData.canUnfold &&
                (collapsedTextOverflows || commentImages.isNotEmpty() || commentStickers.isNotEmpty() || commentData.voiceInfo != null)
            val isFolded = canExpand && !isContentExpanded
            CommentItemText(
                commentId = commentData.id,
                string = string,
                inlineContent = inlineContent,
                textStyle = commentBodyTextStyle(),
                density = density,
                canExpand = canExpand,
                isFolded = isFolded,
                collapsedTextHeight = collapsedTextHeight,
                isContentExpanded = isContentExpanded,
                onTextLayout = { layout ->
                    collapsedTextOverflows = layout.lineCount > 2
                    collapsedTextHeight = layout.getLineBottom(minOf(1, layout.lineCount - 1)).toInt()
                },
                onToggleExpanded = { isContentExpanded = !isContentExpanded },
            )
            CommentItemMedia(
                comment = comment,
                commentImages = commentImages,
                commentStickers = commentStickers,
                isFolded = isFolded,
                localVoice = localVoice,
                voicePlayer = voicePlayer,
            )
        }
    }
}

private val CommentAvatarSize = AppDimens.AvatarSizeMedium
private val CommentAvatarGap = AppDimens.Space8
internal val CommentContentStart = CommentAvatarSize + CommentAvatarGap

/** 普通评论与转发共用头像列和正文起点；元信息较长时动作整组换行，保持右端对齐。 */
@Composable
internal fun CommentRowLayout(
    tag: String,
    avatarUrl: String?,
    onAvatarClick: (() -> Unit)?,
    time: Long?,
    region: String?,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Box(
                Modifier.size(CommentAvatarSize).testTag("${tag}_avatar").then(
                    if (onAvatarClick != null) {
                        Modifier.contentClickable(onClickLabel = CommentsStrings.openProfile, shape = CircleShape, onClick = onAvatarClick)
                    } else {
                        Modifier.clip(CircleShape)
                    },
                ),
                contentAlignment = Alignment.Center,
            ) {
                if (!avatarUrl.isNullOrBlank()) {
                    AsyncImage(avatarUrl, CommentsStrings.avatar, Modifier.size(CommentAvatarSize), contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.size(CommentAvatarSize).background(skin.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                        AppIcon(Icons.Outlined.Person, CommentsStrings.avatar, Modifier.size(AppDimens.IconSizeMedium), tint = skin.onSurfaceVariantSummary)
                    }
                }
            }
            Spacer(Modifier.width(CommentAvatarGap))
            Column(Modifier.weight(1f).testTag("${tag}_content"), content = content)
        }
        Layout(
            modifier = Modifier.fillMaxWidth(),
            content = {
                val formattedTime = remember(time) { time?.let(::formatCommentTime) }
                val info = listOfNotNull(formattedTime, region?.takeIf(String::isNotBlank)).joinToString(" · ")
                Box(Modifier.padding(start = CommentContentStart, end = AppDimens.Space8).testTag("${tag}_metadata")) {
                    if (info.isNotEmpty()) {
                        Text(info, style = skin.footnote2, color = skin.onSurfaceVariantSummary)
                    }
                }
                Box(Modifier.testTag("${tag}_actions")) { actions() }
            },
        ) { (metadata, actionsSlot), constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val buttons = actionsSlot.measure(loose)
            val info = metadata.measure(loose)
            val stacked = info.width + buttons.width > constraints.maxWidth
            val height = if (stacked) info.height + buttons.height else maxOf(info.height, buttons.height)
            layout(constraints.maxWidth, height) {
                info.placeRelative(0, if (stacked) 0 else (height - info.height) / 2)
                buttons.placeRelative(constraints.maxWidth - buttons.width, if (stacked) info.height else (height - buttons.height) / 2)
            }
        }
    }
}

internal data class CommentBody(
    val text: Element,
    val images: List<CommentImageItem>,
    val stickers: List<String>,
)

/** 只处理刚解析的私有 DOM，媒体链接从文字中移除，普通链接仍交给富文本。 */
internal fun parseCommentBody(html: String): CommentBody {
    val body = Ksoup.parseBodyFragment(html).body()
    val images = mutableListOf<CommentImageItem>()
    val stickers = mutableListOf<String>()
    for (link in body.select("a.comment_img, a.comment_gif, a.comment_sticker")) {
        val url = link.attr("href")
        if (url.isNotBlank()) {
            if (link.hasClass("comment_img") || link.hasClass("comment_gif")) {
                images += CommentImageItem(
                    url = url,
                    width = link.attr("data-width").toIntOrNull() ?: 0,
                    height = link.attr("data-height").toIntOrNull() ?: 0,
                )
            }
            if (link.hasClass("comment_sticker")) stickers += url
        }
        link.remove()
    }
    return CommentBody(body, images, stickers)
}

@Composable
internal fun commentBodyTextStyle(): TextStyle {
    val (fontSizePercent, lineHeightPercent) = rememberReadingTextPreferences()
    val size = 16.sp * fontSizePercent / 100
    return LocalTextStyle.current.copy(fontSize = size, lineHeight = size * lineHeightPercent / 100)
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

@Composable
internal fun AuthorTag(authorTag: String) {
    Box(
        modifier = Modifier
            .border(
                width = 0.5.dp,
                color = Color.Gray,
                shape = RoundedCornerShape(3.dp),
            ).padding(horizontal = 3.dp),
    ) {
        Text(
            text = authorTag,
            fontSize = 12.sp,
            lineHeight = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
