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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GetApp
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.util.ARTICLE_EXPORT_IMAGE_WIDTH_KEY
import com.github.zly2006.zhihu.util.ArticleExportImageWidth
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportDialogComponent(
    showDialog: Boolean,
    isHtmlExportSupported: Boolean,
    isImageExportSupported: Boolean,
    isPdfExportSupported: Boolean,
    onDismiss: () -> Unit,
    onExportPdf: suspend (includeAppAttribution: Boolean, onComplete: (Boolean) -> Unit) -> Unit,
    onExportHtml: suspend (includeAppAttribution: Boolean, onComplete: (Boolean) -> Unit) -> Unit,
    onExportImage: suspend (
        includeAppAttribution: Boolean,
        width: ArticleExportImageWidth,
        onComplete: (Boolean) -> Unit,
    ) -> Unit,
    onExportMarkdown: suspend () -> Boolean,
    onExportImageWithComments: suspend (
        commentCount: Int,
        includeAppAttribution: Boolean,
        width: ArticleExportImageWidth,
        onComplete: (Boolean) -> Unit,
    ) -> Unit,
) {
    if (showDialog) {
        val coroutineScope = rememberCoroutineScope()
        val settings = rememberSettingsStore()
        val commentCount = rememberSliderState(value = 3f, steps = 9, trackRange = 0f..10f)
        var isExporting by remember { mutableStateOf(false) }
        var includeAppAttribution by remember { mutableStateOf(true) }
        var imageWidth by remember(settings) {
            mutableStateOf(ArticleExportImageWidth.fromSetting(settings.getStringOrNull(ARTICLE_EXPORT_IMAGE_WIDTH_KEY)))
        }

        AppAlertDialog(
            onDismissRequest = { if (!isExporting) onDismiss() },
            title = { Text(ContentStrings.exportArticle) },
            confirmButton = {
                AppTextButton(text = ContentStrings.cancel, onClick = onDismiss, enabled = !isExporting)
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        onClick = {
                            if (!isExporting) {
                                isExporting = true
                                coroutineScope.launch {
                                    try {
                                        onExportPdf(includeAppAttribution) { success -> if (success) onDismiss() }
                                    } finally {
                                        isExporting = false
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        enabled = isPdfExportSupported && !isExporting,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(
                                Icons.Filled.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(
                                    text = ContentStrings.exportPdf,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = ContentStrings.exportPdfHelp,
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
                                    try {
                                        onExportHtml(includeAppAttribution) { success ->
                                            if (success) {
                                                onDismiss()
                                            }
                                        }
                                    } finally {
                                        isExporting = false
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        enabled = isHtmlExportSupported && !isExporting,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(
                                Icons.Filled.GetApp,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(
                                    text = ContentStrings.exportHtml,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = ContentStrings.exportOfflineImagesHelp,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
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
                                    try {
                                        onExportImage(includeAppAttribution, imageWidth) { success ->
                                            if (success) {
                                                onDismiss()
                                            }
                                        }
                                    } finally {
                                        isExporting = false
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        enabled = isImageExportSupported && !isExporting,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(
                                Icons.Filled.Image,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(
                                text = ContentStrings.exportImage,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        onClick = {
                            if (!isExporting) {
                                isExporting = true
                                // 浏览器剪贴板写入必须从本次点击直接发起，之后再等待异步结果。
                                coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    try {
                                        if (onExportMarkdown()) onDismiss()
                                    } finally {
                                        isExporting = false
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        enabled = !isExporting,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(
                                Icons.Filled.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(
                                text = ContentStrings.copyMarkdown,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = ContentStrings.exportWithComments,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = ContentStrings.exportCommentCount(commentCount.value.roundToInt()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        AppSlider(
                            state = commentCount,
                            onValueChange = { commentCount.value = it.roundToInt().toFloat() },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isExporting,
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        onClick = {
                            if (!isExporting) {
                                isExporting = true
                                coroutineScope.launch {
                                    try {
                                        onExportImageWithComments(commentCount.value.roundToInt(), includeAppAttribution, imageWidth) { success ->
                                            if (success) {
                                                onDismiss()
                                            }
                                        }
                                    } finally {
                                        isExporting = false
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        enabled = isImageExportSupported && !isExporting,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(
                                Icons.Filled.GetApp,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(
                                text = ContentStrings.exportImageWithComments,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    /** 两种图片导出共用；只改变每行字数，其余排版不变。 */
                    Text(
                        text = ContentStrings.exportImageWidth,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    )
                    AppSegmentedControl(
                        options = listOf(
                            ContentStrings.exportImageWidthNarrow,
                            ContentStrings.exportImageWidthStandard,
                            ContentStrings.exportImageWidthWide,
                        ),
                        selectedIndex = imageWidth.ordinal,
                        onSelect = { index ->
                            imageWidth = ArticleExportImageWidth.entries[index]
                            settings.putString(ARTICLE_EXPORT_IMAGE_WIDTH_KEY, imageWidth.name)
                        },
                        enabled = isImageExportSupported && !isExporting,
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().toggleable(
                            value = includeAppAttribution,
                            enabled = (isHtmlExportSupported || isImageExportSupported || isPdfExportSupported) && !isExporting,
                            role = Role.Checkbox,
                            onValueChange = { includeAppAttribution = it },
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppCheckbox(
                            checked = includeAppAttribution,
                            onCheckedChange = null,
                            modifier = Modifier.clearAndSetSemantics { },
                            enabled = (isHtmlExportSupported || isImageExportSupported || isPdfExportSupported) && !isExporting,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = ContentStrings.exportProjectFooter,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (isExporting) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            AppSpinner(size = 16.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = ContentStrings.exporting,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
        )
    }
}
