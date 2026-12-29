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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GetApp
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.github.zly2006.zhihu.theme.LocalLiquidGlassOverlay
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportDialogComponent(
    showDialog: Boolean,
    isHtmlExportSupported: Boolean,
    isImageExportSupported: Boolean,
    onDismiss: () -> Unit,
    onExportHtml: suspend (includeAppAttribution: Boolean, onComplete: (Boolean) -> Unit) -> Unit,
    onExportImage: suspend (includeAppAttribution: Boolean, onComplete: (Boolean) -> Unit) -> Unit,
    onExportMarkdown: () -> Unit,
    onExportImageWithComments: suspend (
        commentCount: Int,
        includeAppAttribution: Boolean,
        onComplete: (Boolean) -> Unit,
    ) -> Unit,
) {
    if (showDialog) {
        val coroutineScope = rememberCoroutineScope()
        var commentCount by remember { mutableIntStateOf(3) }
        var isExporting by remember { mutableStateOf(false) }
        var includeAppAttribution by remember { mutableStateOf(true) }

        Dialog(onDismissRequest = onDismiss) {
            val uiStyle = LocalUiStyle.current
            CompositionLocalProvider(LocalLiquidGlassOverlay provides (uiStyle == UiStyle.LiquidGlass)) {
                val glassTokens = liquidGlassSemanticTokens()
                val isLiquidGlass = uiStyle == UiStyle.LiquidGlass
                val optionShape = RoundedCornerShape(if (isLiquidGlass) 18.dp else 12.dp)
                val enabledOptionColor = if (isLiquidGlass) glassTokens.contentSurface else MaterialTheme.colorScheme.secondaryContainer
                val enabledOptionContentColor = if (isLiquidGlass) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSecondaryContainer
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = when (uiStyle) {
                        UiStyle.LiquidGlass -> RoundedCornerShape(30.dp)
                        UiStyle.Miuix -> RoundedCornerShape(24.dp)
                        UiStyle.Material3 -> RoundedCornerShape(16.dp)
                    },
                    color = when (uiStyle) {
                        UiStyle.LiquidGlass -> glassTokens.modalCanvas
                        UiStyle.Miuix -> MiuixTheme.colorScheme.surfaceContainer
                        UiStyle.Material3 -> CardDefaults.cardColors().containerColor
                    },
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = if (isLiquidGlass) BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "导出文章",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 18.dp),
                        )

                        // 导出 PDF 按钮（暂时禁用，在 Liquid Glass 下保持柔和弱化层级）
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .then(if (isLiquidGlass) Modifier.alpha(0.55f) else Modifier),
                            onClick = {},
                            shape = optionShape,
                            color = when (uiStyle) {
                                UiStyle.LiquidGlass -> glassTokens.segmentedContainer
                                UiStyle.Miuix -> top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.secondaryContainer
                                UiStyle.Material3 -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            enabled = false,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.PictureAsPdf,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Column {
                                    Text(
                                        text = "导出为 PDF",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "暂时禁用，后续切第三方库实现",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            onClick = {
                                if (!isExporting) {
                                    isExporting = true
                                    coroutineScope.launch {
                                        onExportHtml(includeAppAttribution) { success ->
                                            isExporting = false
                                            if (success) {
                                                onDismiss()
                                            }
                                        }
                                    }
                                }
                            },
                            shape = optionShape,
                            color = enabledOptionColor,
                            enabled = isHtmlExportSupported && !isExporting,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.GetApp,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = if (isLiquidGlass) MaterialTheme.colorScheme.primary else enabledOptionContentColor,
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Column {
                                    Text(
                                        text = "导出为 HTML",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = enabledOptionContentColor,
                                    )
                                    Text(
                                        text = "图片会内联为 data URL，便于离线保存",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isLiquidGlass) MaterialTheme.colorScheme.onSurfaceVariant else enabledOptionContentColor,
                                    )
                                }
                            }
                        }

                        // 导出图片按钮
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            onClick = {
                                if (!isExporting) {
                                    isExporting = true
                                    coroutineScope.launch {
                                        onExportImage(includeAppAttribution) { success ->
                                            isExporting = false
                                            if (success) {
                                                onDismiss()
                                            }
                                        }
                                    }
                                }
                            },
                            shape = optionShape,
                            color = enabledOptionColor,
                            enabled = isImageExportSupported && !isExporting,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = if (isLiquidGlass) MaterialTheme.colorScheme.primary else enabledOptionContentColor,
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                    text = "导出为图片",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = enabledOptionContentColor,
                                )
                            }
                        }

                        // 复制 Markdown 按钮
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            onClick = {
                                onExportMarkdown()
                                onDismiss()
                            },
                            shape = optionShape,
                            color = enabledOptionColor,
                            enabled = !isExporting,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = if (isLiquidGlass) MaterialTheme.colorScheme.primary else enabledOptionContentColor,
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                    text = "复制 Markdown",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = enabledOptionContentColor,
                                )
                            }
                        }

                        // 带评论导出图片部分
                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "带评论导出",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )

                        // 评论数量滑块
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "包含评论数量: $commentCount 条",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            AppSlider(
                                value = commentCount.toFloat(),
                                onValueChange = { commentCount = it.roundToInt() },
                                valueRange = 0f..10f,
                                steps = 9,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        // 带评论导出图片按钮
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            onClick = {
                                if (!isExporting) {
                                    isExporting = true
                                    coroutineScope.launch {
                                        onExportImageWithComments(commentCount, includeAppAttribution) { success ->
                                            isExporting = false
                                            if (success) {
                                                onDismiss()
                                            }
                                        }
                                    }
                                }
                            },
                            shape = optionShape,
                            color = if (isLiquidGlass) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                            enabled = isImageExportSupported && !isExporting,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.GetApp,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = if (isLiquidGlass) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                    text = "导出图片（含评论）",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isLiquidGlass) FontWeight.Medium else FontWeight.Normal,
                                    color = if (isLiquidGlass) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppCheckbox(
                                checked = includeAppAttribution,
                                onCheckedChange = { includeAppAttribution = it },
                                enabled = (isHtmlExportSupported || isImageExportSupported) && !isExporting,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "在导出底部加入知乎++开源项目说明",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        // 加载状态指示器
                        if (isExporting) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                AppCircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "导出中...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        // 取消按钮
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            AppTextButton(
                                onClick = onDismiss,
                                enabled = !isExporting,
                            ) {
                                Text("取消")
                            }
                        }
                    }
                }
            }
        }
    }
}
