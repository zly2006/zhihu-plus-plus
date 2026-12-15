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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.officialBadge
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.markdown.MarkdownSearchState
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.Topic
import com.github.zly2006.zhihu.navigation.resolveNavigationUrl
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppChip
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppEmptyState
import com.github.zly2006.zhihu.ui.components.AppPageTitleBarScrollState
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.ContentEndMarker
import com.github.zly2006.zhihu.ui.components.FeedItemSurface
import com.github.zly2006.zhihu.ui.components.PageTurnTarget
import com.github.zly2006.zhihu.ui.components.VotersSummary
import com.github.zly2006.zhihu.ui.components.appPageTitleBarScroll
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.usesFeedCards
import com.github.zly2006.zhihu.util.formatCompactCount
import com.github.zly2006.zhihu.util.formatFullDateTime
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PinContent(
    pin: DataHolder.Pin,
    scrollState: ScrollState,
    searchState: MarkdownSearchState?,
    contentPadding: PaddingValues,
    pageTurnTarget: PageTurnTarget,
    topBarScrollBehavior: AppPageTitleBarScrollState,
    environment: ZhihuApiEnvironment,
    likeCount: Int,
    canFollowAuthor: Boolean,
    authorFollowChanging: Boolean,
    authorFollowError: String?,
    onFollowAuthor: () -> Unit,
    pollVotingOptionId: String?,
    pollErrorMessage: String?,
    loadError: String?,
    likeFailure: PinLikeFailure?,
    isRefreshing: Boolean,
    refreshEnabled: Boolean,
    onRetry: () -> Unit,
    onRetryLike: (Boolean) -> Unit,
    onSocialCreditClick: () -> Unit,
    onPollVote: (pollId: String, optionId: String) -> Unit,
) {
    val navigator = LocalNavigator.current
    val skin = LocalAppSkinTokens.current
    val useCards = usesFeedCards()
    val gutter = Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageHorizontalPadding)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .appPageTitleBarScroll(topBarScrollBehavior)
            .pageTurnViewportWithGuide(pageTurnTarget)
            .verticalScroll(scrollState)
            .testTag(PIN_SCREEN_SCROLL_TAG)
            .padding(contentPadding)
            .padding(top = AppDimens.Space4, bottom = AppDimens.Space24),
    ) {
        if (loadError != null || likeFailure != null) {
            Column(gutter, verticalArrangement = Arrangement.spacedBy(AppDimens.Space4)) {
                if (loadError != null) {
                    Text(
                        text = ContentStrings.pinRefreshError(loadError),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag(PIN_SCREEN_ERROR_TAG),
                    )
                    AppTextButton(
                        text = ContentStrings.retry,
                        onClick = onRetry,
                        enabled = refreshEnabled,
                        modifier = Modifier.testTag(PIN_SCREEN_RETRY_TAG),
                    )
                }
                if (likeFailure != null) {
                    Text(
                        text = ContentStrings.operationError(likeFailure.message()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag(PIN_SCREEN_OPERATION_ERROR_TAG),
                    )
                    AppTextButton(
                        text = if (likeFailure.targetLiked) ContentStrings.retryLike else ContentStrings.retryUnlike,
                        onClick = { onRetryLike(likeFailure.targetLiked) },
                        enabled = !isRefreshing,
                    )
                }
            }
        }
        ReadingAuthorSurface(
            useCards = useCards,
            onAuthorClick = { navigator.onNavigate(Person(pin.author.id, pin.author.urlToken, pin.author.name)) },
            modifier = Modifier.testTag(PIN_SCREEN_AUTHOR_TAG),
        ) {
            ReadingByline(
                name = pin.author.name,
                avatarUrl = pin.author.avatarUrl,
                avatarDescription = ContentStrings.avatar,
                headline = pin.author.headline,
                badge = pin.author.badgeV2.officialBadge(),
                maxLines = Int.MAX_VALUE,
            ) {
                if (canFollowAuthor) {
                    ReadingAuthorFollowButton(
                        following = pin.author.isFollowing,
                        changing = authorFollowChanging,
                        onClick = onFollowAuthor,
                        modifier = Modifier.testTag(PIN_SCREEN_AUTHOR_FOLLOW_TAG),
                    )
                }
            }
        }

        Spacer(Modifier.height(AppDimens.Space4))
        Column(gutter, verticalArrangement = Arrangement.spacedBy(AppDimens.Space4)) {
            if (authorFollowError != null) {
                Text(
                    text = authorFollowError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag(PIN_SCREEN_AUTHOR_FOLLOW_ERROR_TAG),
                )
            }
            pin.ipInfo?.takeIf(String::isNotBlank)?.let { ipInfo ->
                Text(
                    text = ipInfo,
                    style = skin.footnote2,
                    color = skin.onSurfaceVariantSummary,
                    modifier = Modifier.testTag(PIN_SCREEN_IP_INFO_TAG),
                )
            }
            if (likeCount > 0) {
                val firstLiker = pin.likers.firstOrNull()
                VotersSummary(
                    text = if (firstLiker != null) {
                        ContentStrings.pinNamedLikes(likeCount, firstLiker.name, formatCompactCount(likeCount))
                    } else {
                        ContentStrings.pinLikes(likeCount, formatCompactCount(likeCount))
                    },
                    onClick = onSocialCreditClick,
                )
            }
            if (pin.contentHtml.isBlank() && pin.content.isEmpty() && pin.bottomPoll == null) {
                AppEmptyState(
                    title = ContentStrings.noVisibleBody,
                    description = ContentStrings.pinNoBodyHelp,
                    modifier = Modifier.testTag(PIN_SCREEN_BODY_EMPTY_TAG),
                )
            } else {
                PinHtmlContent(pin.contentHtml, scrollState, searchState)
            }

            val votingPoll = pin.bottomPoll?.voting
            if (votingPoll != null) {
                Spacer(Modifier.height(AppDimens.Space16))
                PinPollCard(
                    poll = votingPoll,
                    enabled = !isRefreshing,
                    votingOptionId = pollVotingOptionId,
                    errorMessage = pollErrorMessage,
                    onPollVote = onPollVote,
                )
            }

            val linkCard = pin.content.firstNotNullOfOrNull { it as? DataHolder.Pin.ContentLinkCard }
            if (linkCard != null) {
                Spacer(Modifier.height(AppDimens.Space16))
                var relatedPreview by remember(linkCard.dataContentType, linkCard.dataContentId, linkCard.url) {
                    mutableStateOf<PinLinkCardPreview?>(null)
                }
                var isRelatedLoading by remember(linkCard.dataContentType, linkCard.dataContentId, linkCard.url) {
                    mutableStateOf(true)
                }
                LaunchedEffect(linkCard.dataContentType, linkCard.dataContentId, linkCard.url) {
                    isRelatedLoading = true
                    relatedPreview = fetchPinLinkCardPreview(linkCard, environment)
                    isRelatedLoading = false
                }
                PinContentRelatedCard(
                    linkCard = linkCard,
                    relatedTitle = relatedPreview?.displayTitle,
                    relatedPreview = relatedPreview?.preview,
                    isRelatedLoading = isRelatedLoading,
                    onClick = {
                        val target = resolveLinkCardDestination(linkCard) ?: resolveNavigationUrl(linkCard.url)
                        val preview = relatedPreview
                        if (target is Article && preview != null) {
                            navigator.onNavigate(target.copy(title = preview.title, excerpt = preview.preview))
                        } else {
                            target?.let(navigator.onNavigate)
                        }
                    },
                )
            }
        }

        val topics = pin.topics.orEmpty()
        val showTimestamps = pin.created > 0 || pin.updated > 0
        if (topics.isNotEmpty() || showTimestamps) {
            Spacer(Modifier.height(AppDimens.Space8))
            Column(gutter, verticalArrangement = Arrangement.spacedBy(AppDimens.Space4)) {
                HorizontalDivider(thickness = AppDimens.DividerThickness)
                if (topics.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                    ) {
                        topics.forEach { topic ->
                            AppChip(
                                label = "# ${topic.name}",
                                selected = false,
                                onClick = { navigator.onNavigate(Topic(topic.id, topic.name)) },
                            )
                        }
                    }
                }
                if (showTimestamps) {
                    if (topics.isNotEmpty()) Spacer(Modifier.height(AppDimens.Space16))
                    Column(
                        modifier = Modifier.testTag(PIN_SCREEN_TIMESTAMP_TAG),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                    ) {
                        if (pin.created > 0) {
                            Text(
                                text = ContentStrings.publishedAt(formatFullDateTime(pin.created)),
                                style = skin.footnote2,
                                color = skin.onSurfaceVariantSummary,
                            )
                        }
                        if (pin.updated > 0 && pin.updated != pin.created) {
                            Text(
                                text = ContentStrings.editedAt(formatFullDateTime(pin.updated)),
                                style = skin.footnote2,
                                color = skin.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
        }
        Column(gutter) { ContentEndMarker() }
    }
}

@Composable
private fun PinContentRelatedCard(
    linkCard: DataHolder.Pin.ContentLinkCard,
    relatedTitle: String?,
    relatedPreview: String?,
    isRelatedLoading: Boolean,
    onClick: () -> Unit,
) {
    FeedItemSurface(
        modifier = Modifier.testTag(PIN_SCREEN_LINK_CARD_TAG),
        horizontalPadding = 0.dp,
        onClick = onClick,
    ) {
        Text(
            ContentStrings.relatedContent,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(AppDimens.Space8))
        if (isRelatedLoading) {
            Text(
                text = ContentStrings.loadingRelatedContent,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (!relatedTitle.isNullOrBlank()) {
            Text(
                text = relatedTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!relatedPreview.isNullOrBlank()) {
                Spacer(Modifier.height(AppDimens.Space4))
                Text(
                    text = relatedPreview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = "${linkCardTypeLabel(linkCard.dataContentType)} · ${linkCard.dataContentId}",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (relatedTitle.isNullOrBlank() && linkCard.url.isNotBlank()) {
            Spacer(Modifier.height(AppDimens.Space4))
            Text(
                text = linkCard.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun linkCardTypeLabel(dataContentType: String): String = when (dataContentType.lowercase()) {
    "answer" -> ContentStrings.answer
    "article" -> ContentStrings.article
    "question" -> ContentStrings.question
    "pin" -> ContentStrings.pin
    "people" -> ContentStrings.user
    "video", "zvideo" -> ContentStrings.video
    else -> dataContentType
}
