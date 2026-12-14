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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.markdown.htmlToMdAst
import com.github.zly2006.zhihu.markdown.rememberDefaultMarkdownMath
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.isWebPageUrl
import com.github.zly2006.zhihu.navigation.resolveNavigationUrl
import com.github.zly2006.zhihu.platform.ImageGalleryOpener
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.FeedItemSurface
import com.github.zly2006.zhihu.ui.components.contentClickable
import com.github.zly2006.zhihu.ui.platform.rememberWebViewUrlOpener
import com.github.zly2006.zhihu.viewmodel.comment.CommentForward
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.markdown.renderer.Markdown
import com.hrm.markdown.renderer.MarkdownComponents
import com.hrm.markdown.renderer.MarkdownDefaults
import com.hrm.markdown.renderer.MarkdownInteractions

@Composable
internal fun CommentForwardCard(
    forward: CommentForward,
    readOnly: Boolean,
    gallery: ImageGalleryOpener,
    canToggleLike: (CommentForward.Preview?) -> Boolean,
    onToggleLike: (CommentForward.Preview?) -> Unit,
    onComments: (NavDestination, Boolean) -> Unit,
) {
    val navigate = LocalNavigator.current.onNavigate
    val openWebUrl = rememberWebViewUrlOpener()
    val pin = forward.commentPin
    val detail = forward.destination
    val openReplies: (() -> Unit)? = pin?.let { { onComments(it, false) } }
    val bodyStyle = commentBodyTextStyle()
    val tag = "comment_forward_${forward.id}"
    FeedItemSurface(modifier = Modifier.testTag(tag), onClick = openReplies, onClickLabel = CommentsStrings.normalComments) {
        val profile = forward.author.profile()
        SwipeToReplyContainer(onReply = pin?.takeUnless { readOnly }?.let { { onComments(it, true) } }) {
            CommentRowLayout(
                tag = tag,
                avatarUrl = forward.author?.image,
                onAvatarClick = profile?.let { { navigate(it) } },
                time = forward.contentEndInfo?.publishTime?.takeIf { it > 0 },
                region = forward.contentEndInfo?.ipInfo,
                actions = {
                    CommentItemActions(
                        id = forward.id,
                        tagPrefix = "comment_forward",
                        isLiked = forward.isLiked,
                        likeCount = forward.reaction?.statistics?.upVoteCount,
                        onLike = if (!readOnly && canToggleLike(null)) ({ onToggleLike(null) }) else null,
                        replyCount = forward.comments?.count,
                        replyDescription = CommentsStrings.normalComments,
                        onReplies = openReplies,
                        onViewContent = detail?.let { { navigate(it) } },
                        onReport = pin?.let { { openWebUrl(reportUrl(it.id.toString(), "pin")) } },
                    )
                },
            ) {
                ForwardAuthorName(forward.author, profile, "comment_forward_author_${forward.id}")
                forward.title?.takeIf(String::isNotBlank)?.let { title ->
                    Text(title, style = bodyStyle, fontWeight = FontWeight.Medium, maxLines = if (detail == null) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                }
                forward.summary?.takeIf(String::isNotBlank)?.let { ForwardHtml(it, bodyStyle, maxLines = if (detail == null) Int.MAX_VALUE else 4) }
                ForwardMedia(forward, gallery, detail)
            }
        }
        val previews = forward.comments
            ?.list
            .orEmpty()
            .take(3)
        if (previews.isNotEmpty()) {
            val skin = LocalAppSkinTokens.current
            Column(Modifier.fillMaxWidth().padding(start = AppDimens.Space40)) {
                Spacer(Modifier.fillMaxWidth().height(AppDimens.DividerThickness).background(skin.outline.copy(alpha = 0.2f)))
                Spacer(Modifier.height(AppDimens.Space8))
                previews.forEachIndexed { index, preview ->
                    val id = preview.commentId
                    val target = if (pin != null && id != null) CommentHolder(id, pin) else null
                    ForwardPreview(
                        preview,
                        "${forward.id}_${preview.id ?: index}",
                        bodyStyle,
                        onReplies = target?.let { { onComments(it, false) } },
                        onQuickReply = target?.takeUnless { readOnly }?.let { { onComments(it, true) } },
                        onLike = if (!readOnly && canToggleLike(preview)) ({ onToggleLike(preview) }) else null,
                        onReport = id?.let { { openWebUrl(reportUrl(it, "comment")) } },
                    )
                }
                val count = forward.comments?.count
                if (openReplies != null && count != null && count > previews.size) {
                    AppTextButton(
                        onClick = openReplies,
                        modifier = Modifier.sizeIn(minHeight = AppDimens.TouchTarget).testTag("comment_forward_all_${forward.id}"),
                        contentColor = skin.onSurface,
                        contentPadding = PaddingValues(horizontal = AppDimens.Space8),
                    ) {
                        Text(CommentsStrings.forwardAllComments(count), style = skin.footnote1)
                    }
                }
            }
        }
    }
}

private fun CommentForward.Author?.profile(): Person? = this
    ?.takeIf {
        (!it.id.isNullOrBlank() && it.id != Person.EMPTY_ID) || !it.urlToken.isNullOrBlank()
    }?.let { Person(it.id?.takeIf(String::isNotBlank) ?: Person.EMPTY_ID, it.urlToken.orEmpty(), it.name?.takeIf(String::isNotBlank) ?: ContentStrings.unknownAuthor) }

@Composable
private fun ForwardAuthorName(author: CommentForward.Author?, profile: Person?, tag: String, labels: List<String> = emptyList()) {
    val navigate = LocalNavigator.current.onNavigate
    FlowRow(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space4), itemVerticalAlignment = Alignment.CenterVertically) {
        CommentAuthorName(
            text = author?.name?.takeIf(String::isNotBlank) ?: ContentStrings.unknownAuthor,
            modifier = Modifier.testTag(tag).then(
                if (profile != null) Modifier.contentClickable(onClickLabel = CommentsStrings.openProfile) { navigate(profile) } else Modifier,
            ),
        )
        for (label in labels) AuthorTag(label)
    }
}

