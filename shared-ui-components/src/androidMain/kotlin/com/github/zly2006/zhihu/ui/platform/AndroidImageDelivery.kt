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
import androidx.compose.runtime.rememberUpdatedState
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

    return key(accountClient) {
        val messages = rememberUserMessageSink()
        val withPermission = rememberMediaWritePermission {
            if (accountClient.isCurrent) messages.showShortMessage(DomainStrings.imageStoragePermissionDenied)
        }
        remember(saver, withPermission) {
            object : ImageSaver {
                override fun invoke(url: String) {
                    if (!accountClient.isCurrent) return
                    withPermission { if (accountClient.isCurrent) saver(url) }
                }
            }
        }
    }
}

/** Android 9 及以下只在用户要求保存时申请权限，等待期间保留原操作，忽略重复点击。 */
@Composable
fun rememberMediaWritePermission(onDenied: () -> Unit): (action: () -> Unit) -> Unit {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return { it() }
    val context = LocalContext.current
    val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
    val denied by rememberUpdatedState(onDenied)
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun complete(granted: Boolean) {
        val action = pending ?: return
        pending = null
        if (granted) action() else denied()
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), ::complete)
    return remember(context, launcher) {
        request@{ action ->
            if (pending != null) return@request
            if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                action()
                return@request
            }
            pending = action
            try {
                launcher.launch(permission)
            } catch (_: ActivityNotFoundException) {
                complete(false)
            } catch (_: SecurityException) {
                complete(false)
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
