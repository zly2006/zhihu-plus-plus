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

package com.github.zly2006.zhihu.export

import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.util.ArticleExportImageWidth
import com.github.zly2006.zhihu.util.buildArticleExportFileName
import com.github.zly2006.zhihu.viewmodel.ArticleExportContentEnvironment
import com.github.zly2006.zhihu.viewmodel.ArticleExportResult
import javafx.animation.AnimationTimer
import javafx.application.Platform
import javafx.concurrent.Worker
import javafx.embed.swing.JFXPanel
import javafx.embed.swing.SwingFXUtils
import javafx.geometry.Insets
import javafx.geometry.Rectangle2D
import javafx.scene.Group
import javafx.scene.Scene
import javafx.scene.SnapshotParameters
import javafx.scene.control.Button
import javafx.scene.control.Label
import javafx.scene.image.WritableImage
import javafx.scene.layout.BorderPane
import javafx.scene.layout.HBox
import javafx.scene.paint.Color
import javafx.scene.transform.Scale
import javafx.scene.web.WebView
import javafx.stage.Stage
import javafx.util.Callback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.awt.image.BufferedImage
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.ceil

private const val EXPORT_DPI = 200.0
private const val EXPORT_SCALE = EXPORT_DPI / 96.0
private const val EXPORT_STRIP_HEIGHT = 1024

private class DesktopExportDismissed : Exception()

