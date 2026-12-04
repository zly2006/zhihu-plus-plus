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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.authorDestination
import com.github.zly2006.zhihu.data.decodeFeedNavDestinationOrNull
import com.github.zly2006.zhihu.data.encodeStoredNavDestination
import com.github.zly2006.zhihu.data.navDestination
import com.github.zly2006.zhihu.data.officialBadge
import com.github.zly2006.zhihu.data.target
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.withReadingQueueSource
import com.github.zly2006.zhihu.platform.rememberImagePreviewOpener
import com.github.zly2006.zhihu.reading.RegisterReadingQueueSource
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.comments.CommentPanel
import com.github.zly2006.zhihu.ui.comments.CommentPanelTarget
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppPullToRefreshBox
import com.github.zly2006.zhihu.ui.components.AuthorBadge
import com.github.zly2006.zhihu.ui.components.FeedCard
import com.github.zly2006.zhihu.ui.components.PaginatedList
import com.github.zly2006.zhihu.ui.components.contentClickable
import com.github.zly2006.zhihu.ui.subscreens.PREF_FONT_SIZE
import com.github.zly2006.zhihu.ui.subscreens.PREF_LINE_HEIGHT
import com.github.zly2006.zhihu.util.formatCompactCount
import com.github.zly2006.zhihu.util.formatRelativeTime
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.feed.PeopleActivitiesViewModel
import com.github.zly2006.zhihu.viewmodel.feed.PeopleActivity

