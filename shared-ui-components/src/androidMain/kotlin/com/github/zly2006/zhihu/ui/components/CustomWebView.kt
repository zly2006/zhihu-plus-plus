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

package com.github.zly2006.zhihu.ui.components

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.util.Log
import android.view.ActionMode
import android.view.GestureDetector
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.ui.geometry.Offset
import androidx.core.view.size
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element
import com.github.zly2006.zhihu.data.AccountData
import com.github.zly2006.zhihu.data.fetchHighestQualityZhihuVideoUrl
import com.github.zly2006.zhihu.i18n.AppLocale
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Video
import com.github.zly2006.zhihu.navigation.resolveContent
import com.github.zly2006.zhihu.platform.androidSettingsStore
import com.github.zly2006.zhihu.runtime.platform.androidUserMessageSink
import com.github.zly2006.zhihu.ui.platform.ImageSaver
import com.github.zly2006.zhihu.ui.platform.ImageSharer
import com.github.zly2006.zhihu.ui.platform.isBlockedProcessTextPackage
import com.github.zly2006.zhihu.ui.platform.openInSystemBrowser
import com.github.zly2006.zhihu.ui.subscreens.PREF_FONT_SIZE
import com.github.zly2006.zhihu.ui.subscreens.PREF_LINE_HEIGHT
import com.github.zly2006.zhihu.util.extractImageUrl
import com.github.zly2006.zhihu.util.signFetchRequest
import io.ktor.client.HttpClient
import kotlinx.coroutines.DelicateCoroutinesApi

/**
 * 获取最高清晰度的视频URL
 */
@OptIn(DelicateCoroutinesApi::class)
suspend fun getHighestQualityVideoUrl(context: Context, httpClient: HttpClient, videoId: String, contentId: String, contentType: String = "answer"): String? = try {
    fetchHighestQualityZhihuVideoUrl(
        httpClient = httpClient,
        videoId = videoId,
        contentId = contentId,
        contentType = contentType,
        xsrfToken = AccountData.data.cookies["_xsrf"],
    ) {
        signFetchRequest()
    }
} catch (e: Exception) {
    Log.e("VideoDownload", "Error getting video URL: ${e.message}")
    null
}