internal suspend fun ArticleExportContentEnvironment.exportDesktopImage(
    content: DataHolder.Content,
    includeAppAttribution: Boolean,
    extraSectionsHtml: String,
    includeComments: Boolean,
    width: ArticleExportImageWidth,
): ArticleExportResult {
    val widthCss = width.viewportWidthCss.toDouble()
    var stage: Stage? = null
    var view: WebView? = null
    val dismissed = AtomicBoolean(false)
    var primaryError: Throwable? = null
    var imageMessage = ""

    fun ensureOpen() {
        if (dismissed.get()) throw DesktopExportDismissed()
    }
    try {
        val height = withTimeoutOrNull(if (includeComments) 18_000L else 15_000L) {
            val html = withContext(Dispatchers.IO) {
                desktopOfflineExportHtml(content, includeAppAttribution, extraSectionsHtml, placeholders = true, pageWidth = width)
            }
            imageMessage = html.imageMessage
            withContext(Dispatchers.Main) {
                JFXPanel() // 正式 Swing 入口负责一次性启动工具包，不调用内部 PlatformImpl。
                Platform.setImplicitExit(false)
            }
            onExportFxThread {
                val exportView = WebView()
                view = exportView
                exportView.apply {
                    isContextMenuEnabled = false
                    minWidth = widthCss
                    maxWidth = widthCss
                    resize(widthCss, EXPORT_STRIP_HEIGHT / EXPORT_SCALE)
                    engine.createPopupHandler = Callback { null }
                    engine.locationProperty().addListener { _, _, location ->
                        if (!location.isNullOrBlank() && location != "about:blank") engine.loadWorker.cancel()
                    }
                    isMouseTransparent = true
                    isFocusTraversable = false
                }
                val preview = Stage()
                stage = preview
                val cancel = Button(ContentStrings.cancel).apply { setOnAction { preview.close() } }
                val controls = HBox(16.0, Label(ContentStrings.exporting), cancel).apply { padding = Insets(12.0) }
                val root = BorderPane().apply {
                    center = Group(exportView).apply { isAutoSizeChildren = false }
                    bottom = controls
                }
                preview.title = ContentStrings.exportArticle
                preview.scene = Scene(root)
                preview.isResizable = false
                preview.setOnHidden { dismissed.set(true) }
                // WebView 只有在真实可见的 Window 中才更新绘制帧；隐藏窗口会导出空白。
                preview.show()
                // loadContent 使用不透明 origin；不复用登录 WebView、CookieHandler 或 JavaScript bridge。
                exportView.engine.loadContent(html.html)
            }
            awaitDesktopExportLayout(checkNotNull(view), ::ensureOpen)
        } ?: error(DomainStrings.renderTimedOut)
        val pixelWidth = ceil(widthCss * EXPORT_SCALE).toInt()
        val scaledHeight = ceil(height * EXPORT_SCALE)
        check(scaledHeight.isFinite() && scaledHeight in 1.0..Int.MAX_VALUE.toDouble()) { DomainStrings.renderEmpty }
        val pixelHeight = scaledHeight.toInt()
        val exportView = checkNotNull(view)
        val file = withContext(Dispatchers.IO) {
            writeDesktopExport(buildArticleExportFileName(content, "png"), beforePublish = ::ensureOpen) { temporary ->
                temporary.outputStream().buffered().use { output ->
                    DesktopPngWriter(output, pixelWidth, pixelHeight, EXPORT_DPI).use { png ->
                        var top = 0
                        while (top < pixelHeight) {
                            currentCoroutineContext().ensureActive()
                            ensureOpen()
                            val stripHeight = minOf(EXPORT_STRIP_HEIGHT, pixelHeight - top)
                            val strip = captureDesktopExportStrip(exportView, top, pixelWidth, stripHeight, ::ensureOpen)
                            try {
                                png.writeStrip(strip, ::ensureOpen)
                            } finally {
                                strip.flush()
                            }
                            top += stripHeight
                        }
                        ensureOpen()
                        png.finish()
                    }
                }
            }
        }
        return ArticleExportResult.Completed(
            DomainStrings.imageSavedTo(file.absolutePath) + imageMessage.takeIf(String::isNotBlank)?.let { "\n$it" }.orEmpty(),
        )
    } catch (error: DesktopExportDismissed) {
        primaryError = error
        return ArticleExportResult.Cancelled
    } catch (error: Throwable) {
        primaryError = error
        throw error
    } finally {
        withContext(NonCancellable) {
            if (view != null || stage != null) {
                val cleanupError = runCatching {
                    onExportFxThread {
                        try {
                            view?.engine?.loadWorker?.cancel()
                            view?.engine?.load(null)
                        } finally {
                            stage?.close()
                            stage?.scene = null
                            view = null
                            stage = null
                        }
                    }
                }.exceptionOrNull()
                if (cleanupError != null) {
                    val original = primaryError
                    if (original == null) throw cleanupError
                    if (original !== cleanupError) original.addSuppressed(cleanupError)
                }
            }
        }
    }
}

private suspend fun awaitDesktopExportLayout(view: WebView, ensureOpen: () -> Unit): Double {
    while (true) {
        ensureOpen()
        when (onExportFxThread { view.engine.loadWorker.state }) {
            Worker.State.SUCCEEDED -> break
            Worker.State.FAILED, Worker.State.CANCELLED -> error(DomainStrings.renderLoadError)
            else -> delay(40)
        }
    }
    onExportFxThread {
        val placeholder = Json.encodeToString("[${WidgetsStrings.imageLoadFailed}]")
        view.engine.executeScript(
            """
            (function() {
                document.documentElement.style.overflow = 'hidden';
                window.__exportFontsReady = !document.fonts;
                if (document.fonts) document.fonts.ready.then(function() { window.__exportFontsReady = true; });
                Array.prototype.forEach.call(document.images, function(image) {
                    function failed() {
                        var text = document.createElement('span');
                        text.textContent = $placeholder + (image.alt ? ' ' + image.alt : '');
                        image.replaceWith(text);
                    }
                    if (image.complete && !image.naturalWidth) failed();
                    else image.addEventListener('error', failed, {once:true});
                });
            })();
            """.trimIndent(),
        )
    }
    var previous = -1.0
    var stable = 0
    while (true) {
        ensureOpen()
        val height = onExportFxThread {
            view.engine.executeScript(
                """
                (function() {
                    if (!window.__exportFontsReady || !Array.prototype.every.call(document.images, function(i) { return i.complete && i.naturalWidth > 0; })) return 0;
                    return Math.max(document.body.scrollHeight, document.body.offsetHeight);
                })()
                """.trimIndent(),
            ) as Number
        }.toDouble()
        stable = if (height > 1 && height == previous) stable + 1 else 0
        if (stable >= 3) {
            val completeWidth = onExportFxThread {
                view.engine.executeScript(
                    """
                    (function() {
                        var width = document.documentElement.clientWidth;
                        if (document.body.scrollWidth > width + 1 || document.documentElement.scrollWidth > width + 1) return false;
                        return Array.prototype.every.call(document.body.querySelectorAll('*'), function(element) {
                            var box = element.getBoundingClientRect();
                            if (!box.width || !box.height || getComputedStyle(element).visibility === 'hidden') return true;
                            return box.left >= -1 && box.right <= width + 1 && (!element.clientWidth || element.scrollWidth <= element.clientWidth + 1);
                        });
                    })()
                    """.trimIndent(),
                ) as Boolean
            }
            check(completeWidth) { DomainStrings.exportRenderFailed }
            return height
        }
        previous = height
        delay(50)
    }
}

