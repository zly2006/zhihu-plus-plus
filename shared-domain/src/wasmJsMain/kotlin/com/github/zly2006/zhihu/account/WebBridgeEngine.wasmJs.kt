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

package com.github.zly2006.zhihu.account

import com.github.zly2006.zhihu.i18n.AccountStrings
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.platform.WebAccountStorage
import com.github.zly2006.zhihu.util.DisplayFailure
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.callContext
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HeadersBuilder
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.InternalAPI
import io.ktor.utils.io.readBuffer
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.toByteArray
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.js.JsAny

fun createWebAccountStore(): ZhihuAccountStore = ZhihuAccountStore(
    repository = ZhihuAccountRepository(WebAccountStorage()),
    engine = accountHttpClientEngineFactory.create(),
    isBrowserPlatform = true,
)

internal actual val accountHttpClientEngineFactory: HttpClientEngineFactory<*> = object : HttpClientEngineFactory<HttpClientEngineConfig> {
    override fun create(block: HttpClientEngineConfig.() -> Unit): HttpClientEngine = WebBridgeEngine(HttpClientEngineConfig().apply(block))
}

private class UnreadableBridgeResponse(
    status: Int,
) : DisplayFailure({
        if (status in 200..599) DomainStrings.httpFailed(status, "unreadable-response") else DomainStrings.bridgeUnavailable
    })

private class WebBridgeEngine(
    override val config: HttpClientEngineConfig,
) : HttpClientEngineBase("ZhihuGM") {
    private val requests = mutableSetOf<BrowserBridgeHandle>()

    @OptIn(InternalAPI::class)
    override suspend fun execute(data: HttpRequestData): HttpResponseData {
        val body = when (val content = data.body) {
            is OutgoingContent.NoContent -> {
                null
            }

            is OutgoingContent.ByteArrayContent -> {
                content.bytes()
            }

            is OutgoingContent.ReadChannelContent -> {
                content.readFrom().readBuffer().readByteArray()
            }

            is OutgoingContent.WriteChannelContent -> {
                coroutineScope {
                    val channel = ByteChannel(autoFlush = true)
                    val writer = launch {
                        try {
                            content.writeTo(channel)
                            channel.flushAndClose()
                        } catch (error: Throwable) {
                            channel.cancel(error)
                            throw error
                        }
                    }
                    try {
                        channel.readBuffer().readByteArray()
                    } finally {
                        writer.cancel()
                    }
                }
            }

            else -> {
                error("Unsupported HTTP request body")
            }
        }
        require(body == null || body.size <= 64 * 1024 * 1024)
        val headers = HeadersBuilder()
            .apply {
                appendAll(data.headers)
                appendAll(data.body.headers)
                data.body.contentType?.let { set(HttpHeaders.ContentType, it.toString()) }
            }.build()
        val cookies = headers.getAll(HttpHeaders.Cookie)?.joinToString("; ").orEmpty()
        val headerJson = JsonObject(
            headers
                .entries()
                .filterNot { (name, _) -> name.equals(HttpHeaders.Cookie, true) || name.equals(HttpHeaders.ContentLength, true) }
                .associate { (name, values) -> name to JsonPrimitive(values.joinToString(",")) },
        ).toString()
        val stream = headers[HttpHeaders.Accept]?.contains("text/event-stream") == true
        val context = callContext()
        val scope = CoroutineScope(context)
        val channel = ByteChannel(autoFlush = true)
        val chunks = Channel<ByteArray>(Channel.UNLIMITED)
        val response = CompletableDeferred<Pair<Int, Headers>>()
        val started = GMTDate()
        val writer = scope.launch {
            try {
                for (bytes in chunks) channel.writeFully(bytes)
                channel.flushAndClose()
            } catch (error: Throwable) {
                channel.cancel(error)
            }
        }
        val handle = startBrowserRequest(
            data.url.toString(),
            data.method.value,
            headerJson,
            cookies,
            body?.let { bytes -> bridgeBytes(bytes.size) { bytes[it].toInt() and 255 } },
            stream,
        ) { kind, code, rawHeaders, bytes, detail ->
            if (kind == "stream" || kind == "http") {
                try {
                    val chunk = Int8Array(requireNotNull(bytes)).toByteArray()
                    response.complete(code to parseBridgeHeaders(rawHeaders))
                    chunks.trySend(chunk)
                    if (kind == "http") chunks.close()
                } catch (_: Exception) {
                    val error = UnreadableBridgeResponse(code)
                    response.completeExceptionally(error)
                    chunks.close(error)
                }
            } else {
                val error = when (kind) {
                    "cancelled" -> {
                        CancellationException("Browser request cancelled")
                    }

                    "uncertain" -> {
                        BrowserMutationUncertain(detail)
                    }

                    "invalid-response" -> {
                        UnreadableBridgeResponse(code)
                    }

                    "unsupported" -> {
                        WebBridgeIssue.entries.find { it.wire == detail }?.let(::WebBridgeCapabilityException)
                            ?: BrowserBridgeException(BrowserSessionStatus.Unavailable)
                    }

                    "missing" -> {
                        BrowserBridgeException(BrowserSessionStatus.MissingBridge)
                    }

                    "denied" -> {
                        BrowserBusinessRequestRejected(BrowserBridgeException(BrowserSessionStatus.Denied, detail = detail).message.orEmpty())
                    }

                    else -> {
                        BrowserBridgeException(BrowserSessionStatus.Unavailable, detail = detail)
                    }
                }
                response.completeExceptionally(error)
                chunks.close(error)
            }
        }
        requests.add(handle)
        val cancellation = context.job.invokeOnCompletion { handle.abort() }
        writer.invokeOnCompletion {
            requests.remove(handle)
            cancellation.dispose()
            handle.abort()
        }
        val (status, responseHeaders) = try {
            response.await()
        } catch (error: Throwable) {
            handle.abort()
            throw error
        }
        return HttpResponseData(
            HttpStatusCode.fromValue(status),
            started,
            responseHeaders,
            HttpProtocolVersion.HTTP_1_1,
            channel,
            context,
        )
    }

    override fun close() {
        requests.toList().forEach { it.abort() }
        requests.clear()
        super.close()
    }
}

