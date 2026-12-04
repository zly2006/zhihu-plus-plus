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

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.github.zly2006.zhihu.ui.WebZhihuMain
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.suspendCancellableCoroutine
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.LocalResourceReader
import org.jetbrains.compose.resources.MissingResourceException
import org.jetbrains.compose.resources.ResourceReader
import org.jetbrains.compose.resources.configureWebResources
import org.w3c.dom.events.Event
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(ExperimentalComposeUiApi::class, ExperimentalResourceApi::class)
fun main() {
    if (!webAppMayStart()) return
    val resourceBase = webAppResourceBase()
    val resources = WebAppResourceReader(resourceBase)
    configureWebResources { resourcePathMapping(resources::getUri) }
    ComposeViewport(checkNotNull(document.getElementById("app"))) {
        // Include the startup splash: no composition may fall back to Compose's origin-shared persistent cache.
        CompositionLocalProvider(LocalResourceReader provides resources) {
            WebZhihuMain(stopResources = resources::closeAndJoin)
            LaunchedEffect(Unit) {
                window.dispatchEvent(Event("zhihu-app-ready"))
            }
        }
    }
}

/** 资源持久化只由应用 SW 管理；公开 reader 扩展避免 Compose 1.13 的跨应用整缓存重置和迟到写入。 */
@OptIn(ExperimentalResourceApi::class)
private class WebAppResourceReader(
    resourceBase: String,
) : ResourceReader {
    private val runtime = createWebResourceReader(resourceBase)

    override fun getUri(path: String): String = runtime.uri(path)

    override suspend fun read(path: String): ByteArray = readRange(path, 0, 0, false)

    override suspend fun readPart(path: String, offset: Long, size: Long): ByteArray =
        readRange(path, offset.toInt(), (offset + size).toInt(), true)

    // Match the platform reader's Blob.slice(offset.toInt(), (offset + size).toInt()) range semantics.
    private suspend fun readRange(path: String, start: Int, end: Int, partial: Boolean): ByteArray = suspendCancellableCoroutine { continuation ->
        val request = runtime.read(path, start, end, partial) { bytes ->
            if (continuation.isActive) {
                if (bytes == null) {
                    continuation.resumeWithException(MissingResourceException(path))
                } else {
                    continuation.resume(ByteArray(bytes.length) { webResourceByte(bytes, it).toByte() })
                }
            }
        }
        continuation.invokeOnCancellation { request.abort() }
    }

    suspend fun closeAndJoin() = suspendCancellableCoroutine<Unit> { continuation ->
        runtime.closeAndJoin { if (continuation.isActive) continuation.resume(Unit) }
    }
}

private external interface WebResourceBytes : JsAny {
    val length: Int
}

private external interface WebResourceRequest : JsAny {
    fun abort()
}

private external interface WebResourceReader : JsAny {
    fun uri(path: String): String

    fun read(path: String, start: Int, end: Int, partial: Boolean, done: (WebResourceBytes?) -> Unit): WebResourceRequest

    fun closeAndJoin(done: () -> Unit)
}

@JsFun("(bytes, index) => bytes[index]")
private external fun webResourceByte(bytes: WebResourceBytes, index: Int): Int

@JsFun(
    """(resourceBase) => {
        const base = new URL(resourceBase);
        const debug = globalThis.zhihuAppCache?.snapshot().mode === 'debug';
        const pending = new Map();
        let closed = false;
        const allowed = () => !closed && globalThis.zhihuAppDeletion?.canWrite() === true;
        const uri = path => {
            const url = new URL(path, base);
            if (url.origin !== location.origin || url.origin !== base.origin || url.username || url.password) throw new Error('Invalid resource origin');
            return url.href;
        };
        return {
            uri,
            read(path, start, end, partial, done) {
                const controller = new AbortController();
                const task = (async () => {
                    try {
                        if (!allowed()) throw new Error('App disabled');
                        const response = await fetch(uri(path), {signal: controller.signal, credentials: 'same-origin', cache: debug ? 'no-store' : 'default'});
                        if (!response.ok) throw new Error('Resource unavailable');
                        const blob = await response.blob();
                        const bytes = new Uint8Array(await (partial ? blob.slice(start, end) : blob).arrayBuffer());
                        if (controller.signal.aborted || !allowed()) throw new Error('App disabled');
                        done(bytes);
                    } catch { done(null); }
                })();
                pending.set(controller, task);
                task.finally(() => pending.delete(controller));
                return {abort: () => controller.abort()};
            },
            closeAndJoin(done) {
                closed = true;
                for (const controller of pending.keys()) controller.abort();
                Promise.allSettled([...pending.values()]).then(done);
            }
        };
    }""",
)
private external fun createWebResourceReader(resourceBase: String): WebResourceReader

@JsFun("() => { const gate = globalThis.zhihuAppDeletion; if (gate?.canWrite()) return true; gate?.attachHost(() => Promise.resolve()); return false; }")
private external fun webAppMayStart(): Boolean

@JsFun("() => window.zhihuAppResourceBase || new URL('./', location.href).href")
private external fun webAppResourceBase(): String
