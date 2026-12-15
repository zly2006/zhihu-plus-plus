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

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.isWebPageUrl
import com.github.zly2006.zhihu.platform.ExternalUrlOpener
import com.github.zly2006.zhihu.platform.PlainTextClipboard
import com.github.zly2006.zhihu.platform.SystemUrlOpener
import com.github.zly2006.zhihu.platform.ZhihuWebUrlOpener
import com.github.zly2006.zhihu.runtime.platform.androidUserMessageSink
import com.github.zly2006.zhihu.runtime.platform.copyAndroidPlainText
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink

private const val WEBVIEW_ACTIVITY_CLASS = "com.github.zly2006.zhihu.WebviewActivity"
const val ACTION_OPEN_ZHIHU_ACCOUNT_WEB = "com.github.zly2006.zhihu.OPEN_ACCOUNT_WEB"

fun openInSystemBrowser(context: Context, url: String) {
    if (!isWebPageUrl(url)) {
        androidUserMessageSink(context).showShortMessage(DomainStrings.invalidWebAddress)
        return
    }
    val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
        // 按无主机约束的网页协议选择浏览器；实际交付原网址，避免知乎 App Link 再次进入本应用。
        selector = Intent(Intent.ACTION_VIEW, "https:".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        androidUserMessageSink(context).showShortMessage(DomainStrings.noSystemBrowser)
    } catch (_: SecurityException) {
        androidUserMessageSink(context).showShortMessage(DomainStrings.systemBrowserDenied)
    }
}

@Composable
actual fun rememberExternalUrlOpener(): ExternalUrlOpener {
    val context = LocalContext.current
    return remember(context) {
        object : ExternalUrlOpener {
            override fun invoke(url: String) {
                val intent = Intent(Intent.ACTION_VIEW, url.toUri())
                if (isWebPageUrl(url)) intent.setClassName(context, WEBVIEW_ACTIVITY_CLASS)
                if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    androidUserMessageSink(context).showShortMessage(DomainStrings.systemOpenLinkFailed)
                }
            }
        }
    }
}

@Composable
actual fun rememberSystemUrlOpener(): SystemUrlOpener {
    val context = LocalContext.current
    return remember(context) {
        object : SystemUrlOpener {
            override fun invoke(url: String) = openInSystemBrowser(context, url)
        }
    }
}

@Composable
actual fun rememberZhihuWebUrlOpener(): ZhihuWebUrlOpener {
    val context = LocalContext.current
    return remember(context) {
        object : ZhihuWebUrlOpener {
            override fun invoke(url: String) = context.startActivity(Intent(ACTION_OPEN_ZHIHU_ACCOUNT_WEB, url.toUri()).setClassName(context, WEBVIEW_ACTIVITY_CLASS))
        }
    }
}

@Composable
actual fun rememberPlainTextClipboard(): PlainTextClipboard {
    val context = LocalContext.current
    val messages = rememberUserMessageSink()
    return remember(context, messages) {
        object : PlainTextClipboard {
            override fun invoke(
                label: String,
                text: String,
                onCopied: () -> Unit,
            ) {
                if (copyAndroidPlainText(context, label, text)) onCopied() else messages.showLongMessage(DomainStrings.clipboardDenied)
            }
        }
    }
}
