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

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.runtime.storage.filter.getContentFilterDatabase
import com.github.zly2006.zhihu.viewmodel.filter.encodeBlocklistBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal actual fun rememberBlocklistRuleExporter(): suspend () -> String {
    val context = LocalContext.current
    val database = remember(context) { getContentFilterDatabase() }
    return {
        val file = withContext(Dispatchers.IO) {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            val file = File(dir, "zhihupp_blocklist.json")
            file.writeText(
                encodeBlocklistBackup(
                    keywordDao = database.blockedKeywordDao(),
                    userDao = database.blockedUserDao(),
                    questionAuthorDao = database.blockedQuestionAuthorDao(),
                    topicDao = database.blockedTopicDao(),
                ),
            )
            file
        }
        val intent = Intent().apply {
            action = Intent.ACTION_VIEW
            setDataAndType(
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.provider",
                    file,
                ),
                "application/json",
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, ReaderStrings.viewBlocklist))
        ReaderStrings.exportedTo(file.absolutePath)
    }
}
