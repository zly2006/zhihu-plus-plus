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

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.zly2006.zhihu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.zly2006.zhihu.editor.rememberImagePickerLauncher
import com.github.zly2006.zhihu.i18n.PlatformStrings
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.rememberNavEntryOnTop
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.CoreImage.CIDetector
import platform.CoreImage.CIDetectorAccuracy
import platform.CoreImage.CIDetectorAccuracyHigh
import platform.CoreImage.CIDetectorTypeQRCode
import platform.CoreImage.CIImage
import platform.CoreImage.CIQRCodeFeature
import platform.Foundation.NSData
import platform.Foundation.dataWithBytes

actual val isAccountQrScanSupported: Boolean = true

/** 扫描只交付可审核的登录页面，不根据二维码自动确认登录或提交凭据。 */
@Composable
actual fun rememberAccountQrScanAction(): () -> Unit {
    val scope = rememberCoroutineScope()
    val messages = rememberUserMessageSink()
    val open by rememberUpdatedState(LocalAccountQrConfirmationOpener.current)
    val accounts = rememberZhihuAccountStore()
    val accountState by accounts.accountsState.collectAsState()
    val accountOwner = remember(accounts, accountState) { accounts.client }
    var showScanner by remember(accountOwner) { mutableStateOf(false) }
    val capture = remember(accountOwner) {
        AppleQrCapture { url ->
            showScanner = false
            if (accounts.client !== accountOwner) return@AppleQrCapture
            val confirm = open
            if (confirm == null) messages.showShortMessage(PlatformStrings.scanQrFailed) else confirm(url)
        }
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow
        .collectAsState()
    val onTop = rememberNavEntryOnTop()
    DisposableEffect(capture) { onDispose(capture::close) }
    LaunchedEffect(lifecycle, showScanner, onTop) {
        if (lifecycle != Lifecycle.State.RESUMED || !showScanner || !onTop) capture.stop()
    }
    val picker = rememberImagePickerLauncher { picked ->
        if (accounts.client !== accountOwner) return@rememberImagePickerLauncher
        scope.launch {
            try {
                val url = withContext(Dispatchers.Default) {
                    require(picked.bytes.isNotEmpty() && picked.bytes.size <= 32 * 1024 * 1024)
                    val data = picked.bytes.usePinned { NSData.dataWithBytes(it.addressOf(0), picked.bytes.size.toULong()) }
                    val image = CIImage.imageWithData(data) ?: return@withContext null
                    val detector = CIDetector.detectorOfType(CIDetectorTypeQRCode, null, mapOf(CIDetectorAccuracy to CIDetectorAccuracyHigh))
                    detector
                        ?.featuresInImage(image)
                        ?.filterIsInstance<CIQRCodeFeature>()
                        ?.mapNotNull { it.messageString }
                        ?.firstOrNull(::isOfficialAccountQrUrl)
                }
                if (accounts.client !== accountOwner) return@launch
                val confirm = open
                if (url == null || confirm == null) messages.showShortMessage(PlatformStrings.scanQrFailed) else confirm(url)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                messages.showShortMessage(PlatformStrings.scanQrFailed)
            }
        }
    }
    var selectImage by remember(accountOwner) { mutableStateOf(false) }
    LaunchedEffect(showScanner, selectImage) {
        // 先卸载扫描对话框，再从页面宿主呈现系统图片选择器。
        if (!showScanner && selectImage) {
            selectImage = false
            picker.launch()
        }
    }
    if (showScanner) {
        AppAlertDialog(
            title = { Text(PlatformStrings.scanQrTitle) },
            onDismissRequest = {
                capture.stop()
                showScanner = false
            },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(AppDimens.Space12)) {
                    Text(PlatformStrings.scanQrHint)
                    capture.previewSession?.let { session ->
                        AppleQrCameraPreview(session, Modifier.fillMaxWidth().height(240.dp))
                    }
                    Text(
                        capture.errorMessage ?: if (capture.starting || capture.previewSession != null) {
                            PlatformStrings.scanQrScanning
                        } else if (!capture.available) {
                            PlatformStrings.scanQrCameraUnavailable
                        } else {
                            PlatformStrings.scanQrHint
                        },
                    )
                    AppButton(
                        text = PlatformStrings.scanQrCamera,
                        enabled = capture.available && !capture.starting && capture.previewSession == null,
                        onClick = capture::start,
                    )
                    AppTextButton(text = PlatformStrings.scanQrStop, enabled = capture.starting || capture.previewSession != null, onClick = capture::stop)
                    AppButton(text = PlatformStrings.scanQrImage, onClick = {
                        capture.stop()
                        showScanner = false
                        selectImage = true
                    })
                }
            },
            confirmButton = {
                AppTextButton(text = PlatformStrings.cancel, onClick = {
                    capture.stop()
                    showScanner = false
                })
            },
        )
    }
    return { showScanner = true }
}
