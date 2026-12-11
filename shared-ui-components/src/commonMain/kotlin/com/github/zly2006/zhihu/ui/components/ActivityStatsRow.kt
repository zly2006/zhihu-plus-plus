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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.util.formatCompactCount

/** 个人动态和关注动态共用计数呈现；只有提供了入口的计数才可点击。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityStatsRow(
    likes: Int?,
    favorites: Int?,
    comments: Int?,
    onViewLikes: (() -> Unit)? = null,
    onManageFavorites: (() -> Unit)? = null,
    onViewComments: (() -> Unit)? = null,
) {
    if (likes == null && favorites == null && comments == null) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space16), itemVerticalAlignment = Alignment.CenterVertically) {
        if (likes != null) ActivityStat(Icons.Outlined.ThumbUp, ReaderStrings.likes, likes, ReaderStrings.viewLikesDetail, onViewLikes)
        if (favorites != null) ActivityStat(Icons.Outlined.BookmarkBorder, ReaderStrings.saves, favorites, ReaderStrings.manageSavesDetail, onManageFavorites)
        if (comments != null) ActivityStat(Icons.Outlined.ChatBubbleOutline, ReaderStrings.comments, comments, ReaderStrings.viewComments, onViewComments)
    }
}

@Composable
private fun ActivityStat(icon: ImageVector, label: String, count: Int, clickLabel: String, onClick: (() -> Unit)?) {
    val skin = LocalAppSkinTokens.current
    val action = if (onClick == null) {
        Modifier
    } else {
        Modifier
            .sizeIn(minWidth = AppDimens.TouchTarget, minHeight = AppDimens.TouchTarget)
            .contentClickable(onClickLabel = clickLabel, onClick = onClick)
            .padding(AppDimens.Space4)
    }
    Row(
        modifier = action.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(icon, label, Modifier.size(AppDimens.IconSizeCompact), tint = skin.onSurfaceVariantActions)
        Text(formatCompactCount(count), style = skin.footnote1.copy(fontWeight = FontWeight.SemiBold), color = skin.onSurface, maxLines = 1)
    }
}
