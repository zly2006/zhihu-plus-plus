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

import android.app.Activity
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.article.prepareContentDocument
import com.github.zly2006.zhihu.ui.components.WebviewComp
import com.github.zly2006.zhihu.ui.platform.filterUnsupportedProcessTextActions
import com.github.zly2006.zhihu.util.OPEN_IN_BROWSER_PLUGIN_VERSION
import com.github.zly2006.zhihu.util.OpenInBrowser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val WEBVIEW_ACTIVITY_CLASS = "com.github.zly2006.zhihu.WebviewActivity"

@Composable
actual fun rememberArticleBrowserOpener(): (Article) -> Unit {
    val account = rememberZhihuAccountStore().client
    val coroutineScope = rememberCoroutineScope()
    val userMessages = rememberUserMessageSink()
    return { article ->
        coroutineScope.launch {
            val sent = try {
                OpenInBrowser.openUrlInBrowser(account, article)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (sent) {
                userMessages.showMessage(ReaderStrings.sentToComputer(OPEN_IN_BROWSER_PLUGIN_VERSION))
            } else {
                userMessages.showShortMessage(ReaderStrings.sendToComputerFailed)
            }
        }
    }
}

@Composable
actual fun ArticleWebViewContent(
    article: Article,
    html: String,
    title: String,
    scrollState: ScrollState,
    rememberedScrollY: Int,
    rememberedScrollYSync: Boolean,
    onRememberedScrollYSyncChange: (Boolean) -> Unit,
    onImageLoadFailed: () -> Unit,
    onDoubleTap: () -> Unit,
) {
    val url = "https://www.zhihu.com/${article.type}/${article.id}"
    val prepared = remember(url, html, title) { prepareContentDocument(html, title) }
    var pageReady by remember(prepared) { mutableStateOf(false) }
    val markSynchronized by rememberUpdatedState(onRememberedScrollYSyncChange)
    LaunchedEffect(prepared) {
        if (prepared.missingImage) onImageLoadFailed()
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val restored by rememberUpdatedState(rememberedScrollYSync)
    val target by rememberUpdatedState(rememberedScrollY)
    LaunchedEffect(prepared, pageReady, scrollState, lifecycle) {
        if (!pageReady) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (restored) return@repeatOnLifecycle
            val position = target
            snapshotFlow { scrollState.maxValue }.first { it != Int.MAX_VALUE && it >= position }
            scrollState.animateScrollTo(position)
            markSynchronized(true)
        }
    }
    WebviewComp(
        onDoubleTap = onDoubleTap,
        scrollState = scrollState,
        onPageFinished = { loadedUrl -> if (loadedUrl == url) pageReady = true },
    ) {
        it.isVerticalScrollBarEnabled = false
        it.contentId = article.id.toString()
        it.loadZhihu(url, prepared.document)
    }
}

actual fun Modifier.articleMarkdownSelectionWorkaround(): Modifier = filterUnsupportedProcessTextActions()

@Composable
actual fun ZhihuHtmlWebViewContent(html: String) {
    val document = remember(html) { Ksoup.parse(html) }
    WebviewComp {
        it.isVerticalScrollBarEnabled = false
        it.loadZhihu("https://www.zhihu.com", document)
    }
}

actual val isLegacyWebViewSupported: Boolean = true

@Composable
actual fun QuestionDetailWebViewContent(
    questionId: Long,
    html: String,
) {
    val document = remember(questionId, html) { Ksoup.parse(html) }
    WebviewComp { it.loadZhihu("https://www.zhihu.com/question/$questionId", document) }
}

actual fun Modifier.questionSelectionWorkaround(): Modifier = filterUnsupportedProcessTextActions()

@Composable
actual fun ArticleImmersiveModeEffect(immersive: Boolean) {
    val context = LocalContext.current
    val window = remember(context) { (context as? Activity)?.window }
    LaunchedEffect(window, immersive) {
        window?.let { w ->
            val ctrl = WindowInsetsControllerCompat(w, w.decorView)
            if (immersive) {
                ctrl.hide(WindowInsetsCompat.Type.statusBars())
                ctrl.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                ctrl.show(WindowInsetsCompat.Type.statusBars())
            }
        }
    }
}

@Composable
actual fun LeaveImmersiveModeCleanup() {
    val context = LocalContext.current
    val window = remember(context) { (context as? Activity)?.window }
    LaunchedEffect(window) {
        window?.let { w ->
            WindowInsetsControllerCompat(w, w.decorView)
                .show(WindowInsetsCompat.Type.statusBars())
        }
    }
}
