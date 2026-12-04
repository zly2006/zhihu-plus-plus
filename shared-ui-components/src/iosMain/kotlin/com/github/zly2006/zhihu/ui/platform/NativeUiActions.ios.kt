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
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.UIKit.UIApplication

@Composable
@OptIn(ExperimentalForeignApi::class)
actual fun rememberExternalUrlOpener(): ExternalUrlOpener {
    val messages = rememberUserMessageSink()
    return remember(messages) {
        object : ExternalUrlOpener {
            override fun invoke(url: String) {
                NSOperationQueue.mainQueue.addOperationWithBlock {
                    val target = NSURL.URLWithString(url)
                    if (target == null || target.scheme.isNullOrBlank()) {
                        messages.showShortMessage(DomainStrings.invalidLink)
                    } else {
                        UIApplication.sharedApplication.openURL(target, options = emptyMap<Any?, Any>()) { opened ->
                            if (!opened) messages.showShortMessage(DomainStrings.systemOpenLinkFailed)
                        }
                    }
                }
            }
        }
    }
}
