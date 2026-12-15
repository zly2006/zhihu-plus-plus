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

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.runtime.platform.saveImageToGallery
import com.github.zly2006.zhihu.runtime.platform.shareImage
import kotlinx.coroutines.launch

@Composable
actual fun rememberImageSaver(accountClient: ZhihuAccountClient): ImageSaver {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saver = remember(context, scope, accountClient) {
        object : ImageSaver {
            override fun invoke(url: String) {
                scope.launch {
                    saveImageToGallery(context, accountClient, url)
                }
            }
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return saver

    // 旧系统等用户点保存后才申请写入权限，授权结果只交给原账号的这次操作。
    return key(accountClient) {
        val messages = rememberUserMessageSink()
        var pendingUrl by remember { mutableStateOf<String?>(null) }
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val url = pendingUrl ?: return@rememberLauncherForActivityResult
            pendingUrl = null
            if (!accountClient.isCurrent) return@rememberLauncherForActivityResult
            if (granted) saver(url) else messages.showShortMessage(DomainStrings.imageStoragePermissionDenied)
        }
        remember(saver, messages, launcher) {
            object : ImageSaver {
                override fun invoke(url: String) {
                    if (!accountClient.isCurrent || pendingUrl != null) return
                    if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                        saver(url)
                        return
                    }
                    pendingUrl = url
                    try {
                        launcher.launch(permission)
                    } catch (_: ActivityNotFoundException) {
                        permissionUnavailable()
                    } catch (_: SecurityException) {
                        permissionUnavailable()
                    }
                }

                private fun permissionUnavailable() {
                    pendingUrl = null
                    messages.showShortMessage(DomainStrings.imageStoragePermissionDenied)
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