@Composable
private fun ForwardPreview(
    preview: CommentForward.Preview,
    key: String,
    bodyStyle: TextStyle,
    onReplies: (() -> Unit)?,
    onQuickReply: (() -> Unit)?,
    onLike: (() -> Unit)?,
    onReport: (() -> Unit)?,
) {
    val navigate = LocalNavigator.current.onNavigate
    val profile = preview.author.profile()
    val tag = "comment_forward_preview_$key"
    SwipeToReplyContainer(onReply = onQuickReply) {
        CommentRowLayout(
            tag = tag,
            avatarUrl = preview.author?.image,
            onAvatarClick = profile?.let { { navigate(it) } },
            time = preview.createdTime?.takeIf { it > 0 },
            region = preview.commentTag?.firstOrNull { it.type == "ip_info" }?.text,
            modifier = Modifier
                .testTag(tag)
                .contentClickable(enabled = onReplies != null, onClickLabel = CommentsStrings.viewReplies) { onReplies?.invoke() },
            actions = {
                CommentItemActions(
                    id = key,
                    tagPrefix = "comment_forward_preview",
                    isLiked = preview.liked,
                    likeCount = preview.likeCount,
                    onLike = onLike,
                    replyCount = null,
                    replyDescription = CommentsStrings.viewReplies,
                    onReplies = onReplies,
                    onReport = onReport,
                    onViewContent = onReplies,
                )
            },
        ) {
            ForwardAuthorName(preview.author, profile, "comment_forward_preview_author_$key", preview.authorLabels)
            preview.content?.takeIf(String::isNotBlank)?.let { ForwardHtml(it, bodyStyle, maxLines = if (onReplies == null) Int.MAX_VALUE else 2) }
        }
    }
}

