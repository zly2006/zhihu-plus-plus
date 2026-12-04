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
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.desktop.DesktopFileShareBridge
import com.github.zly2006.zhihu.desktop.desktopZhihuDownloadsDir
import com.github.zly2006.zhihu.desktop.downloadDesktopImage
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.viewmodel.ExportAccountOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.KeyboardFocusManager

@Composable
actual fun rememberImageSaver(accountClient: ZhihuAccountClient): ImageSaver {
    val scope = rememberCoroutineScope()
    val userMessages = rememberUserMessageSink()
    return remember(scope, userMessages, accountClient) {
        object : ImageSaver {
            override fun invoke(url: String) {
                scope.launch {
                    try {
                        val file = accountClient.withCurrentOwnerOperation {
                            withContext(Dispatchers.IO + ExportAccountOwner { accountClient.isCurrent }) {
                                accountClient.downloadDesktopImage(url, desktopZhihuDownloadsDir(), "image")
                            }
                        }
                        userMessages.showShortMessage(DomainStrings.imageSavedTo(file.absolutePath))
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        userMessages.showShortMessage(DomainStrings.imageSaveFailed(error.message.orEmpty()))
                    }
                }
            }
        }
    }
}

@Composable
actual fun rememberImageSharer(accountClient: ZhihuAccountClient): ImageSharer {
    val scope = rememberCoroutineScope()
    val userMessages = rememberUserMessageSink()
    return remember(scope, userMessages, accountClient) {
        object : ImageSharer {
            override fun invoke(url: String) {
                val activeWindow = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
                val window = generateSequence(activeWindow) { it.owner }.lastOrNull()
                if (window == null) {
                    userMessages.showShortMessage(DomainStrings.imageShareFailed(DomainStrings.desktopFileShareUnsupported))
                    return
                }
                scope.launch {
                    try {
                        DesktopFileShareBridge
                            .shareImage(accountClient, url, window)
                            ?.let(userMessages::showLongMessage)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        userMessages.showShortMessage(DomainStrings.imageShareFailed(error.message.orEmpty()))
                    } catch (_: LinkageError) {
                        userMessages.showShortMessage(DomainStrings.imageShareFailed(DomainStrings.desktopFileShareUnavailable))
                    }
                }
            }
        }
    }
}