class CustomWebView : WebView {
    constructor(context: Context) : super(context)
    constructor(context: Context, attrs: AttributeSet) : super(context, attrs)
    constructor(context: Context, attrs: AttributeSet, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    /** 先初始化浏览器，内容由 AndroidView 绑定完交互回调后加载。 */
    constructor(
        context: Context,
        onPageFinished: (String) -> Unit,
        useHardwareAcceleration: Boolean,
        onNavigate: (NavDestination) -> Unit,
        darkTheme: Boolean,
    ) : this(context) {
        this.darkTheme = darkTheme
        onNavigateCallback = onNavigate
        if (useHardwareAcceleration) {
            setLayerType(LAYER_TYPE_HARDWARE, null)
        } else {
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }
        setupWebViewClient(onPageFinished)
        htmlClickListener = { clicked ->
            if (clicked.tagName() == "img") {
                val url = extractImageUrl(clicked::attr)
                if (url != null) {
                    onOpenImage?.invoke(url)
                }
            } else if (clicked.tagName() == "a" && clicked.hasClass("video-box")) {
                val video = clicked
                    .attr("data-lens-id")
                    .toLongOrNull()
                    ?.takeIf { it > 0 }
                    ?.let(::Video)
                    ?: (resolveContent(clicked.attr("href")) as? Video)?.takeIf { it.id > 0 }
                if (video != null) {
                    onNavigateCallback?.invoke(video)
                } else {
                    androidUserMessageSink(context).showShortMessage(WidgetsStrings.invalidWebAddress)
                }
            }
        }
        addJavascriptInterface(JsInterface(), "AndroidInterface")
        @Suppress("SetJavaScriptEnabled")
        settings.javaScriptEnabled = true
        setOnLongClickListener { view ->
            view.showContextMenu()
        }
        setOnCreateContextMenuListener { menu, _, _ ->
            val result = hitTestResult
            if (result.type == HitTestResult.IMAGE_TYPE ||
                result.type == HitTestResult.SRC_IMAGE_ANCHOR_TYPE
            ) {
                val imgElement = document?.selectFirst("img[src='${result.extra}']")
                val url = imgElement?.let { extractImageUrl(it::attr) }
                    ?: result.extra?.takeIf { !it.startsWith("data") }
                if (url != null) {
                    val openImage = onOpenImage
                    menu.add(WidgetsStrings.viewImage).setOnMenuItemClickListener {
                        openImage?.invoke(url)
                        true
                    }
                    menu.add(WidgetsStrings.openInBrowser).setOnMenuItemClickListener {
                        openInSystemBrowser(context, url)
                        true
                    }
                    val saveImage = onSaveImage
                    val shareImage = onShareImage
                    menu.add(WidgetsStrings.saveImage).setOnMenuItemClickListener {
                        saveImage?.invoke(url)
                        true
                    }
                    menu.add(WidgetsStrings.shareImage).setOnMenuItemClickListener {
                        shareImage?.invoke(url)
                        true
                    }
                }
            }
        }
    }

    internal var onOpenImage: ((String) -> Unit)? = null
    internal var onSaveImage: ImageSaver? = null
    internal var onShareImage: ImageSharer? = null
    internal var onImageContextMenu: ((String, Offset) -> Unit)? = null
    private var lastPressPoint: Offset? = null

    var document: Document? = null
        private set
    private var articleLanguageTag: String? = null
    var darkTheme: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            evaluateJavascript("document.body?.classList.toggle('dark-theme', $value)", null)
        }
    var contentId: String? = null
    internal var htmlClickListener: ((Element) -> Unit)? = null
        private set
    var scrollToHeightCallback: ((Int, Int) -> Unit)? = null
    var onContentHeightCallback: ((Int) -> Unit)? = null
    var onPageStartedCallback: (() -> Unit)? = null
    var onDoubleTapCallback: (() -> Unit)? = null
    internal var onNavigateCallback: ((NavDestination) -> Unit)? = null
    private val doubleTapDetector by lazy {
        GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    onDoubleTapCallback?.invoke()
                    return false
                }
            },
        )
    }

    override fun showContextMenu(): Boolean = showImageContextMenu(lastPressPoint) || super.showContextMenu()

    override fun showContextMenu(x: Float, y: Float): Boolean = showImageContextMenu(Offset(x, y)) || super.showContextMenu(x, y)

    /** 仅接管自有图片动作，文字选区和系统 Assist 仍交给 WebView。 */
    private fun showImageContextMenu(localPoint: Offset?): Boolean {
        val show = onImageContextMenu ?: return false
        val result = hitTestResult
        if (result.type != HitTestResult.IMAGE_TYPE && result.type != HitTestResult.SRC_IMAGE_ANCHOR_TYPE) return false
        val image = document?.selectFirst("img[src='${result.extra}']")
        val url = image?.let { extractImageUrl(it::attr) }
            ?: result.extra?.takeIf { !it.startsWith("data") }
            ?: return false
        val location = IntArray(2)
        getLocationInWindow(location)
        val point = localPoint ?: Offset(width / 2f, height / 2f)
        show(url, Offset(location[0] + point.x, location[1] + point.y))
        return true
    }

    override fun scrollTo(x: Int, y: Int) {
        // 禁止 WebView 自己滚动，所有滚动都通过 scrollToHeightCallback 回调到 Compose 层处理
        super.scrollTo(0, 0)
    }

    /**
     * 在 WebView ，allow 父 View 拦截触摸事件，
     * 使 Compose 的 nestedScroll/overscroll 能接管所有的拖动。
     */
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) lastPressPoint = Offset(event.x, event.y)
        parent?.requestDisallowInterceptTouchEvent(false)
        doubleTapDetector.onTouchEvent(event)
        if (event.actionMasked == android.view.MotionEvent.ACTION_MOVE) {
            super.scrollTo(0, 0)
            return super.onTouchEvent(event)
        }
        return super.onTouchEvent(event)
    }

    override fun destroy() {
        removeJavascriptInterface("AndroidInterface")
        htmlClickListener = null
        document = null
        super.destroy()
    }

    // JS 接口运行在 WebView 的后台线程，只在主线程读取当前页面的回调。
    inner class JsInterface {
        @JavascriptInterface
        fun onElementClick(outerHtml: String?) {
            if (outerHtml.isNullOrBlank()) return
            val clicked = Ksoup
                .parseBodyFragment(outerHtml)
                .body()
                .children()
                .firstOrNull() ?: return
            post { if (isAttachedToWindow) htmlClickListener?.invoke(clicked) }
        }

        @JavascriptInterface
        fun scrollToHeight(y: Int, maxY: Int) {
            post { scrollToHeightCallback?.invoke(y, maxY) }
        }

        @JavascriptInterface
        fun onContentHeight(height: Int) {
            post { onContentHeightCallback?.invoke(height) }
        }
    }

    /**
     * 从 assets 文件夹加载 JavaScript 文件内容
     */
    internal fun loadJavaScriptFromAssets(fileName: String): String = try {
        context.assets.open(fileName).use { inputStream ->
            inputStream.bufferedReader().use { reader ->
                reader.readText()
            }
        }
    } catch (e: Exception) {
        Log.e("WebView-Assets", "Failed to load JavaScript file: $fileName", e)
        ""
    }

    /**
     * 注入高度上报脚本：立即上报一次，并在所有图片加载完成后再上报。
     * 使用 document.body.scrollHeight（不含 margin），通过 AndroidInterface.onContentHeight 回调。
     */
    fun injectContentHeightReporter() {
        if (onContentHeightCallback == null) return
        val js =
            """
            (function() {
                function report() {
                    if (!document.getElementById('end')) {
                        const div = document.createElement('div');
                        div.id = 'end';
                        document.body.appendChild(div);
                    }
                    const bottom = document.getElementById('end').getBoundingClientRect().bottom;
                    if (window.AndroidInterface && AndroidInterface.onContentHeight) {
                        AndroidInterface.onContentHeight(bottom);
                    }
                }
                report();
                // 图片加载完成后再上报一次（处理懒加载图片导致高度变化的情况）
                var imgs = document.querySelectorAll('img');
                if (imgs.length === 0) return;
                function onImgDone() {
                    report();
                }
                imgs.forEach(function(img) {
                    if (img.complete) { onImgDone(); }
                    else { img.addEventListener('load', onImgDone); img.addEventListener('error', onImgDone); }
                });
                setTimeout(report, 3000); // 3秒后强制上报一次，防止有些图片既不触发 load 也不触发 error
            })();
            """.trimIndent()
        evaluateJavascript(js, null)
    }

    fun loadZhihu(
        url: String,
        document: Document,
    ) {
        val languageTag = AppLocale.languageTag
        if (this.document === document) {
            if (articleLanguageTag != languageTag) {
                evaluateJavascript("document.querySelector('html[data-zhplus-reader]')?.setAttribute('lang', '$languageTag')", null)
                articleLanguageTag = languageTag
            }
            return
        }
        articleLanguageTag = languageTag
        val (fontSize, lineHeight, customFontName) = androidSettingsStore(context).readBatch {
            Triple(getInt(PREF_FONT_SIZE, 100), getInt(PREF_LINE_HEIGHT, 160), getStringOrNull("webviewCustomFontName"))
        }
        val customFontFile = java.io.File(context.filesDir, "custom_font")
        val customFontCss = if (customFontName != null && customFontFile.exists()) {
            val fontName = customFontName
            val format = if (fontName.endsWith(".otf", ignoreCase = true)) "opentype" else "truetype"
            "@font-face { font-family: 'ZhihuCustomFont'; src: url('https://zhihu-plus.internal/user-files/custom_font') format('$format'); }\n" +
                "body { font-family: 'ZhihuCustomFont', sans-serif; }"
        } else {
            ""
        }

        val bodyClass = if (darkTheme) " class=\"dark-theme\" " else ""

        loadDataWithBaseURL(
            url,
            """
            <html lang="$languageTag" data-zhplus-reader>
            <head>
            <link rel="stylesheet" href="https://zhihu-plus.internal/assets/stylesheet.css">
            <viewport content="width=device-width, initial-scale=1.0">
            </viewport>
            <style>
            body {
                font-size: $fontSize%;
                line-height: ${lineHeight / 100f};
            }
            $customFontCss
            </style>
            </head>
            <body $bodyClass>
            ${document.body().html()}
            </body>
            </html>
            """.trimIndent(),
            "text/html",
            "utf-8",
            null,
        )
        this.document = document
    }

    override fun startActionMode(callback: ActionMode.Callback): ActionMode? =
        super.startActionMode(CustomActionModeCallback(callback))

    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? =
        super.startActionMode(CustomActionModeCallback(callback), type)

    override fun startActionModeForChild(originalView: View, callback: ActionMode.Callback): ActionMode? =
        super.startActionModeForChild(originalView, CustomActionModeCallback(callback))

    override fun startActionModeForChild(originalView: View, callback: ActionMode.Callback, type: Int): ActionMode? =
        super.startActionModeForChild(originalView, CustomActionModeCallback(callback), type)

    class CustomActionModeCallback(
        private val originalCallback: ActionMode.Callback,
    ) : ActionMode.Callback2() {
        override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            val result = originalCallback.onPrepareActionMode(mode, menu)

            menu?.let {
                val size = it.size
                for (i in size - 1 downTo 0) {
                    val item = it.getItem(i)
                    val packageName = item.intent?.component?.packageName ?: return@let
                    if (isBlockedProcessTextPackage(packageName)) {
                        item.isVisible = false
                    }
                }
            }
            return result
        }

        override fun onCreateActionMode(p0: ActionMode?, p1: Menu?) =
            originalCallback.onCreateActionMode(p0, p1)

        override fun onActionItemClicked(p0: ActionMode?, p1: MenuItem?) =
            originalCallback.onActionItemClicked(p0, p1)

        override fun onDestroyActionMode(p0: ActionMode?) =
            originalCallback.onDestroyActionMode(p0)

        override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: Rect?) {
            if (originalCallback is ActionMode.Callback2) {
                originalCallback.onGetContentRect(mode, view, outRect)
            } else {
                super.onGetContentRect(mode, view, outRect)
            }
        }
    }
}
