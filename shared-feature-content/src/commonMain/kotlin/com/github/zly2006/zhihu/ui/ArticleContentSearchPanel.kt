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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.article.ArticleContentSearchState
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppSearchField
import com.github.zly2006.zhihu.ui.components.appGlassContainerColor

@Composable
internal fun ArticleContentSearchPanel(state: ArticleContentSearchState) {
    val skin = LocalAppSkinTokens.current
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(state.visible) {
        if (state.visible) focusRequester.requestFocus()
    }
    val glass = appGlassContainerColor(MaterialTheme.colorScheme.background) == Color.Transparent
    Box(
        modifier = Modifier
            .widthIn(max = AppDimens.ArticleReadingMaxWidth)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background.copy(alpha = if (glass) 0.90f else 1f))
            .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space8)
            .testTag("article_search_panel"),
    ) {
        Column(Modifier.padding(horizontal = AppDimens.Space12, vertical = AppDimens.Space8)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppSearchField(
                    state = state.query,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("article_search_field"),
                    placeholder = ContentStrings.searchContent,
                    containerColor = if (glass) Color.Transparent else Color.Unspecified,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    onKeyboardAction = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        state.retry()
                    },
                )
                if (state.matchCount > 0) {
                    Text(
                        text = "${state.current + 1}/${state.matchCount}",
                        maxLines = 1,
                        style = skin.footnote1,
                        color = skin.onSurfaceVariantSummary,
                        modifier = Modifier
                            .padding(horizontal = AppDimens.Space8)
                            .testTag("article_search_status"),
                    )
                    AppIconButton(
                        onClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            state.previous()
                        },
                        compact = true,
                        modifier = Modifier.testTag("article_search_previous"),
                    ) {
                        AppIcon(Icons.Default.KeyboardArrowUp, contentDescription = ContentStrings.previousMatch)
                    }
                    AppIconButton(
                        onClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            state.next()
                        },
                        compact = true,
                        modifier = Modifier.testTag("article_search_next"),
                    ) {
                        AppIcon(Icons.Default.KeyboardArrowDown, contentDescription = ContentStrings.nextMatch)
                    }
                }
                AppIconButton(
                    onClick = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                        state.hide()
                    },
                    modifier = Modifier.testTag("article_search_close"),
                ) {
                    AppIcon(Icons.Default.Close, contentDescription = ContentStrings.closeSearch)
                }
            }
            val status = when {
                state.locating -> ContentStrings.locatingMatch
                state.failed -> ContentStrings.locateMatchFailed
                state.query.text.isBlank() -> ContentStrings.searchContentEmptyHint
                state.matchCount == 0 -> ContentStrings.noSearchMatches
                else -> null
            }
            if (status != null) {
                Text(
                    text = status,
                    style = skin.footnote2,
                    color = if (state.failed) skin.error else skin.onSurfaceVariantSummary,
                    modifier = Modifier
                        .padding(top = AppDimens.Space4)
                        .then(if (state.failed) Modifier.clickable(onClick = state::retry) else Modifier)
                        .testTag("article_search_location_status"),
                )
            }
        }
    }
}
