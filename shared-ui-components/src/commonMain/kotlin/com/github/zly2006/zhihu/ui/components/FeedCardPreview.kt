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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.plainSearchText
import com.github.zly2006.zhihu.data.rawAuthor
import com.github.zly2006.zhihu.data.sourceLabel
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.platform.exportTestTagsForUiAutomation

@Composable
internal fun FeedCardPreviewDialog(
    item: FeedDisplayItem,
    coverUrl: String?,
    coverDescription: String?,
    actionLabel: String,
    actionEnabled: Boolean,
    onDismissRequest: () -> Unit,
    onOpen: () -> Unit,
) {
    AppWindowDialog(onDismissRequest = onDismissRequest) {
        val skin = LocalAppSkinTokens.current
        val title = WidgetsStrings.contentPreview
        val gutter = AppDimens.PageHorizontalPadding
        BoxWithConstraints {
            AppCard(
                containerColor = skin.surface,
                modifier = Modifier
                    .widthIn(max = AppDimens.ContentMaxWidth)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight * 0.9f)
                    .exportTestTagsForUiAutomation()
                    .testTag(FEED_CARD_PREVIEW_TAG)
                    .semantics {
                        paneTitle = title
                        isTraversalGroup = true
                    },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = gutter, vertical = AppDimens.DialogActionSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.HeaderActionSpacing),
                ) {
                    Text(
                        text = title,
                        modifier = Modifier.weight(1f),
                        style = skin.title4,
                        color = skin.onSurfaceVariantSummary,
                    )
                    val closeFocus = remember { FocusRequester() }
                    AppIconButton(
                        onClick = onDismissRequest,
                        modifier = Modifier
                            .size(AppDimens.TouchTarget)
                            .focusRequester(closeFocus)
                            .testTag(FEED_CARD_PREVIEW_CLOSE_TAG),
                    ) {
                        AppIcon(
                            imageVector = Icons.Default.Close,
                            contentDescription = WidgetsStrings.closeContentPreview,
                            modifier = Modifier.size(AppDimens.IconSizeMedium),
                        )
                    }
                    LaunchedEffect(closeFocus) {
                        closeFocus.requestFocus()
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = gutter)
                        .padding(bottom = AppDimens.Space16),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.DialogSectionSpacing),
                ) {
                    FeedCardPreviewBody(item, coverUrl, coverDescription)
                }
                HorizontalDivider(Modifier.padding(horizontal = gutter))
                Box(
                    contentAlignment = Alignment.CenterEnd,
                    modifier = Modifier.fillMaxWidth().padding(
                        horizontal = gutter,
                        vertical = AppDimens.DialogActionSpacing,
                    ),
                ) {
                    AppButton(
                        text = actionLabel,
                        onClick = onOpen,
                        enabled = actionEnabled,
                        modifier = Modifier.heightIn(min = AppDimens.TouchTarget).testTag(FEED_CARD_PREVIEW_OPEN_TAG),
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedCardPreviewBody(item: FeedDisplayItem, coverUrl: String?, coverDescription: String?) {
    val skin = LocalAppSkinTokens.current
    val highlight = MaterialTheme.colorScheme.primary
    if (item.title.isNotBlank()) {
        Text(
            text = item.cardText(item.title, highlight),
            style = skin.title3.copy(fontWeight = FontWeight.SemiBold),
            color = skin.onSurface,
            modifier = Modifier.semantics { heading() },
        )
    }
    val rawAuthor = item.rawAuthor
    val author = item.authorName?.takeIf(String::isNotBlank) ?: rawAuthor?.name?.takeIf(String::isNotBlank)
    val details = item.displayDetails.takeIf(String::isNotBlank) ?: item.feed?.sourceLabel.orEmpty()
    if (author != null || details.isNotBlank()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        ) {
            val avatar = item.avatarSrc?.takeIf(String::isNotBlank) ?: rawAuthor?.avatarUrl?.takeIf(String::isNotBlank)
            if (author != null && avatar != null) {
                AsyncImage(
                    model = avatar,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(AppDimens.AvatarSizeCompact).clip(CircleShape),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(AppDimens.ContentMetadataSpacing)) {
                author?.let { Text(item.feed.plainSearchText(it), style = skin.footnote1, color = skin.onSurface) }
                if (details.isNotBlank()) {
                    Text(item.feed.plainSearchText(details), style = skin.footnote2, color = skin.onSurfaceVariantSummary)
                }
            }
        }
    }
    item.summary?.takeIf(String::isNotBlank)?.let { summary ->
        Text(text = item.cardText(summary, highlight), style = skin.body2, color = skin.onSurface)
    }
    if (coverUrl != null) {
        var failed by remember(coverUrl) { mutableStateOf(false) }
        if (!failed) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = coverDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .heightIn(max = AppDimens.Space160)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(AppDimens.SmallCornerRadius)),
                    onError = { failed = true },
                )
            }
        } else if (coverDescription != null) {
            Text(
                text = WidgetsStrings.imageLoadFailed,
                style = skin.footnote2,
                color = skin.onSurfaceVariantSummary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
