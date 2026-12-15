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

package com.github.zly2006.zhihu.navigation

import java.security.MessageDigest

object AndroidArticleNavigationHandoff {
    var clipboardDestination: NavDestination? = null
        private set

    fun markClipboardDestination(destination: NavDestination) {
        clipboardDestination = destination
    }

    // 分享面板也能把原文复制回来。只保留比对所需的摘要，避免在进程里长期持有私信、文章或诊断正文。
    private var ownClipboard: ClipboardFingerprint? = null

    fun markOwnClipboardText(text: String) {
        ownClipboard = ClipboardFingerprint(text)
    }

    fun isOwnClipboardText(text: String): Boolean = ownClipboard?.matches(text) == true

    private class ClipboardFingerprint(
        text: String,
    ) {
        private val length = text.length
        private val hash = digest(text)

        fun matches(text: String): Boolean = text.length == length && hash.contentEquals(digest(text))

        private fun digest(text: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray())
    }
}
