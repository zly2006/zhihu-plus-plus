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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.window.DialogProperties
import com.github.zly2006.zhihu.platform.ImageGalleryOpener

/** 宿主控制器提供：图片预览打开期间请求隐藏状态栏；与阅读沉浸式分开，互不覆盖。 */
val LocalIosImageViewerSystemBars = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
actual fun rememberImageGalleryOpener(): ImageGalleryOpener = rememberComposeImageGalleryOpener(
    // 铺到安全区外，黑底覆盖刘海与底部区域；工具栏自行避让安全区。
    dialogProperties = DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false),
    whileShowing = {
        val update = LocalIosImageViewerSystemBars.current
        DisposableEffect(update) {
            update(true)
            onDispose { update(false) }
        }
    },
)
