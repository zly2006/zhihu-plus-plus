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

package com.github.zly2006.zhihu.export

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.LocalNativeFileDelivery
import com.github.zly2006.zhihu.runtime.platform.NativeFileDelivery
import com.github.zly2006.zhihu.runtime.platform.requireNativeFileDelivery
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.ArticleExportImageWidth
import com.github.zly2006.zhihu.viewmodel.ArticleExportContentEnvironment
import com.github.zly2006.zhihu.viewmodel.ArticleExportPermission
import com.github.zly2006.zhihu.viewmodel.ArticleExportResult

@Composable
actual fun rememberArticleExportEnvironment(): ArticleExportContentEnvironment {
    val owner = rememberZhihuAccountStore().client
    val delivery = LocalNativeFileDelivery.current
    return remember(owner, delivery) { NativeArticleExportEnvironment(owner, delivery) }
}

private class NativeArticleExportEnvironment(
    override val accountClient: ZhihuAccountClient,
    private val fileDelivery: NativeFileDelivery?,
) : ArticleExportContentEnvironment {
    override suspend fun handleFetchFailure(tag: String?, error: Exception) {
        AppLog.e(tag ?: "ArticleExport", "Failed to fetch export content", error)
    }

    override suspend fun ensureImageExportPermission(): ArticleExportPermission =
        requireNativeFileDelivery(fileDelivery).ensureImagePermission()

    override suspend fun exportPdf(content: DataHolder.Content, includeAppAttribution: Boolean): ArticleExportResult =
        exportNativeArticlePdf(content, includeAppAttribution, httpClient(), requireNativeFileDelivery(fileDelivery))

    override suspend fun exportHtml(content: DataHolder.Content, includeAppAttribution: Boolean): ArticleExportResult =
        exportNativeArticleHtml(content, includeAppAttribution, httpClient(), requireNativeFileDelivery(fileDelivery))

    override suspend fun exportImage(
        content: DataHolder.Content,
        includeAppAttribution: Boolean,
        extraSectionsHtml: String,
        includeComments: Boolean,
        width: ArticleExportImageWidth,
    ): ArticleExportResult = exportNativeArticleImage(
        content,
        includeAppAttribution,
        extraSectionsHtml,
        includeComments,
        width,
        httpClient(),
        requireNativeFileDelivery(fileDelivery),
    )
}
