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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.runtime.platform.LocalNativeFileDelivery
import com.github.zly2006.zhihu.runtime.platform.withNativeExportDirectory
import com.github.zly2006.zhihu.runtime.storage.filter.getContentFilterDatabase
import com.github.zly2006.zhihu.viewmodel.ArticleExportResult
import com.github.zly2006.zhihu.viewmodel.filter.encodeBlocklistBackup
import kotlinx.coroutines.CancellationException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.writeString

@Composable
internal actual fun rememberBlocklistRuleExporter(): suspend () -> String {
    val database = remember { getContentFilterDatabase() }
    val delivery = LocalNativeFileDelivery.current
    return {
        val host = checkNotNull(delivery) { DomainStrings.exportHostUnavailable }
        val text = encodeBlocklistBackup(
            keywordDao = database.blockedKeywordDao(),
            userDao = database.blockedUserDao(),
            questionAuthorDao = database.blockedQuestionAuthorDao(),
            topicDao = database.blockedTopicDao(),
        )
        when (
            val result = withNativeExportDirectory { directory ->
                val output = "$directory/zhihupp_blocklist.json"
                SystemFileSystem.sink(Path(output)).buffered().use { it.writeString(text) }
                host.saveFile(output, image = false)
            }
        ) {
            is ArticleExportResult.Completed -> result.completionMessage
            ArticleExportResult.Cancelled -> throw CancellationException("Blocklist export cancelled")
        }
    }
}