@Composable
fun PeopleActivityList(
    model: PeopleActivitiesViewModel,
    environment: PaginationEnvironment,
    listState: LazyListState,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(model, active) {
        if (active && model.allData.isEmpty() && !model.isEnd && model.errorMessage == null) model.loadMore(environment)
    }
    if (active) RegisterReadingQueueSource(model.readingQueueSourceId, model.allData.map { it.item })

    var commentKey by rememberSaveable(model.person.userTokenOrId) { mutableStateOf<String?>(null) }
    var showComments by rememberSaveable(model.person.userTokenOrId) { mutableStateOf(false) }
    var authorCommentPolicy by rememberSaveable(model.person.userTokenOrId) { mutableStateOf(false) }
    val commentTarget = remember(commentKey) { commentKey?.let(::decodeFeedNavDestinationOrNull) }
    if (commentTarget != null) {
        key(commentKey) {
            CommentPanel(
                showComments = showComments && active,
                onDismiss = { showComments = false },
                target = CommentPanelTarget(commentTarget, isZhPlusAuthorContent = authorCommentPolicy),
            )
        }
    }
    AppPullToRefreshBox(
        isRefreshing = model.isRefreshingPage,
        refreshEnabled = active && !model.isLoading,
        onRefresh = { model.refresh(environment) },
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalReadingPlayerOverlayPadding.current),
        scrollState = listState,
    ) { listPadding ->
        PaginatedList(
            items = model.allData,
            listState = listState,
            contentPadding = listPadding,
            onLoadMore = { if (active) model.loadMore(environment) },
            isEnd = { model.isEnd },
            isLoading = { model.isLoading },
            loadError = { model.errorMessage },
            onRetry = { model.retry(environment) },
            key = { it.item.stableKey },
            modifier = modifier,
        ) { activity ->
            PeopleActivityCard(activity, model.person, model.readingQueueSourceId) { destination ->
                commentKey = destination.encodeStoredNavDestination()
                authorCommentPolicy = activity.item.feed
                    ?.target
                    ?.author
                    ?.id == DataHolder.ZH_PLUS_AUTHOR_USER_ID &&
                    (destination is Pin || destination is Article && destination.type == ArticleType.Answer)
                showComments = true
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PeopleActivityCard(
    activity: PeopleActivity,
    profile: Person,
    sourceId: String,
    onComments: (NavDestination) -> Unit,
) {
    val item = activity.item
    val skin = LocalAppSkinTokens.current
    val navigator = LocalNavigator.current
    val openImage = rememberImagePreviewOpener()
    val destination = remember(item, sourceId) { item.navDestination?.withReadingQueueSource(sourceId) }
    val author = item.authorDestination
    val actor = activity.actor
    val actorDestination = actor?.destination
    val actorAvatar = actor?.avatarUrl?.takeIf(String::isNotBlank)
    val name = actor?.name?.takeIf(String::isNotBlank)
    val action = activity.action?.let { if (name != null) it.removePrefix(name).trim() else it }?.takeIf(String::isNotBlank)
    val time = activity.time?.let { formatRelativeTime(it) }
    FeedCard(
        item = item,
        readingQueueSourceId = sourceId,
        thumbnailUrl = activity.imageUrls.firstOrNull(),
        modifier = Modifier.testTag("people_screen_activity_item_${item.stableKey}"),
        menuItems = { dismiss ->
            if (destination != null) {
                AppDropdownMenuItem(text = { Text(ReaderStrings.viewContent) }, onClick = {
                    dismiss()
                    navigator.onNavigate(destination)
                })
            }
            if (author != null && author != profile) {
                AppDropdownMenuItem(text = { Text(ReaderStrings.viewContentAuthor) }, onClick = {
                    dismiss()
                    navigator.onNavigate(author)
                })
            }
        },
        cardBody = { showImages, moreMenu ->
            val settings = rememberSettingsStore()
            val fontSizePercent by rememberObservedSetting(settings, PREF_FONT_SIZE) { getInt(PREF_FONT_SIZE, 100) }
            val lineHeightPercent by rememberObservedSetting(settings, PREF_LINE_HEIGHT) { getInt(PREF_LINE_HEIGHT, 160) }
            val titleLineHeight = skin.title4.lineHeight
            val titleStyle = skin.title4.copy(
                fontSize = skin.title4.fontSize * fontSizePercent / 100,
                lineHeight = if (titleLineHeight == TextUnit.Unspecified) titleLineHeight else titleLineHeight * fontSizePercent / 100,
                fontWeight = FontWeight.SemiBold,
            )
            val bodyFontSize = 14.sp * fontSizePercent / 100
            val bodyStyle = skin.body2.copy(fontSize = bodyFontSize, lineHeight = bodyFontSize * lineHeightPercent / 100)
            Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space12)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = AppDimens.TouchTarget)
                            .then(
                                if (actorDestination != null && actorDestination != profile && (actorAvatar != null || name != null || action != null || time != null)) {
                                    Modifier.contentClickable(onClickLabel = ReaderStrings.viewActorProfile) { navigator.onNavigate(actorDestination) }
                                } else {
                                    Modifier
                                },
                            ),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        actorAvatar?.let { avatar ->
                            AsyncImage(model = avatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(AppDimens.AvatarSizeMedium).clip(CircleShape))
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                        ) {
                            if (name != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space4), verticalAlignment = Alignment.CenterVertically) {
                                    Text(name, style = skin.body2.copy(fontWeight = FontWeight.SemiBold), color = skin.onSurface, modifier = Modifier.weight(1f, fill = false))
                                    AuthorBadge(actor.badgeV2.officialBadge(), compact = true)
                                }
                            }
                            if (action != null || time != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8, Alignment.End),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    if (action != null) {
                                        Text(
                                            action,
                                            style = skin.footnote1.copy(fontWeight = FontWeight.Normal),
                                            color = skin.onSurfaceVariantSummary,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (time != null) {
                                        Text(time, style = skin.footnote2, color = skin.onSurfaceVariantSummary, textAlign = TextAlign.End)
                                    }
                                }
                            }
                        }
                    }
                    moreMenu()
                }
                val images = if (showImages) activity.imageUrls else emptyList()
                if (item.title.isNotBlank() || item.summary != null || activity.quote != null || images.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space12)) {
                        if (item.title.isNotBlank() || item.summary != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(AppDimens.FeedCardTitleSpacing)) {
                                if (item.title.isNotBlank()) {
                                    Text(item.title, style = titleStyle, color = skin.onSurface)
                                }
                                item.summary?.let { summary ->
                                    Text(summary, style = bodyStyle, color = skin.onSurfaceVariantSummary, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        activity.quote?.let { quote ->
                            Text(
                                quote,
                                style = bodyStyle,
                                color = skin.onSurfaceVariantSummary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .drawBehind {
                                        val width = AppDimens.Space2.toPx()
                                        drawRect(
                                            color = skin.outline,
                                            topLeft = Offset(if (layoutDirection == LayoutDirection.Ltr) 0f else size.width - width, 0f),
                                            size = Size(width, size.height),
                                        )
                                    }.padding(start = AppDimens.Space12, top = AppDimens.Space4, bottom = AppDimens.Space4),
                            )
                        }
                        if (images.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(if (images.size == 1) 0.5f else 1f),
                                horizontalArrangement = Arrangement.spacedBy(AppDimens.FeedCardImageSpacing),
                            ) {
                                images.forEachIndexed { index, url ->
                                    AsyncImage(
                                        model = url,
                                        contentDescription = ReaderStrings.viewAttachedImage(index + 1),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1.4f)
                                            .clip(RoundedCornerShape(AppDimens.SmallCornerRadius))
                                            .clickable(role = Role.Button) { openImage(url) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (activity.likes != null || activity.favorites != null || activity.comments != null) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        activity.likes?.let { count ->
                            ActivityStat(
                                Icons.Outlined.ThumbUp,
                                ReaderStrings.likes,
                                count,
                                clickLabel = ReaderStrings.viewLikesDetail.takeIf { destination != null },
                                modifier = Modifier.weight(1f).widthIn(min = AppDimens.Space80),
                            ) {
                                destination?.let(navigator.onNavigate)
                            }
                        }
                        activity.favorites?.let { count ->
                            ActivityStat(
                                Icons.Outlined.BookmarkBorder,
                                ReaderStrings.saves,
                                count,
                                clickLabel = ReaderStrings.manageSavesDetail.takeIf { destination is Article },
                                modifier = Modifier.weight(1f).widthIn(min = AppDimens.Space80),
                            ) {
                                destination?.let(navigator.onNavigate)
                            }
                        }
                        activity.comments?.let { count ->
                            val supported = destination is Article || destination is Pin || destination is Question
                            ActivityStat(
                                Icons.Outlined.ChatBubbleOutline,
                                ReaderStrings.comments,
                                count,
                                clickLabel = ReaderStrings.viewComments.takeIf { supported },
                                modifier = Modifier.weight(1f).widthIn(min = AppDimens.Space80),
                            ) {
                                destination?.let(onComments)
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun ActivityStat(icon: ImageVector, label: String, count: Int, clickLabel: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val skin = LocalAppSkinTokens.current
    Row(
        modifier = modifier
            .heightIn(min = AppDimens.TouchTarget)
            .widthIn(min = AppDimens.TouchTarget)
            .then(if (clickLabel == null) Modifier else Modifier.contentClickable(onClickLabel = clickLabel, onClick = onClick))
            .semantics(mergeDescendants = true) {}
            .padding(AppDimens.Space4),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            icon,
            contentDescription = null,
            tint = skin.onSurfaceVariantActions,
            modifier = Modifier.size(AppDimens.IconSizeCompact),
        )
        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(AppDimens.ContentMetadataSpacing),
        ) {
            Text(formatCompactCount(count), style = skin.footnote1.copy(fontWeight = FontWeight.SemiBold), color = skin.onSurface)
            Text(label, style = skin.footnote2, color = skin.onSurfaceVariantActions)
        }
    }
}
