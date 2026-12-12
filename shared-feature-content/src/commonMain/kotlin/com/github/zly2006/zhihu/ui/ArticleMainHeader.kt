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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.OfficialBadge
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.Topic
import com.github.zly2006.zhihu.theme.AppSkinTokens
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppCard
import com.github.zly2006.zhihu.ui.components.AppChip
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.AuthorBadge
import com.github.zly2006.zhihu.ui.components.appTitleClickActions
import com.github.zly2006.zhihu.ui.components.contentClickable
import com.github.zly2006.zhihu.util.formatCompactCount
import com.github.zly2006.zhihu.util.formatFullDateTime
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment

/** 作者行整体提供点击反馈，元数据留在容器外，关注按钮独立处理点击。 */
@Composable
internal fun ReadingAuthorSurface(
    useCards: Boolean,
    onAuthorClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cardInset = AppDimens.Space8
    val authorContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(
                horizontal = AppDimens.PageHorizontalPadding - if (useCards) cardInset else 0.dp,
                vertical = AppDimens.Space4,
            ),
            content = content,
        )
    }
    if (useCards) {
        AppCard(
            modifier = modifier.fillMaxWidth().padding(horizontal = cardInset),
            onClick = onAuthorClick,
        ) { authorContent() }
    } else {
        Column(
            modifier.fillMaxWidth().then(
                if (onAuthorClick != null) Modifier.contentClickable(shape = RectangleShape, onClick = onAuthorClick) else Modifier,
            ),
        ) {
            authorContent()
            HorizontalDivider(thickness = AppDimens.DividerThickness)
        }
    }
}

@Composable
internal fun ArticleContentTitle(
    title: String,
    skin: AppSkinTokens,
    onOpenQuestion: (() -> Unit)?,
    onTitleDoubleClick: () -> Unit,
) {
    Text(
        text = title,
        style = skin.title2,
        fontWeight = FontWeight.SemiBold,
        color = skin.onSurface,
        modifier = Modifier
            .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space8)
            .testTag(ARTICLE_FULL_TITLE_TAG)
            .semantics { heading() }
            .appTitleClickActions(onClick = onOpenQuestion, onDoubleClick = onTitleDoubleClick),
    )
}

