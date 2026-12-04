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

package com.github.zly2006.zhihu.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.i18n.AppLocale
import com.github.zly2006.zhihu.runtime.platform.WebFileOperation
import com.github.zly2006.zhihu.runtime.platform.WebFileRuntime
import com.github.zly2006.zhihu.runtime.platform.awaitWebFileOperation
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.runtime.platform.webFileRuntime
import com.github.zly2006.zhihu.viewmodel.ArticleExportResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
actual fun rememberImageSaver(accountClient: ZhihuAccountClient): ImageSaver {
    val action = rememberWebImageAction(accountClient, share = false)
    return remember(action) {
        object : ImageSaver {
            override fun invoke(url: String) = action(url)
        }
    }
}

@Composable
actual fun rememberImageSharer(accountClient: ZhihuAccountClient): ImageSharer {
    val action = rememberWebImageAction(accountClient, share = true)
    return remember(action) {
        object : ImageSharer {
            override fun invoke(url: String) = action(url)
        }
    }
}

@Composable
private fun rememberWebImageAction(accountClient: ZhihuAccountClient, share: Boolean): (String) -> Unit {
    val scope = rememberCoroutineScope()
    val messages = rememberUserMessageSink()
    return remember(scope, messages, accountClient, share) {
        { source ->
            scope.launch {
                try {
                    val result = accountClient.withCurrentOwnerOperation {
                        val context = currentCoroutineContext()
                        awaitWebFileOperation { done ->
                            deliverWebImage(webFileRuntime, source, share, AppLocale.languageTag, { context.isActive && accountClient.isCurrent }, done)
                        }
                    }
                    if (result is ArticleExportResult.Completed) messages.showLongMessage(result.completionMessage)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    messages.showLongMessage(error.message.orEmpty())
                }
            }
        }
    }
}

@JsFun(
    """(runtime, source, share, language, isActive, done) => {
        const controller = new AbortController();
        const panel = runtime.panel(language, controller, 'image', isActive);
        (async () => {
            try {
                let blob = await runtime.read(source, 'image', controller.signal);
                if (blob.type === 'image/svg+xml') {
                    const decoded = await runtime.decode(blob, controller.signal);
                    try {
                        if (decoded.image.naturalWidth * decoded.image.naturalHeight > 4000000)
                            throw new Error('image-size');
                        const canvas = document.createElement('canvas');
                        try {
                            canvas.width = decoded.image.naturalWidth;
                            canvas.height = decoded.image.naturalHeight;
                            const context = canvas.getContext('2d');
                            if (!context) throw new Error('canvas');
                            context.drawImage(decoded.image, 0, 0);
                            blob = await runtime.canvasBlob(canvas, controller.signal);
                        } finally { canvas.width = canvas.height = 0; }
                    } finally { decoded.release(); }
                }
                const extensions = {
                    'image/jpeg': 'jpg', 'image/png': 'png', 'image/gif': 'gif', 'image/webp': 'webp',
                    'image/avif': 'avif', 'image/bmp': 'bmp', 'image/heic': 'heic', 'image/heif': 'heif'
                };
                const name = 'zhihu-image-' + Date.now() + '.' + extensions[blob.type];
                if (!isActive()) controller.abort();
                controller.signal.throwIfAborted();
                panel.ready(blob, name, '', share);
                const result = await panel.result;
                done(result.cancelled ? 0 : 1, result.message);
            } catch (error) {
                if (controller.signal.aborted) done(0, '');
                else done(-1, runtime.errorText(error, language));
            } finally { controller.abort(); panel.dispose(); }
        })();
        return {abort: () => controller.abort()};
    }""",
)
private external fun deliverWebImage(runtime: WebFileRuntime, source: String, share: Boolean, language: String, isActive: () -> Boolean, done: (Int, String) -> Unit): WebFileOperation
