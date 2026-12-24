package com.github.zly2006.zhihu.account

import androidx.compose.ui.graphics.ImageBitmap

actual fun generateQrLoginBitmap(content: String): ImageBitmap =
    error("QR login bitmap is not yet implemented for HarmonyOS: ${content.length}")
