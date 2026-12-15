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
import com.github.zly2006.zhihu.data.navDestination
import com.github.zly2006.zhihu.desktop.desktopZhihuDownloadsDir
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.buildArticleExportFileName
import com.github.zly2006.zhihu.util.buildOfflineArticleExportHtml
import com.github.zly2006.zhihu.viewmodel.CollectionExportEnvironment
import com.github.zly2006.zhihu.viewmodel.CollectionHtmlExportProgress
import com.github.zly2006.zhihu.viewmodel.CollectionHtmlExportResult
import com.github.zly2006.zhihu.viewmodel.CollectionItem
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import com.github.zly2006.zhihu.viewmodel.fetchContentDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
actual fun rememberCollectionExportEnvironment(): CollectionExportEnvironment {
    val owner = rememberZhihuAccountStore().client
    return remember(owner) { DesktopCollectionExportEnvironment(owner) }
}

private class DesktopCollectionExportEnvironment(
    override val accountClient: ZhihuAccountClient,
) : CollectionExportEnvironment {
    override suspend fun handleFetchFailure(tag: String?, error: Exception) {
        AppLog.e(tag ?: "CollectionExport", "Failed to fetch export content", error)
    }

    override suspend fun exportCollectionItemsToHtmlZip(
        collectionTitle: String,
        items: List<CollectionItem>,
        includeImages: Boolean,
        onProgress: suspend (CollectionHtmlExportProgress) -> Unit,
    ): CollectionHtmlExportResult {
        val exportHttpClient = httpClient()
        return withContext(Dispatchers.IO) {
            exportCollectionItemsToZip(
                collectionTitle = collectionTitle,
                items = items,
                outputDir = desktopZhihuDownloadsDir(DomainStrings.exportZipDirectoryFailed),
                displayTitle = { it.content.title },
                resolveItem = { item ->
                    val content = item.resolveDesktopExportContent(this@DesktopCollectionExportEnvironment)
                        ?: return@exportCollectionItemsToZip null
                    ResolvedCollectionHtmlExportItem(
                        htmlFileName = buildArticleExportFileName(content, "html"),
                        htmlContent = buildOfflineArticleExportHtml(
                            loadAssetText = ::readDesktopExportAsset,
                            content = content,
                            includeAppAttribution = true,
                            httpClient = exportHttpClient,
                            includeImages = includeImages,
                            useOriginalOnImageFetchFailure = true,
                        ),
                    )
                },
                onItemFailure = { item, error ->
                    AppLog.e("CollectionContentViewModel", "Failed to export collection item: ${item.content.title}", error)
                },
                onProgress = { progress -> withContext(Dispatchers.Main) { onProgress(progress) } },
            )
        }
    }

    override suspend fun handleCollectionExportFailure(error: Exception) {
        AppLog.e("CollectionContentViewModel", "Failed to export collection HTML zip", error)
    }
}

private suspend fun CollectionItem.resolveDesktopExportContent(
    environment: ZhihuApiEnvironment,
): DataHolder.Content? {
    val destination = content.navDestination as? Article ?: return null
    return environment.fetchContentDetail(destination)
}
