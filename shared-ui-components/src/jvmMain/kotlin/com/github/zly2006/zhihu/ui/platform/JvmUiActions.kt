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

package com.github.zly2006.zhihu.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.platform.ExternalUrlOpener
import com.github.zly2006.zhihu.platform.PlainTextClipboard
import com.github.zly2006.zhihu.platform.SystemUrlOpener
import com.github.zly2006.zhihu.platform.ZhihuWebUrlOpener
import com.github.zly2006.zhihu.runtime.platform.copyDesktopPlainText
import com.github.zly2006.zhihu.runtime.platform.openDesktopExternalUrl
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink

@Composable
actual fun rememberExternalUrlOpener(): ExternalUrlOpener = remember {
    object : ExternalUrlOpener {
        override fun invoke(url: String) {
            openDesktopExternalUrl(url)
        }
    }
}

@Composable
actual fun rememberSystemUrlOpener(): SystemUrlOpener {
    val messages = rememberUserMessageSink()
    return remember(messages) {
        object : SystemUrlOpener {
            override fun invoke(url: String) {
                if (!openDesktopExternalUrl(url)) messages.showShortMessage(DomainStrings.systemBrowserOpenFailed)
            }
        }
    }
}

@Composable
actual fun rememberZhihuWebUrlOpener(): ZhihuWebUrlOpener = remember {
    object : ZhihuWebUrlOpener {
        override fun invoke(url: String) {
            openDesktopExternalUrl(url)
        }
    }
}

@Composable
actual fun rememberPlainTextClipboard(): PlainTextClipboard {
    val messages = rememberUserMessageSink()
    return remember(messages) {
        object : PlainTextClipboard {
            override fun invoke(
                label: String,
                text: String,
                onCopied: () -> Unit,
            ) {
                runCatching { copyDesktopPlainText(text) }
                    .onSuccess { onCopied() }
                    .onFailure { messages.showLongMessage(DomainStrings.clipboardDenied) }
            }
        }
    }
}
