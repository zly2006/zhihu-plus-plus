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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppMetadataLoadState
import com.github.zly2006.zhihu.ui.components.AppOutlinedButton
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.contentClickable
import com.github.zly2006.zhihu.util.formatCompactCount

@Composable
internal fun QuestionOverviewContent(
    title: String,
    questionDetail: DataHolder.Question?,
    followerCount: Int,
    isLoading: Boolean,
    errorMessage: String?,
    isFollowing: Boolean,
    questionId: Long,
    questionContentPlainText: String,
    isExpanded: Boolean,
    currentSort: String,
    items: List<FeedDisplayItem>,
    onShowComments: () -> Unit,
    onRetry: () -> Unit,
    onNavigate: (NavDestination) -> Unit,
    onFollowClick: () -> Unit,
    onWriteAnswerClick: () -> Unit,
    onTopicClick: (DataHolder.Topic) -> Unit,
    onToggleExpanded: () -> Unit,
    onSortChange: (String) -> Unit,
    onSelectAnswer: (FeedDisplayItem) -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space16),
        verticalArrangement = Arrangement.spacedBy(AppDimens.Space12),
    ) {
        SelectionContainer(modifier = Modifier.questionSelectionWorkaround()) {
            Text(
                text = title,
                style = skin.title2,
                fontWeight = FontWeight.Bold,
                color = skin.onSurface,
                modifier = Modifier.testTag(QUESTION_TITLE_TAG).semantics { heading() },
            )
        }
        if (questionDetail != null) {
            QuestionMetadata(questionDetail, followerCount, onNavigate)
        }
        QuestionPrimaryActions(
            commentCount = questionDetail?.commentCount,
            hasDetails = questionDetail != null,
            isFollowing = isFollowing,
            onShowComments = onShowComments,
            onFollowClick = onFollowClick,
            onWriteAnswerClick = onWriteAnswerClick,
        )
        AppMetadataLoadState(
            isLoading = isLoading,
            errorMessage = errorMessage,
            hasContent = questionDetail != null,
            onRetry = onRetry,
            loadingTag = QUESTION_DETAIL_LOADING_TAG,
            errorTag = QUESTION_DETAIL_ERROR_TAG,
            retryTag = QUESTION_DETAIL_RETRY_TAG,
        )
        if (questionDetail != null) {
            QuestionDescription(
                questionId = questionId,
                questionContent = questionDetail.detail,
                questionContentPlainText = questionContentPlainText,
                isExpanded = isExpanded,
                onToggleExpanded = onToggleExpanded,
            )
            QuestionTopics(questionDetail.topics, onTopicClick)
            HorizontalDivider(thickness = AppDimens.Hairline, color = skin.surfaceVariant)
            QuestionAnswerSort(questionDetail.answerCount, currentSort, onSortChange)
        }
        if (items.isNotEmpty()) {
            Text(
                text = ContentStrings.browseMoreAnswers,
                style = skin.footnote1,
                color = skin.onSurfaceVariantSummary,
                modifier = Modifier.semantics { heading() },
            )
            QuestionAnswerStrip(
                items = items.take(8),
                onSelect = onSelectAnswer,
            )
        }
    }
}

@Composable
private fun QuestionMetadata(
    questionDetail: DataHolder.Question,
    followerCount: Int,
    onNavigate: (NavDestination) -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space4)) {
        questionDetail.author
            .takeIf { !questionDetail.relationship.isAnonymous && it.id.isNotBlank() && it.name.isNotBlank() }
            ?.let { author ->
                Row(
                    modifier = Modifier
                        .heightIn(min = AppDimens.TouchTarget)
                        .testTag(QUESTION_AUTHOR_TAG)
                        .contentClickable { onNavigate(Person(author.id, author.urlToken, author.name)) }
                        .padding(end = AppDimens.Space4),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = author.avatarUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(AppDimens.AvatarSizeSmall)
                            .clip(CircleShape)
                            .background(skin.surfaceVariant),
                    )
                    Text(
                        text = ContentStrings.questionAuthor(author.name),
                        style = skin.body2,
                        color = skin.onSurfaceVariantSummary,
                    )
                }
            }
        FlowRow(
            modifier = Modifier.fillMaxWidth().testTag(QUESTION_STATS_TAG),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12),
            verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
        ) {
            val visitCount = questionDetail.visitCount
            Text(
                text = ContentStrings.compactViews(visitCount, formatCompactCount(visitCount)),
                style = skin.footnote2,
                color = skin.onSurfaceVariantSummary,
            )
            Text(
                text = ContentStrings.compactFollowers(followerCount, formatCompactCount(followerCount)),
                style = skin.footnote2,
                color = skin.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun QuestionPrimaryActions(
    commentCount: Int?,
    hasDetails: Boolean,
    isFollowing: Boolean,
    onShowComments: () -> Unit,
    onFollowClick: () -> Unit,
    onWriteAnswerClick: () -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    val actionTarget = Modifier.heightIn(min = AppDimens.TouchTarget)
    val actionPadding = PaddingValues(horizontal = AppDimens.Space12, vertical = AppDimens.Space8)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        AppTextButton(
            onClick = onShowComments,
            modifier = actionTarget.testTag(QUESTION_COMMENTS_BUTTON_TAG),
            contentColor = skin.onSurface,
            contentPadding = actionPadding,
        ) {
            AppIcon(Icons.AutoMirrored.Filled.Comment, contentDescription = null, modifier = Modifier.size(AppDimens.IconSizeCompact))
            Spacer(Modifier.width(AppDimens.Space8))
            Text(
                text = commentCount?.let { ContentStrings.compactComments(it, formatCompactCount(it)) } ?: ContentStrings.comments,
                style = skin.footnote1,
            )
        }
        if (hasDetails) {
            AppOutlinedButton(
                onClick = onFollowClick,
                modifier = actionTarget.testTag(QUESTION_FOLLOW_BUTTON_TAG).semantics {
                    selected = isFollowing
                    contentDescription = if (isFollowing) ContentStrings.unfollow else ContentStrings.followQuestion
                },
                containerColor = if (isFollowing) skin.secondaryVariant else Color.Transparent,
                contentColor = if (isFollowing) skin.onSecondaryVariant else skin.primary,
            ) {
                AppIcon(
                    imageVector = if (isFollowing) Icons.Filled.Check else Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(AppDimens.IconSizeCompact),
                )
                Spacer(Modifier.width(AppDimens.Space8))
                Text(if (isFollowing) ContentStrings.following else ContentStrings.followQuestion, style = skin.footnote1)
            }
            AppButton(
                onClick = onWriteAnswerClick,
                modifier = actionTarget.testTag(QUESTION_WRITE_ANSWER_BUTTON_TAG),
                contentPadding = actionPadding,
            ) {
                AppIcon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(AppDimens.IconSizeCompact))
                Spacer(Modifier.width(AppDimens.Space8))
                Text(ContentStrings.writeAnswer, style = skin.footnote1)
            }
        }
    }
}
