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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun VotersSheet(
    show: Boolean,
    title: String,
    voters: List<DataHolder.Author>,
    isLoading: Boolean,
    errorMessage: String?,
    canLoadMore: Boolean,
    onDismissRequest: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onNavigate: (Person) -> Unit,
) {
    if (!show) return
    MyModalBottomSheet(onDismissRequest = onDismissRequest) {
        val isLiquidGlass = LocalUiStyle.current == UiStyle.LiquidGlass
        val glassTokens = liquidGlassSemanticTokens()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (isLiquidGlass) 0.dp else 4.dp),
            ) {
                itemsIndexed(
                    items = voters,
                    key = { _, it -> it.id },
                ) { index, voter ->
                    if (isLiquidGlass) {
                        val isFirst = index == 0
                        val isLast = index == voters.lastIndex
                        val rowShape = RoundedCornerShape(
                            topStart = if (isFirst) 22.dp else 0.dp,
                            topEnd = if (isFirst) 22.dp else 0.dp,
                            bottomStart = if (isLast) 22.dp else 0.dp,
                            bottomEnd = if (isLast) 22.dp else 0.dp,
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = rowShape,
                            color = glassTokens.contentSurface,
                        ) {
                            Column {
                                VoterRow(
                                    voter = voter,
                                    onClick = {
                                        onNavigate(
                                            Person(
                                                id = voter.id,
                                                urlToken = voter.urlToken,
                                                name = voter.name,
                                            ),
                                        )
                                    },
                                )
                                if (!isLast) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                                        thickness = 0.5.dp,
                                        color = glassTokens.separator,
                                    )
                                }
                            }
                        }
                    } else {
                        VoterRow(
                            voter = voter,
                            onClick = {
                                onNavigate(
                                    Person(
                                        id = voter.id,
                                        urlToken = voter.urlToken,
                                        name = voter.name,
                                    ),
                                )
                            },
                        )
                    }
                }
                if (errorMessage != null) {
                    item("error") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "加载失败：$errorMessage",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            AppTextButton(onClick = onRetry) {
                                Text("重试")
                            }
                        }
                    }
                } else if (voters.isEmpty() && isLoading) {
                    item("initial_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            AppCircularProgressIndicator()
                        }
                    }
                } else if (voters.isEmpty()) {
                    item("empty") {
                        Text(
                            text = "暂无可查看的赞同者",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                } else if (canLoadMore || isLoading) {
                    item("load_more") {
                        AppTextButton(
                            onClick = onLoadMore,
                            enabled = !isLoading,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (isLoading) {
                                AppCircularProgressIndicator(modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(if (isLoading) "加载中" else "加载更多")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoterRow(
    voter: DataHolder.Author,
    onClick: () -> Unit,
) {
    val supportingContent: (@Composable () -> Unit)? = voter.headline.takeIf { it.isNotBlank() }?.let { headline ->
        {
            Text(
                text = headline,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        colors = ListItemDefaults.colors(
            containerColor = if (LocalUiStyle.current == UiStyle.Material3) {
                ListItemDefaults.containerColor
            } else {
                Color.Transparent
            },
        ),
        leadingContent = {
            AsyncImage(
                model = voter.avatarUrl,
                contentDescription = "${voter.name}的头像",
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
        },
        headlineContent = {
            Text(
                text = voter.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = supportingContent,
    )
}
