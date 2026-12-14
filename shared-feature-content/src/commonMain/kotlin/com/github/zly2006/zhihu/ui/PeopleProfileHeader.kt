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

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.OfficialBadge
import com.github.zly2006.zhihu.data.officialBadge
import com.github.zly2006.zhihu.data.officialBadgeDetails
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppOutlinedButton
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.AuthorBadge
import com.github.zly2006.zhihu.ui.components.contentClickable
import com.github.zly2006.zhihu.ui.platform.rememberImagePreviewOpener
import com.github.zly2006.zhihu.ui.platform.rememberWebViewUrlOpener
import com.github.zly2006.zhihu.util.formatCompactCount
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import zhihu.uicomponents.generated.resources.Res
import zhihu.uicomponents.generated.resources.ic_zh_plus_author_badge

@Composable
private fun StatItem(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    tag: String? = null,
) {
    val skin = LocalAppSkinTokens.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppDimens.Space2, Alignment.CenterVertically),
        modifier = modifier
            .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
            .heightIn(min = AppDimens.TouchTarget)
            .contentClickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$value $label" }
            .padding(horizontal = AppDimens.Space4, vertical = AppDimens.Space4),
    ) {
        Text(text = formatCompactCount(value), style = skin.title3, color = skin.onSurface, fontWeight = FontWeight.SemiBold)
        Text(text = label, style = skin.footnote2, color = skin.onSurfaceVariantSummary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun OfficialBadgeDetails(
    badges: List<OfficialBadge>,
    modifier: Modifier = Modifier,
) {
    if (badges.isEmpty()) return
    val primaryBadge = badges.first()
    val skin = LocalAppSkinTokens.current
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (primaryBadge.iconUrl.isNotBlank()) {
                if (primaryBadge.iconUrl == DataHolder.ZH_PLUS_AUTHOR_BADGE_ICON) {
                    Image(
                        painter = painterResource(Res.drawable.ic_zh_plus_author_badge),
                        contentDescription = primaryBadge.description,
                        modifier = Modifier
                            .padding(end = AppDimens.Space6)
                            .size(AppDimens.IconSizeCompact),
                    )
                } else {
                    AsyncImage(
                        model = primaryBadge.iconUrl,
                        contentDescription = primaryBadge.description,
                        modifier = Modifier
                            .padding(end = AppDimens.Space6)
                            .size(AppDimens.IconSizeCompact),
                    )
                }
            }
            Text(
                text = "${primaryBadge.peopleDetailTitle}: ${primaryBadge.description}",
                style = skin.footnote2,
                color = skin.onSurfaceVariantSummary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (badges.size > 1) {
                Spacer(Modifier.width(AppDimens.Space6))
                Text(
                    text = "+${badges.size - 1}",
                    style = skin.footnote2,
                    color = skin.onSurfaceVariantSummary,
                )
            }
        }
    }
}

private val OfficialBadge.peopleDetailTitle: String
    get() = when {
        title == "认证" || title == "已认证的个人" -> ContentStrings.verificationInfo
        else -> title
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UserInfoHeader(
    viewModel: PersonViewModel,
    pagerState: PagerState,
    modifier: Modifier = Modifier,
    onFollowToggle: () -> Unit,
    moreActions: @Composable () -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    val coroutineScope = rememberCoroutineScope()
    val openImagePreview = rememberImagePreviewOpener()
    val openWebUrl = rememberWebViewUrlOpener()
    var showFullProfile by rememberSaveable(viewModel.person.userTokenOrId) { mutableStateOf(false) }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val nameStyle = skin.headline2.copy(fontWeight = FontWeight.SemiBold)
    val minimumNameWidth = with(density) {
        textMeasurer
            .measure(viewModel.name.take(4), style = nameStyle, softWrap = false)
            .size.width
            .toDp()
    }
    val badge = viewModel.officialBadge
    val badgeWidth = if (badge?.iconUrl.isNullOrBlank()) 0.dp else AppDimens.Space6 + AppDimens.IconSizeCompact
    val minimumIdentityWidth = AppDimens.ProfileHeroAvatarHeight + AppDimens.Space12 + minimumNameWidth + badgeWidth
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppDimens.Space8),
        verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.HeaderActionSpacing, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.widthIn(min = minimumIdentityWidth).weight(1f),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = viewModel.avatar,
                    contentDescription = ContentStrings.userAvatar,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .testTag(PEOPLE_SCREEN_AVATAR_TAG)
                        .size(AppDimens.ProfileHeroAvatarHeight)
                        .background(skin.surfaceContainerHigh, CircleShape)
                        .contentClickable(
                            enabled = viewModel.avatar.isNotBlank(),
                            shape = CircleShape,
                        ) {
                            openImagePreview(viewModel.avatar.substringBefore("_") + ".jpg")
                        },
                )
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = viewModel.name,
                        style = nameStyle,
                        color = skin.onSurface,
                        modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                    )
                    AuthorBadge(
                        badge = badge,
                        modifier = Modifier.padding(start = AppDimens.Space6).testTag(PEOPLE_SCREEN_OFFICIAL_BADGE_TAG),
                    )
                }
            }
            val followModifier = Modifier
                .heightIn(min = AppDimens.TouchTarget)
                .testTag(PEOPLE_SCREEN_FOLLOW_BUTTON_TAG)
                .semantics {
                    selected = viewModel.isFollowing
                    role = Role.Button
                }
            if (viewModel.isFollowing) {
                AppOutlinedButton(onClick = onFollowToggle, modifier = followModifier) {
                    Text(ContentStrings.following)
                }
            } else {
                AppButton(onClick = onFollowToggle, modifier = followModifier) {
                    AppIcon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(AppDimens.IconSizeSmall))
                    Spacer(Modifier.width(AppDimens.Space4))
                    Text(ContentStrings.follow)
                }
            }
            moreActions()
        }
        if (viewModel.headline.isNotBlank() || viewModel.officialBadgeDetails.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppDimens.TouchTarget)
                    .contentClickable { showFullProfile = true }
                    .testTag(PEOPLE_SCREEN_PROFILE_DETAILS_TAG)
                    .semantics { contentDescription = ContentStrings.viewFullProfile },
                horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                ) {
                    if (viewModel.headline.isNotBlank()) {
                        Text(
                            text = viewModel.headline,
                            style = skin.body2,
                            color = skin.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OfficialBadgeDetails(badges = viewModel.officialBadgeDetails)
                }
                AppIcon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = skin.onSurfaceVariantActions,
                    modifier = Modifier.size(AppDimens.IconSizeCompact),
                )
            }
        }
        viewModel.githubSocial?.let { githubSocial ->
            Row(
                modifier = Modifier
                    .testTag(PEOPLE_SCREEN_GITHUB_STARS_TAG)
                    .heightIn(min = AppDimens.TouchTarget)
                    .contentClickable { openWebUrl(githubSocial.profileUrl) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.Space6),
            ) {
                githubSocial.iconUrl?.let { iconUrl ->
                    AsyncImage(model = iconUrl, contentDescription = null, modifier = Modifier.size(AppDimens.IconSizeSmall))
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.Space6),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.Space2),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = githubSocial.title,
                        style = skin.body2,
                        color = skin.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = ContentStrings.githubStars(githubSocial.starCount),
                        style = skin.footnote1,
                        color = skin.onSurfaceVariantSummary,
                    )
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val statSpacingPx = with(density) { AppDimens.Space6.roundToPx() }
            val minimumStatWidthPx = with(density) {
                listOf(
                    ContentStrings.answers to viewModel.answerCount,
                    ContentStrings.articles to viewModel.articleCount,
                    ContentStrings.followers to viewModel.followerCount,
                    ContentStrings.followingPeople to viewModel.followingCount,
                ).maxOf { (label, value) ->
                    maxOf(
                        textMeasurer.measure(formatCompactCount(value), style = skin.title3.copy(fontWeight = FontWeight.SemiBold), softWrap = false).size.width,
                        textMeasurer.measure(label, style = skin.footnote2, softWrap = false).size.width,
                    )
                } + AppDimens.Space4.roundToPx() * 2
            }
            val columns = when {
                constraints.maxWidth >= minimumStatWidthPx * 4 + statSpacingPx * 3 -> 4
                constraints.maxWidth >= minimumStatWidthPx * 2 + statSpacingPx -> 2
                else -> 1
            }
            // 窄栏按可用宽度分列；宽栏不把统计值拉开到两端。
            val statWidth = with(density) {
                val available = (constraints.maxWidth - statSpacingPx * (columns - 1)) / columns
                minOf(available, maxOf(minimumStatWidthPx, AppDimens.Space96.roundToPx())).toDp()
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.Space6),
                verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                maxItemsInEachRow = columns,
            ) {
                StatItem(ContentStrings.answers, viewModel.answerCount, modifier = Modifier.width(statWidth), onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(PEOPLE_ANSWERS_PAGE) }
                }, tag = PEOPLE_SCREEN_ANSWER_COUNT_TAG)
                StatItem(ContentStrings.articles, viewModel.articleCount, modifier = Modifier.width(statWidth), onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(PEOPLE_ARTICLES_PAGE) }
                }, tag = PEOPLE_SCREEN_ARTICLE_COUNT_TAG)
                StatItem(ContentStrings.followers, viewModel.followerCount, modifier = Modifier.width(statWidth), onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(7) }
                }, tag = PEOPLE_SCREEN_FOLLOWER_COUNT_TAG)
                StatItem(ContentStrings.followingPeople, viewModel.followingCount, modifier = Modifier.width(statWidth), onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(8) }
                }, tag = PEOPLE_SCREEN_FOLLOWING_COUNT_TAG)
            }
        }
    }
    if (showFullProfile) {
        AppAlertDialog(
            title = { Text(viewModel.name) },
            text = {
                Text(
                    buildString {
                        append(viewModel.headline)
                        viewModel.officialBadgeDetails.forEach { badge ->
                            if (isNotEmpty()) append("\n\n")
                            append(badge.peopleDetailTitle).append(": ").append(badge.description)
                        }
                    },
                )
            },
            confirmButton = {
                AppTextButton(ContentStrings.close, { showFullProfile = false })
            },
            onDismissRequest = { showFullProfile = false },
        )
    }
}
