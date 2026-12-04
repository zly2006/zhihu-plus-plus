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

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.ui.components.rememberNavEntryOnTop
import com.github.zly2006.zhihu.ui.platform.rememberSystemUrlOpener

@Composable
actual fun rememberArticleTtsState(): TtsState = rememberContinuousArticleTtsState()

@Composable
actual fun rememberArticleSpeechToggler(): (String, String) -> Unit = rememberContinuousArticleSpeechToggler()

@Composable
actual fun rememberArticleBrowserOpener(): (Article) -> Unit {
    val openSystemUrl = rememberSystemUrlOpener()
    return { article -> openSystemUrl(articleWebUrl(article)) }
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
): Unit = error("$platformName 暂不支持文章 WebView 渲染")

actual fun Modifier.articleMarkdownSelectionWorkaround(): Modifier = this

@Composable
actual fun ZhihuHtmlWebViewContent(html: String): Unit = error("$platformName 暂不支持 HTML WebView 渲染")

actual val isLegacyWebViewSupported: Boolean = false

@Composable
actual fun QuestionDetailWebViewContent(questionId: Long, html: String): Unit =
    error("$platformName 暂不支持问题详情 WebView 渲染")

actual fun Modifier.questionSelectionWorkaround(): Modifier = this

/** 宿主窗口拥有 chrome，不通过全局可变回调控制另一窗口。 */
val LocalNativeReadingImmersiveMode = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
actual fun ArticleImmersiveModeEffect(immersive: Boolean) {
    val update = LocalNativeReadingImmersiveMode.current
    val onTop = rememberNavEntryOnTop()
    DisposableEffect(update, immersive, onTop) {
        if (onTop) update(immersive)
        onDispose { if (onTop) update(false) }
    }
}

@Composable
actual fun LeaveImmersiveModeCleanup() {
    val update = LocalNativeReadingImmersiveMode.current
    DisposableEffect(update) {
        update(false)
        onDispose { update(false) }
    }
}
