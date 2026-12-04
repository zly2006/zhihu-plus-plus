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

@file:OptIn(ExperimentalWasmJsInterop::class)

package com.github.zly2006.zhihu.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.PopupProperties
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.nlp.KeywordAnalyzerCore
import com.github.zly2006.zhihu.nlp.KeywordWithWeight
import com.github.zly2006.zhihu.nlp.OfflineKeywordEngine
import com.github.zly2006.zhihu.nlp.offlineKeywordEngine
import com.github.zly2006.zhihu.nlp.offlineKeywordWeightExtractor
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import kotlinx.browser.window
import org.w3c.dom.events.Event

internal actual val hrmSelectionToolbarPopupProperties = PopupProperties(focusable = true)

@Composable
actual fun platformPrefersRefreshButton(): Boolean = browserPrefersRefreshButton(
    window.navigator.userAgent,
    mobileHint(),
    maxTouchPoints(),
    fine = browserPointerMatches("(any-pointer: fine)"),
    coarse = browserPointerMatches("(any-pointer: coarse)"),
)

@Composable
internal actual fun platformAllowsListFloatingControls(tabletSized: Boolean): Boolean {
    val mobile = browserUsesMobileUserAgent()
    return browserAllowsListFloatingControls(mobile, !mobile && browserPointerMatches("(any-pointer: fine)"), tabletSized)
}

@Composable
private fun browserPointerMatches(query: String): Boolean {
    val media = remember(query) { window.matchMedia(query) }
    var matches by remember(media) { mutableStateOf(media.matches) }
    DisposableEffect(media) {
        val update: (Event) -> Unit = { matches = media.matches }
        media.addEventListener("change", update)
        onDispose { media.removeEventListener("change", update) }
    }
    return matches
}

/** Android 也报告 Linux，桌面模式的 iPad 报告 Macintosh。连接鼠标不改变移动设备身份。 */
fun browserUsesMobileUserAgent(): Boolean = isMobileBrowserUa(window.navigator.userAgent, mobileHint(), maxTouchPoints())

private fun mobileHint(): Boolean = js("navigator.userAgentData?.mobile === true")

private fun maxTouchPoints(): Int = js("navigator.maxTouchPoints || 0")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal actual fun MacosModalBottomSheetDialog(
    onDismissRequest: () -> Unit,
    properties: ModalBottomSheetProperties,
    content: @Composable () -> Unit,
) = content()

/** 跨域页面不能提供可靠的内嵌地址和历史；由共享网页页提供新标签入口。 */
@Composable
internal actual fun rememberWebPageBrowser(initialUrl: String): WebPageBrowser? = null

actual val feedKeywordExtractionAvailable: Boolean
    get() = offlineKeywordEngine != OfflineKeywordEngine.UNAVAILABLE

actual suspend fun extractFeedKeywords(title: String, excerpt: String?): List<KeywordWithWeight> =
    KeywordAnalyzerCore.extractFromFeedWithWeight(
        title = title,
        excerpt = excerpt,
        topN = 10,
        extractor = offlineKeywordWeightExtractor,
    )

@Composable
actual fun rememberShareActionExecutor(): ShareActionExecutor {
    val messages = rememberUserMessageSink()
    return remember(messages) {
        object : ShareActionExecutor {
            override fun invoke(action: ShareAction, content: NavDestination, shareText: String) {
                shareInBrowser(action == ShareAction.CopyLink, shareText) { result ->
                    val message = when (result) {
                        "copied" -> if (action == ShareAction.CopyLink) WidgetsStrings.linkCopied else WidgetsStrings.shareTextCopied
                        "copy-failed" -> DomainStrings.clipboardDenied
                        "share-failed" -> WidgetsStrings.systemShareFailed
                        else -> null
                    }
                    message?.let(messages::showShortMessage)
                }
            }
        }
    }
}

private fun shareInBrowser(copy: Boolean, text: String, done: (String) -> Unit): Unit = js(
    """{
        (async () => {
            const sharing = !copy && typeof navigator.share === 'function';
            try {
                if (sharing) {
                    await navigator.share({text});
                    done('shared');
                } else {
                    await navigator.clipboard.writeText(text);
                    done('copied');
                }
            } catch (error) {
                done(error?.name === 'AbortError' ? 'cancelled' : sharing ? 'share-failed' : 'copy-failed');
            }
        })();
    }""",
)
