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

package com.github.zly2006.zhihu.desktop

import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.viewmodel.ensureExportAccountActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.awt.Window
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import kotlin.coroutines.resume

/** Linux 没有可直接等同系统分享面板的统一契约；只执行用户本次明确选择的桌面交付。 */
internal object LinuxDesktopDelivery {
    private val gate = Mutex()
    private val loaded by lazy {
        val resources = System.getProperty("compose.application.resources.dir")
        val explicit = System.getProperty("zhihu.linux.delivery.library")
        val path = if (explicit != null) Path.of(explicit) else resources?.let { Path.of(it, "native-share", "libZhihuFileShare.so") }
        check(path != null && path.isAbsolute) { DomainStrings.linuxDeliveryComponentMissing }
        val library = path.normalize()
        check(Files.isRegularFile(library, NOFOLLOW_LINKS) && library.toRealPath() == library) { DomainStrings.linuxDeliveryComponentMissing }
        System.load(library.toString())
        true
    }

    private enum class Action(
        val id: Int,
    ) {
        Email(1),
        FileManager(2),
    }

    private external fun deliverNative(payload: String, title: String, isFile: Boolean, action: Int, cancelled: AtomicBoolean): Int

    suspend fun shareText(window: Window, text: String, title: String): String? {
        require(text.isNotBlank()) { WidgetsStrings.systemShareFailed }
        return deliver(window, title, isFile = false) { text }
    }

    /** 图片调用由 DesktopFileShareBridge 建立账号操作和交付上下文。 */
    suspend fun shareImage(accountClient: ZhihuAccountClient, url: String, window: Window): String? =
        deliver(window, DomainStrings.shareImage, isFile = true) {
            ensureExportAccountActive()
            val directory = desktopZhihuDataFile("share_images").toPath()
            withContext(Dispatchers.IO) {
                Files.createDirectories(directory)
                // 邮件应用/文件管理器可延迟读取；与其他平台一样保留最近7天的交付副本。
                val expiredBefore = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1_000
                Files.newDirectoryStream(directory, "share_*").use { entries ->
                    for (entry in entries) {
                        if (Files.isRegularFile(entry, NOFOLLOW_LINKS) && Files.getLastModifiedTime(entry, NOFOLLOW_LINKS).toMillis() < expiredBefore) {
                            try {
                                Files.deleteIfExists(entry)
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }
                val file = accountClient.downloadDesktopImage(url, directory.toFile(), "share")
                if (!accountClient.isCurrent) {
                    file.delete()
                    throw CancellationException(DomainStrings.accountChangedReopen)
                }
                file.absolutePath
            }
        }

    private suspend fun deliver(window: Window, title: String, isFile: Boolean, prepare: suspend () -> String): String? {
        check(gate.tryLock()) { WidgetsStrings.systemShareUnavailable }
        var payload: String? = null
        var submitted = false
        try {
            val action = chooseAction(window, isFile) ?: return null
            withContext(Dispatchers.IO) { check(loaded) }
            currentCoroutineContext().ensureActive()
            ensureExportAccountActive()
            payload = prepare()
            currentCoroutineContext().ensureActive()
            ensureExportAccountActive()
            val selectedPayload = checkNotNull(payload)
            val result = coroutineScope {
                val cancelled = AtomicBoolean(false)
                val operation = async(Dispatchers.IO) {
                    ensureExportAccountActive()
                    submitted = true
                    deliverNative(selectedPayload, title.ifBlank { WidgetsStrings.shareContent }, isFile, action.id, cancelled)
                }
                try {
                    operation.await()
                } finally {
                    cancelled.set(true)
                }
            }
            return when (result) {
                0 -> null
                1 -> DomainStrings.linuxDeliveryEmailRequested
                2 -> DomainStrings.linuxDeliveryFilesRequested(selectedPayload)
                else -> error(if (action == Action.Email) DomainStrings.linuxDeliveryEmailFailed else DomainStrings.linuxDeliveryFilesFailed)
            }
        } finally {
            // 一旦交给桌面，取消/返回都不保证接收方已经读完；不删正在使用的副本。
            if (isFile && !submitted) payload?.let { File(it).delete() }
            gate.unlock()
        }
    }

    private suspend fun chooseAction(window: Window, isFile: Boolean): Action? = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val choices = buildList {
                add(DomainStrings.linuxDeliveryEmail)
                if (isFile) add(DomainStrings.linuxDeliveryFiles)
                add(DomainStrings.linuxDeliveryCancel)
            }
            val pane = JOptionPane(
                DomainStrings.linuxDeliveryDescription,
                JOptionPane.QUESTION_MESSAGE,
                JOptionPane.DEFAULT_OPTION,
                null,
                choices.toTypedArray(),
                DomainStrings.linuxDeliveryCancel,
            )
            val dialog = pane.createDialog(window, DomainStrings.linuxDeliveryTitle)
            dialog.addWindowListener(object : WindowAdapter() {
                override fun windowClosed(event: WindowEvent) {
                    if (continuation.isActive) continuation.resume(null)
                }
            })
            pane.addPropertyChangeListener { event ->
                if (event.propertyName == JOptionPane.VALUE_PROPERTY && pane.value != JOptionPane.UNINITIALIZED_VALUE) {
                    val choice = when (pane.value) {
                        DomainStrings.linuxDeliveryEmail -> Action.Email
                        DomainStrings.linuxDeliveryFiles -> Action.FileManager.takeIf { isFile }
                        else -> null
                    }
                    if (continuation.isActive) continuation.resume(choice)
                    dialog.dispose()
                }
            }
            continuation.invokeOnCancellation { SwingUtilities.invokeLater { dialog.dispose() } }
            if (continuation.isActive) dialog.isVisible = true else dialog.dispose()
        }
    }
}
