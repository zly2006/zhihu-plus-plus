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

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.i18n.PlatformStrings
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberFileImporter
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.imageio.ImageIO

actual val isAccountQrScanSupported: Boolean = true

@Composable
actual fun rememberAccountQrScanAction(): () -> Unit {
    val messages = rememberUserMessageSink()
    val open = LocalAccountQrConfirmationOpener.current
    val accounts = rememberZhihuAccountStore()
    val owner = accounts.client
    var showChoice by remember(owner) { mutableStateOf(false) }
    var pickPending by remember(owner) { mutableStateOf(false) }
    val pickImage = rememberFileImporter(
        title = PlatformStrings.scanQrImage,
        mimeTypes = listOf("image/png", "image/jpeg"),
        extensions = listOf("png", "jpg", "jpeg"),
        maxBytes = 32 * 1024 * 1024,
    ) { _, bytes ->
        val result = withContext(Dispatchers.IO) {
            runCatching {
                ImageIO.createImageInputStream(bytes.inputStream()).use { input ->
                    val readers = ImageIO.getImageReaders(input)
                    check(readers.hasNext())
                    val reader = readers.next()
                    try {
                        reader.input = input
                        val width = reader.getWidth(0)
                        val height = reader.getHeight(0)
                        require(width > 0 && height > 0 && width.toLong() * height <= 32_000_000L)
                        val image = reader.read(0)
                        val pixels = image.getRGB(0, 0, width, height, null, 0, width)
                        MultiFormatReader()
                            .decode(
                                BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels))),
                                mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true),
                            ).text
                    } finally {
                        reader.dispose()
                    }
                }
            }.getOrNull()
        }
        if (accounts.client !== owner) return@rememberFileImporter
        if (open != null && result != null && isOfficialAccountQrUrl(result)) {
            open(result)
        } else {
            messages.showShortMessage(PlatformStrings.scanQrFailed)
        }
    }
    LaunchedEffect(pickPending, showChoice) {
        if (pickPending && !showChoice) {
            pickPending = false
            pickImage()
        }
    }
    if (showChoice) {
        AppAlertDialog(
            title = { Text(PlatformStrings.scanQrTitle) },
            text = { Text(PlatformStrings.scanQrCameraUnavailable) },
            onDismissRequest = { showChoice = false },
            confirmButton = {
                AppTextButton(text = PlatformStrings.scanQrImage, onClick = {
                    showChoice = false
                    pickPending = true
                })
            },
            dismissButton = { AppTextButton(text = PlatformStrings.cancel, onClick = { showChoice = false }) },
        )
    }
    return { showChoice = true }
}
