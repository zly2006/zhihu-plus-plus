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

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** 不带文字时仅显示圆点；是否显示由当前未读状态决定。 */
@Composable
fun AppBadge(label: String? = null, modifier: Modifier = Modifier) {
    if (settingSkinIsMiuix()) {
        MiuixAppBadge(label, modifier)
    } else {
        Badge(modifier = modifier, content = label?.let { text -> { Text(text) } })
    }
}

@Composable
internal expect fun MiuixAppBadge(label: String?, modifier: Modifier)

@Composable
fun AppBadgedBox(
    count: Int,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val label = when {
        count <= 0 -> null
        count > 99 -> "99+"
        else -> count.toString()
    }
    if (settingSkinIsMiuix()) {
        MiuixAppBadgedBox(label, modifier, content)
        return
    }
    BadgedBox(
        badge = { if (label != null) AppBadge(label) },
        modifier = modifier,
        content = content,
    )
}

@Composable
internal expect fun MiuixAppBadgedBox(
    label: String?,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
)
