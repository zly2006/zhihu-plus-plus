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

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** Miuix 原生标签不接收逐项 modifier；testTags 仅用于 Material，Miuix 按容器 tag 和文本定位。 */
@Composable
fun AppTabRow(
    titles: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
    secondary: Boolean = false,
    testTags: List<String> = emptyList(),
    enabled: Boolean = true,
) {
    if (settingSkinIsMiuix()) {
        MiuixAppTabRow(
            titles = titles,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            modifier = modifier,
            scrollable = scrollable,
            secondary = secondary,
            enabled = enabled,
        )
        return
    }

    val tagFor: (Int) -> Modifier = { index ->
        testTags.getOrNull(index)?.let { Modifier.testTag(it) } ?: Modifier
    }

    if (scrollable) {
        val content: @Composable () -> Unit = {
            titles.forEachIndexed { index, title ->
                Tab(
                    selected = index == selectedIndex,
                    enabled = enabled,
                    onClick = { onSelect(index) },
                    text = { Text(title) },
                    modifier = tagFor(index),
                )
            }
        }
        if (secondary) {
            SecondaryScrollableTabRow(
                selectedTabIndex = selectedIndex,
                modifier = modifier,
                containerColor = MaterialTheme.colorScheme.background,
                edgePadding = AppDimens.PageHorizontalPadding,
                tabs = content,
            )
        } else {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedIndex,
                modifier = modifier,
                edgePadding = AppDimens.PageHorizontalPadding,
                tabs = content,
            )
        }
        return
    }

    if (secondary) {
        SecondaryTabRow(selectedTabIndex = selectedIndex, modifier = modifier) {
            titles.forEachIndexed { index, title ->
                Tab(
                    selected = index == selectedIndex,
                    enabled = enabled,
                    onClick = { onSelect(index) },
                    text = { Text(title) },
                    modifier = tagFor(index),
                )
            }
        }
        return
    }

    PrimaryTabRow(selectedTabIndex = selectedIndex, modifier = modifier) {
        titles.forEachIndexed { index, title ->
            Tab(
                selected = index == selectedIndex,
                enabled = enabled,
                onClick = { onSelect(index) },
                text = { Text(title) },
                modifier = tagFor(index),
            )
        }
    }
}

@Composable
internal expect fun MiuixAppTabRow(
    titles: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
    scrollable: Boolean,
    secondary: Boolean,
    enabled: Boolean,
)