private fun parseBridgeHeaders(raw: String): Headers = HeadersBuilder()
    .apply {
        raw.lineSequence().forEach { line ->
            val colon = line.indexOf(':')
            if (colon > 0) {
                val name = line.substring(0, colon).trim()
                if (!name.equals(HttpHeaders.ContentEncoding, true) && !name.equals(HttpHeaders.ContentLength, true)) {
                    append(name, line.substring(colon + 1).trim())
                }
            }
        }
    }.build()

data class WebBridgeStatus(
    val readIssue: WebBridgeIssue?,
    val cookieIssue: WebBridgeIssue?,
)

enum class WebBridgeIssue(
    internal val wire: String,
    private val label: () -> String,
) {
    ManagerInfoMissing("manager-info-missing", { DomainStrings.bridgeManagerInfoMissing }),
    ManagerUnsupported("manager-unsupported", { DomainStrings.bridgeManagerUnsupported }),
    SessionIsolationUnsupported("session-isolation-unsupported", { DomainStrings.bridgeSessionIsolationUnsupported }),
    ManagerVersionUnknown("manager-version-unknown", { DomainStrings.bridgeManagerVersionUnknown }),
    RedirectUnsupported("redirect-unsupported", { DomainStrings.bridgeRedirectUnsupported }),
    RequestApiMissing("request-api-missing", { DomainStrings.bridgeRequestApiMissing }),
    CookieApiMissing("cookie-api-missing", { DomainStrings.bridgeCookieApiMissing }),
    ;

    val message: String get() = label()
}

class WebBridgeCapabilityException(
    val issue: WebBridgeIssue,
) : IllegalStateException() {
    override val message: String get() = issue.message
}

fun webBridgeStatus(): WebBridgeStatus {
    val raw = bridgeStatusJson() ?: throw BrowserBridgeException(BrowserSessionStatus.MissingBridge)
    val value = Json.parseToJsonElement(raw).jsonObject
    if (value["protocol"] != JsonPrimitive(2)) throw BrowserBridgeException(BrowserSessionStatus.MissingBridge)

    fun issue(name: String): WebBridgeIssue? = value[name]?.takeUnless { it == JsonNull }?.jsonPrimitive?.content?.let { wire ->
        WebBridgeIssue.entries.find { it.wire == wire } ?: throw BrowserBridgeException(BrowserSessionStatus.Unavailable)
    }
    return WebBridgeStatus(issue("readIssue"), issue("cookieIssue"))
}

