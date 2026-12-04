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
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.LocalNativeFileDelivery
import com.github.zly2006.zhihu.runtime.platform.NativeFileDelivery
import com.github.zly2006.zhihu.runtime.platform.requireNativeFileDelivery
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.viewmodel.CollectionExportEnvironment
import com.github.zly2006.zhihu.viewmodel.CollectionHtmlExportProgress
import com.github.zly2006.zhihu.viewmodel.CollectionHtmlExportResult
import com.github.zly2006.zhihu.viewmodel.CollectionItem

@Composable
actual fun rememberCollectionExportEnvironment(): CollectionExportEnvironment {
    val owner = rememberZhihuAccountStore().client
    val delivery = LocalNativeFileDelivery.current
    return remember(owner, delivery) { NativeCollectionExportEnvironment(owner, delivery) }
}

private class NativeCollectionExportEnvironment(
    override val accountClient: ZhihuAccountClient,
    private val fileDelivery: NativeFileDelivery?,
) : CollectionExportEnvironment {
    override suspend fun handleFetchFailure(tag: String?, error: Exception) {
        AppLog.e(tag ?: "CollectionExport", "Failed to fetch export content", error)
    }

    override suspend fun exportCollectionItemsToHtmlZip(
        collectionTitle: String,
        items: List<CollectionItem>,
        includeImages: Boolean,
        onProgress: suspend (CollectionHtmlExportProgress) -> Unit,
    ): CollectionHtmlExportResult = exportNativeCollection(
        this,
        collectionTitle,
        items,
        includeImages,
        onProgress,
        requireNativeFileDelivery(fileDelivery),
    )

    override suspend fun handleCollectionExportFailure(error: Exception) {
        AppLog.e("CollectionContentViewModel", "Failed to export collection HTML zip", error)
    }
}
