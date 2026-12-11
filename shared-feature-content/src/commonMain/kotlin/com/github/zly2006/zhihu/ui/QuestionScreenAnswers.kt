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

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.target
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.contentClickable
import com.github.zly2006.zhihu.ui.components.usesFeedCards
import com.github.zly2006.zhihu.util.formatRelativeTime

/** 缓存保留原始数据，日期与计数只在展示时按当前语言格式化。 */
internal fun FeedDisplayItem.localizedQuestionAnswer(): FeedDisplayItem {
    val target = feed?.target as? Feed.AnswerTarget ?: return this
    return copy(
        authorName = target.author?.name ?: ContentStrings.unknownAuthor,
        details = listOfNotNull(
            target.displayDetails,
            target.createdTime.takeIf { it > 0 }?.let(::formatRelativeTime),
        ).joinToString(" · "),
    )
}

@Composable
internal fun QuestionAnswerStrip(
    items: List<FeedDisplayItem>,
    onSelect: (FeedDisplayItem) -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    val useCards = usesFeedCards()
    val shape = if (useCards) RoundedCornerShape(AppDimens.SmallCornerRadius) else RectangleShape
    val stripState = rememberLazyListState()
    val snap = rememberSnapFlingBehavior(stripState)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxPreviewWidth = AppDimens.Space240 * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val previewWidth = (maxWidth * 0.82f).coerceIn(AppDimens.Space160, maxPreviewWidth).coerceAtMost(maxWidth)
        LazyRow(
            state = stripState,
            flingBehavior = snap,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (useCards) AppDimens.Space12 else 0.dp),
        ) {
            itemsIndexed(items, key = { _, item -> item.stableKey }) { index, sourceItem ->
                val item = sourceItem.localizedQuestionAnswer()
                val separator = if (!useCards && index < items.lastIndex) {
                    Modifier
                        .drawBehind {
                            val halfGap = AppDimens.Space12.toPx() / 2
                            val x = if (layoutDirection == LayoutDirection.Ltr) size.width - halfGap else halfGap
                            val inset = AppDimens.Space8.toPx()
                            drawLine(skin.outline, Offset(x, inset), Offset(x, size.height - inset), AppDimens.DividerThickness.toPx())
                        }.padding(end = AppDimens.Space12)
                } else {
                    Modifier
                }
                Column(
                    modifier = separator
                        .width(previewWidth)
                        .testTag("question_answer_strip_${item.stableKey}")
                        .contentClickable(shape = shape) { onSelect(item) }
                        .padding(AppDimens.Space8),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val avatar = Modifier.size(AppDimens.AvatarSizeSmall).clip(CircleShape)
                        if (item.avatarSrc.isNullOrBlank()) {
                            Box(avatar.background(skin.surfaceVariant))
                        } else {
                            AsyncImage(
                                model = item.avatarSrc,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = avatar,
                            )
                        }
                        Text(
                            text = item.authorName.orEmpty(),
                            style = skin.footnote1,
                            fontWeight = FontWeight.Medium,
                            color = skin.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = if (item.isQualityFiltered) item.qualityFilterReason.orEmpty() else item.summary.orEmpty().ifBlank { item.title },
                        modifier = if (item.isQualityFiltered) Modifier.testTag("feed_quality_filter_reason") else Modifier,
                        style = skin.body2,
                        color = skin.onSurface,
                        minLines = 2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.details.orEmpty(),
                        style = skin.footnote2,
                        color = skin.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
