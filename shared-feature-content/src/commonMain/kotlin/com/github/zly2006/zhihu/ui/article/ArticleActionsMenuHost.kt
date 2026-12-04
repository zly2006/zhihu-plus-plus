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

package com.github.zly2006.zhihu.ui.article

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.ui.components.AppBottomSheet
import com.github.zly2006.zhihu.ui.components.AppBottomSheetState
import com.github.zly2006.zhihu.ui.components.AppDimens

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ArticleActionsMenuHost(
    showMenu: Boolean,
    onDismissRequest: () -> Unit,
    sheetState: AppBottomSheetState,
    content: @Composable () -> Unit,
) {
    if (!showMenu) return
    val scrollState = rememberScrollState()
    AppBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = Modifier.testTag("article_actions_menu"),
        sheetState = sheetState,
        title = ContentStrings.moreOptions,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(scrollState)
                .padding(AppDimens.Space8),
        ) {
            content()
        }
    }
}
