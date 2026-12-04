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

@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.Composable
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.runtime.storage.filter.getContentFilterDatabase
import com.github.zly2006.zhihu.viewmodel.filter.encodeBlocklistBackup

@Composable
internal actual fun rememberBlocklistRuleExporter(): suspend () -> String = {
    val db = getContentFilterDatabase()
    val json = encodeBlocklistBackup(db.blockedKeywordDao(), db.blockedUserDao(), db.blockedQuestionAuthorDao(), db.blockedTopicDao())
    downloadBlocklist(json)
    ReaderStrings.blocklistDownloadRequested
}

private fun downloadBlocklist(text: String): Unit = js(
    """{
        const url = URL.createObjectURL(new Blob([text], {type: 'application/json;charset=utf-8'}));
        try {
            const link = document.createElement('a');
            link.href = url;
            link.download = 'zhihupp_blocklist.json';
            link.click();
        } finally {
            setTimeout(() => URL.revokeObjectURL(url), 60000);
        }
    }""",
)