private suspend fun captureDesktopExportStrip(
    view: WebView,
    top: Int,
    width: Int,
    height: Int,
    ensureOpen: () -> Unit,
): BufferedImage {
    onExportFxThread {
        ensureOpen()
        view.engine.executeScript("document.body.style.transform = 'translateY(-${top / EXPORT_SCALE}px)'")
        view.applyCss()
        view.layout()
    }
    awaitDesktopExportPaint(view, ensureOpen)
    return suspendCancellableCoroutine { continuation ->
        Platform.runLater {
            if (!continuation.isActive) return@runLater
            try {
                ensureOpen()
                val parameters = SnapshotParameters().apply {
                    fill = Color.WHITE
                    transform = Scale(EXPORT_SCALE, EXPORT_SCALE)
                    viewport = Rectangle2D(0.0, 0.0, width.toDouble(), height.toDouble())
                }
                view.snapshot({ result ->
                    if (continuation.isActive) {
                        try {
                            ensureOpen()
                            val image = SwingFXUtils.fromFXImage(result.image, null)
                            continuation.resume(image, onCancellation = { _, value, _ -> value.flush() })
                        } catch (error: Throwable) {
                            continuation.resumeWithException(error)
                        }
                    }
                    null
                }, parameters, WritableImage(width, height))
            } catch (error: Throwable) {
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }
    }
}

/** DOM 已就绪后再等待真实绘制脉冲，最小化期间不能把丢弃的 WebKit 帧当成内容。 */
private suspend fun awaitDesktopExportPaint(view: WebView, ensureOpen: () -> Unit) = suspendCancellableCoroutine<Unit> { continuation ->
    Platform.runLater {
        if (!continuation.isActive) return@runLater
        val timer = object : AnimationTimer() {
            private var visiblePulses = 0

            override fun handle(now: Long) {
                try {
                    ensureOpen()
                    val window = view.scene?.window as? Stage
                    visiblePulses = if (window?.isShowing == true && !window.isIconified) visiblePulses + 1 else 0
                    if (visiblePulses >= 3) {
                        stop()
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                } catch (error: Throwable) {
                    stop()
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
            }
        }
        continuation.invokeOnCancellation { Platform.runLater { timer.stop() } }
        timer.start()
    }
}

private suspend fun <T> onExportFxThread(block: () -> T): T = suspendCancellableCoroutine { continuation ->
    Platform.runLater {
        if (continuation.isActive) {
            try {
                continuation.resume(block())
            } catch (error: Throwable) {
                continuation.resumeWithException(error)
            }
        }
    }
}