@Composable
private fun ForwardHtml(html: String, style: TextStyle, maxLines: Int) {
    val navigate = rememberUpdatedState(LocalNavigator.current.onNavigate)
    val openLink: (String) -> Unit = remember { { url -> if (isWebPageUrl(url)) resolveNavigationUrl(url)?.let(navigate.value) } }
    val body = remember(html) { Ksoup.parseBodyFragment(html).body() }
    val hasMedia = remember(body) { body.selectFirst("img, video, table, math, pre") != null }
    if (!hasMedia) {
        val linkColor = LocalAppSkinTokens.current.primary
        val (text, emoji) = remember(body, linkColor) {
            val keys = mutableSetOf<String>()
            val value = buildAnnotatedString {
                fun appendNode(node: Node) {
                    when (if (node is Element) node.tagName() else null) {
                        null, "a", "br" -> {
                            dfsSimple(node, openLink, linkColor, keys)
                        }

                        "b", "strong" -> {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { node.childNodes().forEach(::appendNode) }
                        }

                        "i", "em" -> {
                            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { node.childNodes().forEach(::appendNode) }
                        }

                        else -> {
                            if (node is Element && node.tagName() in listOf("p", "div", "li") && length > 0) append("\n")
                            node.childNodes().forEach(::appendNode)
                        }
                    }
                }
                body.childNodes().forEach(::appendNode)
            }
            value to keys
        }
        Text(text, style = style, inlineContent = rememberCommentEmojiInlineContent(emoji), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        return
    }
    // 内嵌媒体不能展平成摘要文本；仍用原渲染器保留图片和链接。
    val document = remember(html) { htmlToMdAst(html) }
    val math = rememberDefaultMarkdownMath(document)
    Markdown(
        document = document,
        latexConfig = LatexConfig(fontFamilies = math.fontFamilies),
        directivePlugins = remember(math.plugin) { listOfNotNull(math.plugin) },
        components = MarkdownComponents(header = math.header()),
        colors = MarkdownDefaults.material3Colors(),
        typography = MarkdownDefaults.typography().copy(text = style),
        enableScroll = false,
        enableSelection = false,
        interactions = MarkdownInteractions(onLinkClick = openLink),
    )
}

@Composable
private fun ForwardMedia(forward: CommentForward, gallery: ImageGalleryOpener, detail: Pin?) {
    val navigator = LocalNavigator.current
    val video = forward.video
    if (video != null) {
        val cover = video.imageUrl ?: return
        val portrait = (video.height ?: 0) > (video.width ?: 0)
        Spacer(Modifier.height(AppDimens.Space6))
        Box(
            modifier = (if (portrait) Modifier.size(132.dp, 176.dp) else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                .clip(RoundedCornerShape(8.dp))
                .testTag("comment_forward_video_${forward.id}")
                .then(if (detail != null) Modifier.clickable(onClickLabel = CommentsStrings.viewPin) { navigator.onNavigate(detail) } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(model = cover, contentDescription = DomainStrings.videoCover, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            AppIcon(
                Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(36.dp).background(Color.Black.copy(alpha = 0.54f), CircleShape).padding(AppDimens.Space4),
                tint = Color.White,
            )
        }
        return
    }
    val images = remember(forward.images) {
        forward.images
            .orEmpty()
            .mapNotNull { image -> image.imageUrl?.let { it to image } }
            .take(9)
    }
    if (images.isEmpty()) return
    val urls = remember(images) { images.map { it.first } }
    Spacer(Modifier.height(AppDimens.Space6))
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space4),
    ) {
        images.forEachIndexed { index, (url, image) ->
            val ratio = (image.width?.takeIf { it > 0 } ?: 1).toFloat() / (image.height?.takeIf { it > 0 } ?: 1)
            AsyncImage(
                model = url,
                contentDescription = CommentsStrings.forwardImage(index + 1),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .height(96.dp)
                    .aspectRatio(ratio.coerceIn(0.75f, 1.8f))
                    .clip(RoundedCornerShape(6.dp))
                    .testTag("comment_forward_image_${forward.id}_$index")
                    .clickable(onClickLabel = CommentsStrings.viewImage) { gallery(urls, index) },
            )
        }
    }
}
