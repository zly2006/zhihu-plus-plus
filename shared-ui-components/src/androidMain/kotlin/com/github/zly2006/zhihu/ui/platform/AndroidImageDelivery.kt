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

package com.github.zly2006.zhihu.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.runtime.platform.saveImageToGallery
import com.github.zly2006.zhihu.runtime.platform.shareImage
import kotlinx.coroutines.launch

@Composable
actual fun rememberImageSaver(accountClient: ZhihuAccountClient): ImageSaver {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope, accountClient) {
        object : ImageSaver {
            override fun invoke(url: String) {
                scope.launch {
                    saveImageToGallery(context, accountClient, url)
                }
            }
        }
    }
}

@Composable
actual fun rememberImageSharer(accountClient: ZhihuAccountClient): ImageSharer {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope, accountClient) {
        object : ImageSharer {
            override fun invoke(url: String) {
                scope.launch {
                    shareImage(context, accountClient, url)
                }
            }
        }
    }
}
