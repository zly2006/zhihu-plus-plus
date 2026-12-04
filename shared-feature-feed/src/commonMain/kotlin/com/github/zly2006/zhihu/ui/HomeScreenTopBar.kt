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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil3.compose.SubcomposeAsyncImage
import com.github.zly2006.zhihu.i18n.FeedStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppBadge
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppSearchBar
import com.github.zly2006.zhihu.ui.components.appGlassBlur
import com.github.zly2006.zhihu.ui.components.appGlassContainerColor
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix

@Composable
private fun HomeAccountAvatarAction(
    avatarUrl: String?,
    unreadCount: Int,
    showUnreadBadge: Boolean,
    onClick: () -> Unit,
) {
    val accountLabel = FeedStrings.account
    AppIconButton(
        onClick = onClick,
        modifier = Modifier
            .size(AppDimens.TouchTarget)
            .testTag(HOME_ACCOUNT_BUTTON_TAG)
            .semantics { contentDescription = accountLabel },
    ) {
        Box(
            modifier = Modifier.size(AppDimens.AvatarSizeCompact),
            contentAlignment = Alignment.Center,
        ) {
            /** Coil 错误槽会传递头像的最小尺寸，回退图标仍保持标准尺寸。 */
            val fallbackIcon: @Composable () -> Unit = {
                AppIcon(
                    Icons.Outlined.Person,
                    contentDescription = null,
                    modifier = Modifier.wrapContentSize().size(AppDimens.IconSizeMedium),
                )
            }
            if (avatarUrl.isNullOrBlank()) {
                fallbackIcon()
            } else {
                SubcomposeAsyncImage(
                    model = avatarUrl,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize().clip(CircleShape),
                    error = { fallbackIcon() },
                    contentScale = ContentScale.Crop,
                )
            }
            if (showUnreadBadge && unreadCount > 0) {
                AppBadge(modifier = Modifier.align(Alignment.TopEnd).testTag(HOME_ACCOUNT_BADGE_TAG))
            }
        }
    }
}

@Composable
internal fun HomeScreenTopBar(
    avatarUrl: String?,
    unreadCount: Int,
    showUnreadBadge: Boolean,
    onSearchClick: () -> Unit,
    onAccountClick: () -> Unit,
    pageBackground: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            /** 固定顶栏采样下方滚动内容以呈现磨砂效果。 */
            .then(
                Modifier.appGlassBlur(
                    shape = RectangleShape,
                    tint = (
                        if (settingSkinIsMiuix()) {
                            LocalAppSkinTokens.current.surfaceContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        }
                    ).copy(alpha = 0.30f),
                ),
            ).background(appGlassContainerColor(pageBackground))
            .statusBarsPadding()
            .testTag(HOME_TOP_ACTIONS_TAG)
            .padding(top = AppDimens.Space8, bottom = AppDimens.Space4)
            .padding(horizontal = AppDimens.PageHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppSearchBar(
            hint = FeedStrings.search,
            onClick = onSearchClick,
            modifier = Modifier.weight(1f).testTag(HOME_SEARCH_BUTTON_TAG),
        )
        HomeAccountAvatarAction(
            avatarUrl = avatarUrl,
            unreadCount = unreadCount,
            showUnreadBadge = showUnreadBadge,
            onClick = onAccountClick,
        )
    }
}
