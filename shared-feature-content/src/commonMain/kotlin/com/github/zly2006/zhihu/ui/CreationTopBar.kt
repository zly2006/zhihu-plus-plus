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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppCompactTopBar
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix

/** 标题和操作放不下时将操作移到下一行；只在一个位置创建按钮和语义节点。 */
@Composable
internal fun CreationTopBar(
    title: String,
    actionLabel: String,
    onBack: () -> Unit,
    backTag: String,
    actionPadding: Dp = AppDimens.Space4,
    action: @Composable () -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val miuix = settingSkinIsMiuix()
    val titleStyle = if (miuix) LocalAppSkinTokens.current.title3 else MaterialTheme.typography.titleLarge
    val actionStyle = if (miuix) LocalAppSkinTokens.current.main else MaterialTheme.typography.labelLarge
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val requiredWidth = with(LocalDensity.current) {
            val titleWidth = measurer.measure(title, style = titleStyle, softWrap = false).size.width
            val actionWidth = measurer.measure(actionLabel, style = actionStyle, softWrap = false).size.width
            (titleWidth + actionWidth).toDp()
        } + AppDimens.TouchTarget + AppDimens.PageHorizontalPadding * 2 + AppDimens.Space24 * 2
        val separateAction = maxWidth < requiredWidth
        Column {
            AppCompactTopBar(
                title = title,
                onBack = onBack,
                backTag = backTag,
                actions = { if (!separateAction) action() },
            )
            if (separateAction) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageHorizontalPadding, vertical = actionPadding),
                    horizontalArrangement = Arrangement.End,
                ) { action() }
            }
        }
    }
}