fun browserBridgeFailureMessage(error: Exception): String = when (error) {
    is WebBridgeCapabilityException -> error.issue.message
    is DisplayFailure -> error.displayMessage()
    is BrowserMutationUncertain, is BrowserBusinessRequestRejected -> error.message.orEmpty()
    else -> AccountStrings.webBridgeActionFailed
}

suspend fun webBridgeCookies(): Map<String, String> = Json
    .parseToJsonElement(bridgeCookies("list", "{}"))
    .jsonObject
    .mapValues { it.value.jsonPrimitive.content }

suspend fun setWebBridgeCookies(values: Map<String, String>) {
    bridgeCookies("set", JsonObject(values.mapValues { JsonPrimitive(it.value) }).toString())
}

private suspend fun bridgeCookies(action: String, values: String): String {
    webBridgeStatus().cookieIssue?.let { throw WebBridgeCapabilityException(it) }
    return suspendCancellableCoroutine { continuation ->
        callBridgeCookies(action, values) { success, text ->
            if (continuation.isActive) {
                if (success) {
                    continuation.resume(text)
                } else {
                    continuation.resumeWithException(BrowserBridgeException(BrowserSessionStatus.Unavailable, detail = text))
                }
            }
        }
    }
}

private external interface BrowserBridgeHandle : JsAny {
    fun abort()
}

@JsFun("(size, at) => { const bytes = new Uint8Array(size); for (let i = 0; i < size; i++) bytes[i] = at(i); return bytes.buffer; }")
private external fun bridgeBytes(size: Int, at: (Int) -> Int): ArrayBuffer

@JsFun("() => { try { return window.zhihuBridge?.status() ?? null; } catch { return null; } }")
private external fun bridgeStatusJson(): String?

@JsFun("(action, values, done) => { try { window.zhihuBridge.cookies(action, JSON.parse(values), done); } catch { done(false, 'cookie-api-missing'); } }")
private external fun callBridgeCookies(action: String, values: String, done: (Boolean, String) -> Unit)

@JsFun(
    """(url, method, headersJson, cookie, body, stream, done) => {
        if (globalThis.zhihuAppDeletion?.canWrite() === false) { done('cancelled', 0, '', null, ''); return {abort() {}}; }
        const bridge = window.zhihuBridge;
        if (!bridge || typeof bridge.request !== 'function') { done('missing', 0, '', null, ''); return {abort() {}}; }
        let offset = 0, settled = false;
        const bytes = event => {
            if (!stream) {
                if (Object.prototype.toString.call(event.bytes) !== '[object ArrayBuffer]') throw new Error('invalid-response');
                return event.bytes;
            }
            let text = event.text;
            if (typeof text !== 'string') throw new Error('invalid-response');
            if (event.kind === 'stream' && /[\uD800-\uDBFF]$/.test(text)) text = text.slice(0, -1);
            if (text.length < offset) throw new Error('invalid-stream');
            const chunk = new TextEncoder().encode(text.slice(offset));
            offset = text.length;
            return chunk.buffer;
        };
        try {
            return bridge.request({url, method, headers: JSON.parse(headersJson), cookie, body, stream, timeout: 180000}, event => {
                if (settled) return;
                let chunk;
                try { chunk = event.kind === 'http' || event.kind === 'stream' ? bytes(event) : null; }
                catch { settled = true; done('invalid-response', event.status ?? 0, '', null, 'unreadable-response'); return; }
                if (event.kind !== 'stream') settled = true;
                done(event.kind, event.status ?? 0, event.headers ?? '', chunk, event.detail ?? '');
            });
        } catch { done('unavailable', 0, '', null, 'request-api-error'); return {abort() {}}; }
    }""",
)
private external fun startBrowserRequest(
    url: String,
    method: String,
    headers: String,
    cookie: String,
    body: ArrayBuffer?,
    stream: Boolean,
    done: (String, Int, String, ArrayBuffer?, String) -> Unit,
): BrowserBridgeHandle
