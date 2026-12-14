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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.github.zly2006.zhihu.i18n.PlatformStrings
import kotlinx.atomicfu.atomic
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureMetadataOutput
import platform.AVFoundation.AVCaptureMetadataOutputObjectsDelegateProtocol
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureSessionRuntimeErrorNotification
import platform.AVFoundation.AVCaptureSessionWasInterruptedNotification
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMetadataMachineReadableCodeObject
import platform.AVFoundation.AVMetadataObjectTypeQRCode
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSBundle
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_queue_create

@Composable
internal expect fun AppleQrCameraPreview(session: AVCaptureSession, modifier: Modifier)

/** AVFoundation 会话只在专用串行队列配置/启停，UIKit/AppKit 只展示预览层。 */
internal class AppleQrCapture(
    private val onResult: (String) -> Unit,
) {
    private val queue = checkNotNull(dispatch_queue_create("com.github.zly2006.zhihu.qr-camera", null))
    private val generation = atomic(0)
    private val disposed = atomic(false)

    // 以下三个字段仅由 capture 串行队列访问；主线程只接收带原子代次校验的识别结果。
    private var session: AVCaptureSession? = null
    private var output: AVCaptureMetadataOutput? = null
    private var sessionGeneration = 0
    var previewSession by mutableStateOf<AVCaptureSession?>(null)
        private set
    var starting by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    // AVFoundation 弱持有 delegate；引擎在整个会话生命周期保持强引用。
    private val delegate = object : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {
        override fun captureOutput(
            output: AVCaptureOutput,
            didOutputMetadataObjects: List<*>,
            fromConnection: AVCaptureConnection,
        ) {
            if (disposed.value || this@AppleQrCapture.output !== output || generation.value != sessionGeneration) return
            val ticket = sessionGeneration
            val value = didOutputMetadataObjects
                .filterIsInstance<AVMetadataMachineReadableCodeObject>()
                .mapNotNull { it.stringValue }
                .firstOrNull(::isOfficialAccountQrUrl) ?: return
            dispatch_async(dispatch_get_main_queue()) {
                if (!disposed.value && generation.value == ticket) {
                    stop()
                    onResult(value)
                }
            }
        }
    }
    private val observers = listOf(AVCaptureSessionRuntimeErrorNotification, AVCaptureSessionWasInterruptedNotification).map { name ->
        NSNotificationCenter.defaultCenter.addObserverForName(name, null, NSOperationQueue.mainQueue) { notification ->
            if (!disposed.value && previewSession != null && notification?.`object` === previewSession) {
                stop()
                errorMessage = PlatformStrings.scanQrCameraFailed
            }
        }
    }

    val available: Boolean
        get() = (NSBundle.mainBundle.objectForInfoDictionaryKey("NSCameraUsageDescription") as? String)?.isNotBlank() == true &&
            AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) != null

    fun start() {
        if (disposed.value || starting || previewSession != null) return
        if (!available) {
            errorMessage = PlatformStrings.scanQrCameraUnavailable
            return
        }
        val ticket = generation.incrementAndGet()
        errorMessage = null
        starting = true
        when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
            AVAuthorizationStatusAuthorized -> {
                configure(ticket)
            }

            AVAuthorizationStatusNotDetermined -> {
                AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
                    dispatch_async(dispatch_get_main_queue()) {
                        if (!disposed.value && ticket == generation.value) {
                            if (granted) configure(ticket) else fail(ticket, PlatformStrings.cameraPermissionRequired)
                        }
                    }
                }
            }

            else -> {
                fail(ticket, PlatformStrings.cameraPermissionRequired)
            }
        }
    }

    private fun configure(ticket: Int) {
        dispatch_async(queue) {
            if (disposed.value || ticket != generation.value) return@dispatch_async
            try {
                stopSession()
                val device = checkNotNull(AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo))
                val input = checkNotNull(AVCaptureDeviceInput.deviceInputWithDevice(device, null))
                val capture = AVCaptureSession()
                val metadata = AVCaptureMetadataOutput()
                capture.beginConfiguration()
                try {
                    check(capture.canAddInput(input))
                    capture.addInput(input)
                    check(capture.canAddOutput(metadata))
                    capture.addOutput(metadata)
                    check(AVMetadataObjectTypeQRCode in metadata.availableMetadataObjectTypes)
                    metadata.metadataObjectTypes = listOfNotNull(AVMetadataObjectTypeQRCode)
                    metadata.setMetadataObjectsDelegate(delegate, queue)
                } finally {
                    capture.commitConfiguration()
                }
                session = capture
                output = metadata
                sessionGeneration = ticket
                if (disposed.value || ticket != generation.value) {
                    stopSession()
                    return@dispatch_async
                }
                capture.startRunning()
                check(capture.running)
                if (disposed.value || ticket != generation.value) {
                    stopSession()
                    return@dispatch_async
                }
                dispatch_async(dispatch_get_main_queue()) {
                    if (!disposed.value && ticket == generation.value) {
                        previewSession = capture
                        starting = false
                    }
                }
            } catch (_: Exception) {
                stopSession()
                dispatch_async(dispatch_get_main_queue()) { fail(ticket, PlatformStrings.scanQrCameraFailed) }
            }
        }
    }

    private fun fail(ticket: Int, message: String) {
        if (disposed.value || ticket != generation.value) return
        stop()
        errorMessage = message
    }

    fun stop() {
        generation.incrementAndGet()
        starting = false
        previewSession = null
        dispatch_async(queue) { stopSession() }
    }

    private fun stopSession() {
        output?.setMetadataObjectsDelegate(null, null)
        output = null
        session?.stopRunning()
        session = null
    }

    fun close() {
        if (!disposed.compareAndSet(expect = false, update = true)) return
        stop()
        observers.forEach { NSNotificationCenter.defaultCenter.removeObserver(it) }
    }
}
