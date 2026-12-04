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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.platform.androidSettingsStore
import com.github.zly2006.zhihu.reading.ReadingContentType
import com.github.zly2006.zhihu.reading.ReadingPreferences
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import com.github.zly2006.zhihu.reading.ReadingStartRequest
import com.github.zly2006.zhihu.reading.ReadingTemplateField
import com.github.zly2006.zhihu.reading.loadReadingPlaybackSpeed
import com.github.zly2006.zhihu.reading.rememberReadingPlayerController
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.article.prepareContentDocument
import com.github.zly2006.zhihu.ui.components.WebviewComp
import com.github.zly2006.zhihu.ui.components.setupUpWebviewClient
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.OPEN_IN_BROWSER_PLUGIN_VERSION
import com.github.zly2006.zhihu.util.OpenInBrowser
import com.github.zly2006.zhihu.util.fuckHonorService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WEBVIEW_ACTIVITY_CLASS = "com.github.zly2006.zhihu.WebviewActivity"

@Composable
actual fun rememberArticleTtsState(): TtsState = rememberContinuousArticleTtsState()

@Composable
actual fun rememberArticleSpeechToggler(): (String, String) -> Unit {
    val context = LocalContext.current
    val player = rememberReadingPlayerController()
    val coroutineScope = rememberAccountCoroutineScope()
    val userMessages = rememberUserMessageSink()
    val ttsState = rememberArticleTtsState()
    return { title, content ->
        if (ttsState.isSpeaking) {
            player?.stop()
        } else if (ttsState !in listOf(TtsState.Error, TtsState.Uninitialized, TtsState.Initializing)) {
            coroutineScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val textToRead = articleSpeechText(title, content)
                        withContext(Dispatchers.Main) {
                            if (textToRead.isNotBlank()) {
                                player?.start(
                                    ReadingStartRequest(
                                        queue = listOf(
                                            ReadingQueueItem(
                                                contentType = ReadingContentType.Article,
                                                id = title.hashCode().toLong() and 0xffffffffL,
                                                title = title,
                                                bodyHtml = textToRead,
                                            ),
                                        ),
                                        preferences = ReadingPreferences(
                                            fieldOrder = listOf(ReadingTemplateField.Body),
                                            enabledFields = setOf(ReadingTemplateField.Body),
                                            queueLimit = 1,
                                            transitionText = "",
                                        ),
                                        playbackSpeed = loadReadingPlaybackSpeed(androidSettingsStore(context)),
                                    ),
                                )
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    userMessages.showMessage(ReaderStrings.speechFailed(e.message.orEmpty()))
                }
            }
        }
    }
}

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
    val coroutineScope = rememberCoroutineScope()
    WebviewComp(
        onDoubleTap = onDoubleTap,
        scrollState = scrollState,
    ) {
        it.isVerticalScrollBarEnabled = false
        it.setupUpWebviewClient {
            if (!rememberedScrollYSync) {
                coroutineScope.launch {
                    while (scrollState.maxValue < rememberedScrollY) {
                        delay(100)
                    }
                    AppLog.i("zhihu-scroll", "scroll to $rememberedScrollY, max= ${scrollState.maxValue}, sync on")
                    scrollState.animateScrollTo(rememberedScrollY)
                    onRememberedScrollYSyncChange(true)
                }
            }
        }
        it.contentId = article.id.toString()
        it.loadZhihu(
            "https://www.zhihu.com/${article.type}/${article.id}",
            prepareContentDocument(html, onImageLoadFailed),
            title,
        )
    }
}

actual fun Modifier.articleMarkdownSelectionWorkaround(): Modifier = fuckHonorService()

@Composable
actual fun ZhihuHtmlWebViewContent(html: String) {
    WebviewComp {
        it.isVerticalScrollBarEnabled = false
        it.setupUpWebviewClient()
        it.loadZhihu(
            "https://www.zhihu.com",
            Ksoup.parse(html),
        )
    }
}

actual val isLegacyWebViewSupported: Boolean = true

@Composable
actual fun QuestionDetailWebViewContent(
    questionId: Long,
    html: String,
) {
    WebviewComp {
        it.loadZhihu(
            "https://www.zhihu.com/question/$questionId",
            Ksoup.parse(html),
        )
    }
}

actual fun Modifier.questionSelectionWorkaround(): Modifier = fuckHonorService()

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
