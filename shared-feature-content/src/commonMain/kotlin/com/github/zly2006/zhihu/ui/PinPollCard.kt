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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.theme.readableContainerContentColor
import com.github.zly2006.zhihu.ui.components.AppCard
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppOutlinedButton

@Composable
internal fun PinPollCard(
    poll: DataHolder.Pin.Poll,
    enabled: Boolean,
    votingOptionId: String?,
    errorMessage: String?,
    onPollVote: (pollId: String, optionId: String) -> Unit,
) {
    val acceptsVote = poll.acceptsVote()
    val showsResult = poll.isVoted || !acceptsVote
    val pollVoterCount = poll.memberCount.takeIf { it > 0 } ?: poll.votingCount
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(PIN_SCREEN_POLL_CARD_TAG),
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = poll.title.ifBlank { ContentStrings.pinPoll },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = poll.statusText(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            poll.options.forEach { option ->
                if (showsResult) {
                    PinPollResultRow(
                        option = option,
                        totalVoterCount = pollVoterCount,
                    )
                } else {
                    AppOutlinedButton(
                        onClick = { onPollVote(poll.id, option.id) },
                        enabled = enabled && votingOptionId == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(pinScreenPollOptionTag(option.id)),
                    ) {
                        Text(
                            text = option.title,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (votingOptionId == option.id) {
                            Text(ContentStrings.submittingDots)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (errorMessage != null) {
                Text(
                    text = ContentStrings.voteError(errorMessage),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun PinPollResultRow(
    option: DataHolder.Pin.PollOption,
    totalVoterCount: Int,
) {
    val voteFraction = if (totalVoterCount > 0) {
        (option.votingCount.toFloat() / totalVoterCount).coerceIn(0f, 1f)
    } else {
        0f
    }
    val skin = LocalAppSkinTokens.current
    val tint = if (option.isSelected) skin.primary else skin.onSurface
    // 文字可能跨过进度边界，轨道与填充共用底色，按着色更强的填充区计算文字对比度。
    val trackColor = tint.copy(alpha = 0.05f).compositeOver(skin.surface)
    val indicatorColor = tint.copy(alpha = if (option.isSelected) 0.26f else 0.13f).compositeOver(skin.surface)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(pinScreenPollOptionTag(option.id)),
        shape = RoundedCornerShape(12.dp),
        color = trackColor,
        contentColor = readableContainerContentColor(indicatorColor, skin.onSurface),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (voteFraction > 0f) {
                        val width = size.width * voteFraction
                        drawRoundRect(
                            color = indicatorColor,
                            topLeft = if (layoutDirection == LayoutDirection.Rtl) Offset(size.width - width, 0f) else Offset.Zero,
                            size = Size(width, size.height),
                            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                        )
                    }
                }.padding(horizontal = AppDimens.Space12, vertical = AppDimens.Space10),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = option.title,
                style = skin.body2,
                modifier = Modifier.padding(end = AppDimens.Space8),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (option.isSelected) {
                    Text(ContentStrings.selected, style = skin.footnote2, fontWeight = FontWeight.SemiBold)
                }
                Text(ContentStrings.voteCount(option.votingCount), style = skin.footnote2)
            }
        }
    }
}