@Composable
internal fun ArticleMainHeader(
    viewModel: ArticleViewModel,
    navigator: Navigator,
    environment: PaginationEnvironment,
    useCards: Boolean,
) {
    ReadingAuthorSurface(
        useCards = useCards,
        onAuthorClick = if (viewModel.authorId.isNotBlank() || viewModel.authorUrlToken.isNotBlank()) {
            { navigator.onNavigate(Person(viewModel.authorId, viewModel.authorUrlToken, viewModel.authorName)) }
        } else {
            null
        },
    ) {
        ReadingByline(
            name = viewModel.authorName,
            avatarUrl = viewModel.authorAvatarSrc,
            avatarDescription = ContentStrings.authorAvatar,
            headline = viewModel.authorBio,
            badge = viewModel.authorBadge,
        ) {
            if (viewModel.canFollowAuthor) {
                ReadingAuthorFollowButton(
                    following = viewModel.authorIsFollowing,
                    changing = viewModel.authorFollowChanging,
                    onClick = { viewModel.toggleAuthorFollow(environment) },
                    modifier = Modifier.testTag(ARTICLE_AUTHOR_FOLLOW_TAG),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ArticleMainMetadata(
    article: Article,
    viewModel: ArticleViewModel,
    navigator: Navigator,
    environment: PaginationEnvironment,
    pinAnswerDate: Boolean,
    onShowVoters: () -> Unit,
) {
    if (article.type == ArticleType.Article && viewModel.topics.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            viewModel.topics.forEach { topic ->
                AppChip(
                    label = "# ${topic.name}",
                    selected = false,
                    onClick = { navigator.onNavigate(Topic(topic.id, topic.name)) },
                )
            }
        }
    }
    val endorsements = viewModel.endorsements
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
    ) {
        if (pinAnswerDate) {
            ArticleDateTexts(viewModel)
        }
        ArticleVotersSocialCredit(
            article = article,
            viewModel = viewModel,
            environment = environment,
            onShowVoters = onShowVoters,
        )
        if (endorsements.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                endorsements.forEach { endorsement ->
                    AnswerEndorsementChip(endorsement)
                }
            }
        }
    }
}

@Composable
internal fun ArticleDateTexts(viewModel: ArticleViewModel) {
    val skin = LocalAppSkinTokens.current
    if (viewModel.createdAt > 0) {
        Text(
            ContentStrings.publishedAt(formatFullDateTime(viewModel.createdAt)),
            color = skin.onSurfaceVariantSummary,
            style = skin.footnote2,
        )
    }
    if (viewModel.updatedAt > 0 && viewModel.createdAt != viewModel.updatedAt) {
        Text(
            ContentStrings.editedAt(formatFullDateTime(viewModel.updatedAt)),
            color = skin.onSurfaceVariantSummary,
            style = skin.footnote2,
        )
    }
}

@Composable
private fun ArticleVotersSocialCredit(
    article: Article,
    viewModel: ArticleViewModel,
    environment: PaginationEnvironment,
    onShowVoters: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        val text = viewModel.votersSocialText.ifBlank {
            when (article.type) {
                ArticleType.Answer -> ContentStrings.answerUpvotes(viewModel.votersTotal, formatCompactCount(viewModel.votersTotal))
                ArticleType.Article -> ContentStrings.articleUpvotes(viewModel.votersTotal, formatCompactCount(viewModel.votersTotal))
            }
        }
        val votersTextModifier = if (article.type == ArticleType.Answer && viewModel.httpClient != null) {
            Modifier.contentClickable {
                onShowVoters()
                if (viewModel.voters.items.isEmpty()) {
                    viewModel.loadMoreVoters(environment, reset = true)
                }
            }
        } else {
            Modifier
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = votersTextModifier,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (viewModel.aigc.supportVoterCount > 0) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = when (article.type) {
                ArticleType.Answer -> ContentStrings.answerAiVotes(viewModel.aigc.supportVoterCount, formatCompactCount(viewModel.aigc.supportVoterCount))
                ArticleType.Article -> ContentStrings.articleAiVotes(viewModel.aigc.supportVoterCount, formatCompactCount(viewModel.aigc.supportVoterCount))
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadingByline(
    name: String,
    avatarUrl: String,
    avatarDescription: String,
    headline: String,
    badge: OfficialBadge?,
    maxLines: Int = 1,
    trailing: @Composable () -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    val textMeasurer = rememberTextMeasurer()
    val minimumWidth = with(LocalDensity.current) {
        textMeasurer
            .measure(name.take(4), style = skin.title4, softWrap = false)
            .size.width
            .toDp() +
            AppDimens.Space32 + AppDimens.Space8
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .widthIn(min = minimumWidth)
                .weight(1f)
                .heightIn(min = AppDimens.TouchTarget),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val avatarModifier = Modifier
                .size(AppDimens.Space32)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            if (avatarUrl.isNotEmpty()) {
                AsyncImage(model = avatarUrl, contentDescription = avatarDescription, modifier = avatarModifier)
            } else {
                Box(avatarModifier)
            }
            Spacer(modifier = Modifier.width(AppDimens.Space8))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        style = skin.title4,
                        color = skin.onSurface,
                        maxLines = maxLines,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badge != null) {
                        Spacer(modifier = Modifier.width(AppDimens.Space4))
                        AuthorBadge(badge)
                    }
                }
                if (headline.isNotEmpty()) {
                    Text(
                        text = headline,
                        style = skin.footnote2,
                        color = skin.onSurfaceVariantSummary,
                        maxLines = maxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        trailing()
    }
}

@Composable
internal fun ReadingAuthorFollowButton(
    following: Boolean,
    changing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalAppSkinTokens.current
    AppTextButton(
        onClick = onClick,
        enabled = !changing,
        contentPadding = PaddingValues(horizontal = AppDimens.Space8),
        modifier = modifier.heightIn(min = AppDimens.TouchTarget),
    ) {
        Text(
            text = if (following) ContentStrings.following else ContentStrings.follow,
            style = skin.footnote1,
            maxLines = 1,
        )
    }
}
