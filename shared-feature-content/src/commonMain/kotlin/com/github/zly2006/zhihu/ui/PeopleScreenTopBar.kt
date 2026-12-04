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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppMetadataLoadState
import com.github.zly2006.zhihu.ui.components.AppMoreMenu
import com.github.zly2006.zhihu.ui.components.AppTabRow
import com.github.zly2006.zhihu.ui.components.AppTopBar
import com.github.zly2006.zhihu.ui.components.AppVerticalChevron
import com.github.zly2006.zhihu.viewmodel.ProfileLoadEnvironment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeopleScreenTopBar(
    viewModel: PersonViewModel,
    pagerState: PagerState,
    headerState: TopAppBarState,
    profileScrollState: ScrollState,
    onTitleDoubleClick: () -> Unit,
    onSearch: (() -> Unit)?,
    showActionsMenu: Boolean,
    onShowActionsMenuChange: (Boolean) -> Unit,
    onRequestBlockConfirm: () -> Unit,
    navigator: Navigator,
    profileEnvironment: ProfileLoadEnvironment,
    coroutineScope: CoroutineScope,
    userMessages: UserMessageSink,
) {
    val skin = LocalAppSkinTokens.current
    val collapsed = headerState.heightOffset < headerState.heightOffsetLimit / 2f
    val bottomInset = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.TopCenter,
    ) {
        val availableHeight = (maxHeight - bottomInset).coerceAtLeast(0.dp)
        val listSpace = minOf(AppDimens.Space160, availableHeight / 4)
        // 标题和标签不参与折叠；资料较长时仍给实际列表保留可滚动空间。
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = availableHeight - listSpace),
        ) {
            AppTopBar(
                title = {
                    Text(
                        text = if (collapsed) {
                            viewModel.name.ifBlank { ContentStrings.profile }
                        } else {
                            ContentStrings.profile
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                onBack = navigator.onNavigateBack,
                backTag = PEOPLE_SCREEN_BACK_BUTTON_TAG,
                onTitleDoubleClick = onTitleDoubleClick,
                actions = {
                    AppIconButton(
                        onClick = { headerState.heightOffset = if (collapsed) 0f else headerState.heightOffsetLimit },
                        modifier = Modifier.testTag("people_screen_profile_toggle"),
                    ) {
                        AppVerticalChevron(
                            up = !collapsed,
                            contentDescription = if (collapsed) ContentStrings.expandDetails else ContentStrings.collapseDetails,
                        )
                    }
                    if (onSearch != null) {
                        AppIconButton(
                            onClick = onSearch,
                            modifier = Modifier.testTag(PEOPLE_SCREEN_SEARCH_BUTTON_TAG),
                        ) {
                            AppIcon(
                                Icons.Default.Search,
                                contentDescription = ContentStrings.searchAuthorContent,
                                modifier = Modifier.size(AppDimens.IconSizeMedium),
                            )
                        }
                    }
                },
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val header = measurable.measure(constraints)
                        val offset = headerState.heightOffset.roundToInt().coerceIn(-header.height, 0)
                        val visibleHeight = header.height + offset
                        layout(header.width, visibleHeight) {
                            if (visibleHeight > 0) header.placeRelative(0, offset)
                        }
                    }.onSizeChanged { size ->
                        val limit = -size.height.toFloat()
                        if (limit != headerState.heightOffsetLimit) {
                            val fraction = headerState.collapsedFraction
                            headerState.heightOffsetLimit = limit
                            headerState.heightOffset = fraction * limit
                        }
                    }.verticalScroll(profileScrollState),
            ) {
                UserInfoHeader(
                    viewModel = viewModel,
                    pagerState = pagerState,
                    modifier = Modifier
                        .padding(horizontal = AppDimens.PageHorizontalPadding)
                        .testTag(PEOPLE_SCREEN_HEADER_TAG),
                    onFollowToggle = {
                        coroutineScope.launch {
                            try {
                                viewModel.toggleFollow(profileEnvironment)
                            } catch (e: Exception) {
                                userMessages.showShortMessage(ContentStrings.operationError(e.message))
                            }
                        }
                    },
                ) {
                    AppMoreMenu(
                        expanded = showActionsMenu,
                        onExpand = { onShowActionsMenuChange(true) },
                        onDismissRequest = { onShowActionsMenuChange(false) },
                        contentDescription = ContentStrings.moreOptions,
                        modifier = Modifier.testTag(PEOPLE_SCREEN_MORE_BUTTON_TAG),
                        menuModifier = Modifier.testTag("people_more_menu"),
                    ) {
                        AppDropdownMenuItem(
                            text = { Text(if (viewModel.isBlocking) ContentStrings.unblockUser else ContentStrings.blockUser, color = skin.error) },
                            leadingIcon = { AppIcon(Icons.Default.Block, contentDescription = null, tint = skin.error) },
                            modifier = Modifier.testTag(PEOPLE_SCREEN_BLOCK_BUTTON_TAG),
                            onClick = {
                                onShowActionsMenuChange(false)
                                if (viewModel.isBlocking) {
                                    coroutineScope.launch {
                                        try {
                                            viewModel.toggleBlock(profileEnvironment)
                                            userMessages.showShortMessage(ContentStrings.userUnblocked)
                                        } catch (error: Exception) {
                                            userMessages.showShortMessage(ContentStrings.operationError(error.message))
                                        }
                                    }
                                } else {
                                    onRequestBlockConfirm()
                                }
                            },
                        )
                        AppDropdownMenuItem(
                            text = { Text(if (viewModel.isBlockedInRecommendations) ContentStrings.unblockRecommendations else ContentStrings.blockRecommendations) },
                            leadingIcon = { AppIcon(Icons.Default.VisibilityOff, contentDescription = null) },
                            modifier = Modifier.testTag(PEOPLE_SCREEN_RECOMMENDATION_BLOCK_BUTTON_TAG),
                            onClick = {
                                onShowActionsMenuChange(false)
                                coroutineScope.launch {
                                    try {
                                        viewModel.toggleRecommendationBlock(profileEnvironment)
                                        userMessages.showShortMessage(if (viewModel.isBlockedInRecommendations) ContentStrings.recommendationsBlocked else ContentStrings.recommendationsUnblocked)
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        userMessages.showShortMessage(ContentStrings.operationError(error.message))
                                    }
                                }
                            },
                        )
                        AppDropdownMenuItem(
                            text = { Text(if (viewModel.isBlockedAsQuestionAuthor) ContentStrings.unblockQuestions else ContentStrings.blockQuestions) },
                            leadingIcon = { AppIcon(Icons.Default.QuestionAnswer, contentDescription = null) },
                            modifier = Modifier.testTag(PEOPLE_SCREEN_QUESTION_AUTHOR_BLOCK_BUTTON_TAG),
                            onClick = {
                                onShowActionsMenuChange(false)
                                coroutineScope.launch {
                                    try {
                                        viewModel.toggleQuestionAuthorBlock(profileEnvironment)
                                        userMessages.showShortMessage(if (viewModel.isBlockedAsQuestionAuthor) ContentStrings.questionsBlocked else ContentStrings.questionsUnblocked)
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        userMessages.showShortMessage(ContentStrings.operationError(error.message))
                                    }
                                }
                            },
                        )
                    }
                }
                AppMetadataLoadState(
                    isLoading = viewModel.isProfileLoading,
                    errorMessage = viewModel.profileErrorMessage,
                    hasContent = viewModel.hasLoadedProfile,
                    onRetry = { coroutineScope.launch { viewModel.load(profileEnvironment) } },
                    loadingTag = PEOPLE_SCREEN_PROFILE_LOADING_TAG,
                    errorTag = PEOPLE_SCREEN_PROFILE_ERROR_TAG,
                    retryTag = PEOPLE_SCREEN_PROFILE_RETRY_TAG,
                )
            }
            AppTabRow(
                titles = PEOPLE_SCREEN_TITLES,
                selectedIndex = pagerState.currentPage,
                onSelect = { index ->
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(index)
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag(PEOPLE_SCREEN_TAB_ROW_TAG),
                scrollable = true,
                secondary = true,
                testTags = PEOPLE_SCREEN_TITLES.indices.map { "people_screen_tab_$it" },
            )
        }
    }
}
