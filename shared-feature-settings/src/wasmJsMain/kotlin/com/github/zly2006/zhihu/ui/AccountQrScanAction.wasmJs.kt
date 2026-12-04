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

package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.zly2006.zhihu.i18n.PlatformStrings
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.rememberNavEntryOnTop
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

actual val isAccountQrScanSupported: Boolean = true

@Composable
actual fun rememberAccountQrScanAction(): () -> Unit {
    val open by rememberUpdatedState(LocalAccountQrConfirmationOpener.current)
    val messages = rememberUserMessageSink()
    val accounts = rememberZhihuAccountStore()
    val accountState by accounts.accountsState.collectAsState()
    val owner = remember(accounts, accountState) { accounts.client }
    val controller = remember(messages, owner) {
        createBrowserQrScanner(
            onResult = { url ->
                if (accounts.client !== owner) return@createBrowserQrScanner
                val confirm = open
                if (confirm == null || !isOfficialAccountQrUrl(url)) {
                    messages.showShortMessage(PlatformStrings.scanQrFailed)
                } else {
                    confirm(url)
                }
            },
            onFailure = { messages.showShortMessage(PlatformStrings.scanQrDecoderFailed) },
        )
    }
    DisposableEffect(controller) { onDispose(controller::dispose) }
    val onTop = rememberNavEntryOnTop()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow
        .collectAsState()
    LaunchedEffect(controller, onTop, lifecycle) {
        if (!onTop || lifecycle != Lifecycle.State.RESUMED) controller.close()
    }
    return {
        if (open == null) {
            messages.showShortMessage(PlatformStrings.scanQrFailed)
        } else {
            controller.open(
                buildJsonObject {
                    put("title", PlatformStrings.scanQrTitle)
                    put("hint", PlatformStrings.scanQrHint)
                    put("camera", PlatformStrings.scanQrCamera)
                    put("stop", PlatformStrings.scanQrStop)
                    put("image", PlatformStrings.scanQrImage)
                    put("cancel", PlatformStrings.cancel)
                    put("failed", PlatformStrings.scanQrFailed)
                    put("cameraUnavailable", PlatformStrings.scanQrCameraUnavailable)
                    put("cameraFailed", PlatformStrings.scanQrCameraFailed)
                    put("scanning", PlatformStrings.scanQrScanning)
                    put("imageLoading", PlatformStrings.scanQrImageLoading)
                    put("decoderFailed", PlatformStrings.scanQrDecoderFailed)
                }.toString(),
            )
        }
    }
}

private external interface BrowserQrScanner : JsAny {
    fun open(labels: String)

    fun close()

    fun dispose()
}

@JsFun(
    """(onResult, onFailure) => {
        let current = null, disposed = false, generation = 0;
        return {
            open(labels) {
                const visit = ++generation;
                current?.close(); current = null;
                const base = new URL(window.zhihuAppResourceBase || './', location.href);
                const url = new URL('qr-scanner/scanner.mjs', base);
                if (url.origin !== location.origin) { onFailure(); return; }
                import(/* webpackIgnore: true */ url.href).then(module => {
                    if (disposed || visit !== generation || document.hidden) return;
                    current = module.createQrScanner(JSON.parse(labels), text => {
                        if (!disposed && visit === generation) onResult(text);
                    });
                }).catch(() => { if (!disposed && visit === generation) onFailure(); });
            },
            close() { generation++; current?.close(); current = null; },
            dispose() { disposed = true; generation++; current?.close(); current = null; }
        };
    }""",
)
private external fun createBrowserQrScanner(onResult: (String) -> Unit, onFailure: () -> Unit): BrowserQrScanner
