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

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.github.zly2006.zhihu.util.ProvideContentColorTextStyle

/** 隐藏项缩小时连同前置间距收缩，避免折叠后留空。 */
@Composable
fun SettingItemGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    settingKey: String? = null,
    highlightedKey: String = "",
    onPositioned: ((rootY: Int) -> Unit)? = null,
    bringIntoViewRequester: BringIntoViewRequester? = null,
    content: @Composable () -> Unit,
) {
    if (settingSkinIsMiuix()) {
        MiuixSettingsRenderer.group(
            modifier = modifier.highlightSetting(
                settingKey = settingKey,
                highlightedKey = highlightedKey,
                onPositioned = onPositioned,
                bringIntoViewRequester = bringIntoViewRequester,
            ),
            title = title,
            header = header,
            footer = footer,
            content = content,
        )
        return
    }
    Column(
        Modifier
            .highlightSetting(
                settingKey = settingKey,
                highlightedKey = highlightedKey,
                onPositioned = onPositioned,
                bringIntoViewRequester = bringIntoViewRequester,
            ).padding(horizontal = AppDimens.SettingGroupHeaderHorizontalPadding)
            .padding(bottom = AppDimens.SettingGroupHeaderHorizontalPadding)
            .then(modifier),
    ) {
        title?.let {
            Text(
                text = title,
                modifier = Modifier
                    .padding(
                        start = AppDimens.SettingRowHorizontalPadding,
                        top = AppDimens.ElevationNone,
                        end = AppDimens.SettingRowHorizontalPadding,
                        bottom = AppDimens.SectionLabelBottomPadding,
                    ).semantics { heading() },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        header?.let { it() }

        Layout(
            content = content,
            modifier = Modifier.clip(MaterialTheme.shapes.large),
        ) { measurables, constraints ->
            val sortableHeight = measurables
                .filter { it.layoutId == SortableCheckRowLayoutId }
                .maxOfOrNull { it.minIntrinsicHeight(constraints.maxWidth) }
                ?.coerceIn(constraints.minHeight, constraints.maxHeight)
            val placeables = measurables.map { measurable ->
                measurable.measure(
                    if (sortableHeight != null && measurable.layoutId == SortableCheckRowLayoutId) {
                        constraints.copy(minHeight = sortableHeight)
                    } else {
                        constraints
                    },
                )
            }
            val spacing = ListItemDefaults.SegmentedGap.roundToPx()
            val baseItemHeight = AppDimens.TouchTarget.toPx()

            var yPosition = 0
            val positions = IntArray(placeables.size)
            var hasVisibleBefore = false

            for (i in placeables.indices) {
                val placeable = placeables[i]
                val scale = (placeable.height / baseItemHeight).coerceIn(0f, 1f)

                // 非首个可见元素前按比例补间距；元素缩小时，它前面的间距也同步收缩。
                if (hasVisibleBefore && scale > 0f) {
                    yPosition += (spacing * scale).toInt()
                }

                positions[i] = yPosition
                yPosition += placeable.height

                if (scale > 0f) {
                    hasVisibleBefore = true
                }
            }

            layout(constraints.maxWidth, yPosition) {
                for (i in placeables.indices) {
                    placeables[i].placeRelative(0, positions[i])
                }
            }
        }

        footer?.let {
            Column(
                modifier = Modifier.padding(
                    start = AppDimens.SettingGroupFooterPadding,
                    top = AppDimens.Space16,
                    end = AppDimens.SettingGroupFooterPadding,
                    bottom = AppDimens.SettingGroupFooterPadding,
                ),
            ) {
                ProvideContentColorTextStyle(
                    textStyle = MaterialTheme.typography.bodyMedium,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    it()
                }
            }
        }
    }
}

/** 仅限制内容宽度，外部滚动与翻页仍使用整屏视口。 */
@Composable
fun SettingsContent(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = AppDimens.SettingsContentMaxWidth)
                .fillMaxWidth(),
            content = content,
        )
    }
}
