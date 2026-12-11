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

@file:Suppress("unused")

package com.github.zly2006.zhihu.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.util.AttributeSet
import android.util.Log
import android.view.ActionMode
import android.view.GestureDetector
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.size
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.webkit.WebResourceErrorCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element
import com.github.zly2006.zhihu.account.androidZhihuAccountStore
import com.github.zly2006.zhihu.account.webViewFailureObserver
import com.github.zly2006.zhihu.data.AccountData
import com.github.zly2006.zhihu.data.fetchHighestQualityZhihuVideoUrl
import com.github.zly2006.zhihu.i18n.AppLocale
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Video
import com.github.zly2006.zhihu.navigation.resolveNavigationUrl
import com.github.zly2006.zhihu.platform.androidSettingsStore
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.androidUserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppTheme
import com.github.zly2006.zhihu.ui.platform.ImageSaver
import com.github.zly2006.zhihu.ui.platform.ImageSharer
import com.github.zly2006.zhihu.ui.platform.isBlockedProcessTextPackage
import com.github.zly2006.zhihu.ui.platform.openInSystemBrowser
import com.github.zly2006.zhihu.ui.platform.rememberImageSaver
import com.github.zly2006.zhihu.ui.platform.rememberImageSharer
import com.github.zly2006.zhihu.ui.subscreens.PREF_FONT_SIZE
import com.github.zly2006.zhihu.ui.subscreens.PREF_LINE_HEIGHT
import com.github.zly2006.zhihu.util.extractImageUrl
import com.github.zly2006.zhihu.util.signFetchRequest
import io.ktor.client.HttpClient
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val MAIN_ACTIVITY_CLASS = "com.github.zly2006.zhihu.MainActivity"

private fun WebView.navigateInMainActivity(destination: NavDestination, fallbackUri: android.net.Uri) {
    if (this is CustomWebView) {
        onNavigateCallback?.invoke(destination)
        return
    }
    val intent = Intent(Intent.ACTION_VIEW, fallbackUri).setClassName(context, MAIN_ACTIVITY_CLASS)
    context.startActivity(intent)
}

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

    /** 完成 WebView 的内容显示配置后调用 [onLoad]。 */
    constructor(
        context: Context,
        onLoad: (CustomWebView) -> Unit,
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
        this.setupUpWebviewClient {
        }
        htmlClickListener = { clicked ->
            if (clicked.tagName() == "img") {
                val url = extractImageUrl(clicked::attr)
                if (url != null) {
                    onOpenImage?.invoke(url)
                }
            } else if (clicked.tagName() == "a" && clicked.hasClass("video-box")) {
                val videoId = clicked.attr("data-lens-id")
                onNavigateCallback?.invoke(Video(videoId.toLong()))
            }
        }
        addJavascriptInterface(JsInterface(), "AndroidInterface")
        @Suppress("SetJavaScriptEnabled")
        settings.javaScriptEnabled = true
        onLoad(this)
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

    // JavaScript 接口类
    inner class JsInterface {
        @JavascriptInterface
        fun onElementClick(outerHtml: String) {
            val clicked = Ksoup.parse(outerHtml).body().child(0)
            findViewTreeLifecycleOwner()?.lifecycleScope?.launch {
                htmlClickListener?.invoke(clicked)
            }
        }

        @JavascriptInterface
        fun scrollToHeight(y: Int, maxY: Int) {
            scrollToHeightCallback?.invoke(y, maxY)
        }

        @JavascriptInterface
        fun onContentHeight(height: Int) {
            onContentHeightCallback?.invoke(height)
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
        additionalStyle: String = "",
    ) {
        val languageTag = AppLocale.languageTag
        if (this.document?.html() == document.html()) {
            if (articleLanguageTag != languageTag) {
                evaluateJavascript("document.querySelector('html[data-zhplus-reader]')?.setAttribute('lang', '$languageTag')", null)
                articleLanguageTag = languageTag
            }
            return
        }
        articleLanguageTag = languageTag
        Log.i("CustomWebView", "Loading content for URL: $url with document title: ${document.title()}")
        val settings = androidSettingsStore(context)
        val fontSize = settings.getInt(PREF_FONT_SIZE, 100)
        val lineHeight = settings.getInt(PREF_LINE_HEIGHT, 160)
        val customFontFile = java.io.File(context.filesDir, "custom_font")
        val customFontName = settings.getStringOrNull("webviewCustomFontName")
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
            ${additionalStyle.replace("\n", "")}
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

    fun loadZhihu(
        url: String,
        bodyHtml: String,
        title: String,
        additionalStyle: String = "",
    ) {
        loadZhihu(
            url = url,
            document = Ksoup.parse(bodyHtml).apply {
                title(title)
            },
            additionalStyle = additionalStyle,
        )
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

@Composable
fun WebviewComp(
    modifier: Modifier = Modifier.wrapContentSize(),
    scrollState: ScrollState? = null,
    existingWebView: CustomWebView? = null,
    onDoubleTap: (() -> Unit)? = null,
    onLoad: (CustomWebView) -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val accountClient = rememberZhihuAccountStore().client
    val saveImage = rememberImageSaver(accountClient)
    val shareImage = rememberImageSharer(accountClient)
    val openImage: (String) -> Unit = remember(context, accountClient) {
        { url -> OpenImageDialog(context, accountClient, url).show() }
    }
    val darkTheme = LocalAppTheme.current.isDarkTheme
    val currentOnNavigate = rememberUpdatedState(LocalNavigator.current.onNavigate)
    val onNavigate = remember { { destination: NavDestination -> currentOnNavigate.value(destination) } }
    val useHardwareAcceleration = androidSettingsStore(context).getBoolean("webviewHardwareAcceleration", true)
    val miuix = settingSkinIsMiuix()
    var imageMenu by remember { mutableStateOf<Pair<String, Offset>?>(null) }
    val showImageMenu: (String, Offset) -> Unit = remember { { url, point -> imageMenu = url to point } }
    DisposableEffect(miuix) { onDispose { imageMenu = null } }
    // JS 上报的内容高度（CSS 像素 = dp，WebView viewport 默认 1 CSS px = 1 dp）；
    // 0 表示尚未收到上报（等待 onPageFinished），此时用 wrapContentSize 避免撑满未知高度
    var contentHeightDp by remember { mutableIntStateOf(0) }

    AndroidView(
        factory = { ctx ->
            val webView = if (existingWebView != null) {
                (existingWebView.parent as? ViewGroup)?.removeView(existingWebView)
                existingWebView.onNavigateCallback = onNavigate
                existingWebView.darkTheme = darkTheme
                existingWebView
            } else {
                CustomWebView(ctx, onLoad, useHardwareAcceleration, onNavigate, darkTheme)
            }
            FrameLayout(ctx).apply { addView(webView) }
        },
        update = { frameLayout ->
            val view = frameLayout.getChildAt(0) as? CustomWebView ?: run {
                frameLayout.removeAllViews()
                val newWebView = CustomWebView(frameLayout.context, onLoad, useHardwareAcceleration, onNavigate, darkTheme)
                frameLayout.addView(newWebView)
                newWebView
            }
            view.onNavigateCallback = onNavigate
            view.onOpenImage = openImage
            view.onSaveImage = saveImage
            view.onShareImage = shareImage
            view.onImageContextMenu = if (miuix) showImageMenu else null
            view.darkTheme = darkTheme
            if (scrollState != null) {
                view.scrollToHeightCallback = { elementY, maxY ->
                    coroutineScope.launch {
                        scrollState.animateScrollTo(elementY * scrollState.maxValue / maxY)
                    }
                }
            }
            view.onContentHeightCallback = { height ->
                coroutineScope.launch(Dispatchers.Main) { contentHeightDp = height }
            }
            view.onPageStartedCallback = {
                coroutineScope.launch(Dispatchers.Main) {
                    contentHeightDp = 0
                    imageMenu = null
                }
            }
            view.onDoubleTapCallback = onDoubleTap
            onLoad(view)
        },
        modifier = if (contentHeightDp > 0) {
            modifier.height(contentHeightDp.dp)
        } else {
            modifier
        },
        onRelease = { frameLayout ->
            val view = frameLayout.getChildAt(0) as? CustomWebView ?: return@AndroidView
            if (view.onNavigateCallback === onNavigate) view.onNavigateCallback = null
            if (view.onOpenImage === openImage) view.onOpenImage = null
            if (view.onSaveImage === saveImage) view.onSaveImage = null
            if (view.onShareImage === shareImage) view.onShareImage = null
            if (view.onImageContextMenu === showImageMenu) view.onImageContextMenu = null
            if (existingWebView != null) {
                (view.parent as? ViewGroup)?.removeView(view)
            } else {
                view.stopLoading()
                view.webChromeClient = null
                view.clearHistory()
                view.clearCache(true)
                view.destroy()
            }
        },
    )
    val selectedImage = imageMenu
    if (miuix && selectedImage != null) {
        val (url, point) = selectedImage
        AppImageContextMenu(
            expanded = true,
            onDismissRequest = { imageMenu = null },
            windowImageBounds = null,
            windowPressPoint = point,
            modifier = Modifier.testTag("webview_image_context_menu"),
        ) {
            AppDropdownMenuItem(
                text = { Text(WidgetsStrings.viewImage) },
                onClick = {
                    imageMenu = null
                    openImage(url)
                },
            )
            AppDropdownMenuItem(
                text = { Text(WidgetsStrings.openInBrowser) },
                onClick = {
                    imageMenu = null
                    openInSystemBrowser(context, url)
                },
            )
            AppDropdownMenuItem(
                text = { Text(WidgetsStrings.saveImage) },
                onClick = {
                    imageMenu = null
                    saveImage(url)
                },
            )
            AppDropdownMenuItem(
                text = { Text(WidgetsStrings.shareImage) },
                onClick = {
                    imageMenu = null
                    shareImage(url)
                },
            )
        }
    }
}

private class UserFilesPathHandler(
    private val context: Context,
) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        // 网页只能访问自定义字体，其他应用私有文件必须保持不可访问。
        if (path != "custom_font") return null
        val file = java.io.File(context.filesDir, "custom_font")
        if (!file.isFile || file.canonicalFile != java.io.File(context.filesDir.canonicalFile, "custom_font")) return null
        val fontName = androidSettingsStore(context).getString("webviewCustomFontName", "")
        val mimeType = if (fontName.endsWith(".otf", ignoreCase = true)) "font/otf" else "font/ttf"
        return WebResourceResponse(
            mimeType,
            null,
            200,
            "OK",
            mapOf("Access-Control-Allow-Origin" to "*"),
            file.inputStream(),
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
fun WebView.setupUpWebviewClient(onPageFinished: ((String) -> Unit)? = null) {
    setBackgroundColor(Color.TRANSPARENT)
    settings.javaScriptEnabled = true
    val context = this.context
    val account = androidZhihuAccountStore(context).client
    val observeHttpFailure = account.webViewFailureObserver()
    val assetLoader = WebViewAssetLoader
        .Builder()
        .setDomain("zhihu-plus.internal")
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .addPathHandler("/user-files/", UserFilesPathHandler(context))
        .build()

    // 设置WebChromeClient来监控控制台消息和加载进度
    this.webChromeClient = object : WebChromeClient() {
        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
            consoleMessage?.let { msg ->
                val logLevel = when (msg.messageLevel()) {
                    ConsoleMessage.MessageLevel.ERROR -> Log.ERROR
                    ConsoleMessage.MessageLevel.WARNING -> Log.WARN
                    ConsoleMessage.MessageLevel.DEBUG -> Log.DEBUG
                    else -> Log.INFO
                }
                Log.println(logLevel, "WebView-Console", "${msg.sourceId()}:${msg.lineNumber()} - ${msg.message()}")
            }
            return true
        }

        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            super.onProgressChanged(view, newProgress)
            Log.d("WebView-Progress", "Page loading progress: $newProgress%")
        }
    }

    this.webViewClient = object : WebViewClientCompat() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val url = request.url.toString()

            // 记录所有资源请求
            Log.d("WebView-Resource", "Requesting: $url")

            // 特别记录图片请求
            if (url.contains(".jpg", true) ||
                url.contains(".jpeg", true) ||
                url.contains(".png", true) ||
                url.contains(".gif", true) ||
                url.contains(".webp", true) ||
                url.contains(".svg", true)
            ) {
                Log.i("WebView-Image", "Loading image: $url")
            }

            return assetLoader.shouldInterceptRequest(request.url)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceErrorCompat) {
            super.onReceivedError(view, request, error)
            val url = request.url.toString()
            val errorDescription = "${error.errorCode}: ${error.description}"

            // 记录资源加载错误
            Log.e("WebView-Error", "Failed to load resource: $url - $errorDescription")

            // 特别记录图片加载失败
            if (url.contains(".jpg", true) ||
                url.contains(".jpeg", true) ||
                url.contains(".png", true) ||
                url.contains(".gif", true) ||
                url.contains(".webp", true) ||
                url.contains(".svg", true)
            ) {
                Log.e("WebView-Image-Error", "Failed to load image: $url - $errorDescription")
            }
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
            super.onReceivedHttpError(view, request, errorResponse)
            observeHttpFailure(request, errorResponse)
            val url = request.url.toString()
            val statusCode = errorResponse.statusCode
            val reasonPhrase = errorResponse.reasonPhrase ?: "unknown"

            // 记录HTTP错误
            Log.e("WebView-HTTP-Error", "HTTP error for: $url - $statusCode $reasonPhrase")

            // 特别记录图片HTTP错误
            if (url.contains(".jpg", true) ||
                url.contains(".jpeg", true) ||
                url.contains(".png", true) ||
                url.contains(".gif", true) ||
                url.contains(".webp", true) ||
                url.contains(".svg", true)
            ) {
                Log.e("WebView-Image-HTTP-Error", "Image HTTP error: $url - $statusCode $reasonPhrase")
            }
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            // 正文带有 JS 接口；远程页面交给独立网页宿主，子框架不触发应用导航。
            if (!request.isForMainFrame) return true
            val uri = request.url
            val destination = resolveNavigationUrl(uri.toString())
            if (destination != null) {
                view.navigateInMainActivity(destination, uri)
            } else if (request.hasGesture()) {
                val action = when (uri.scheme?.lowercase()) {
                    "mailto", "sms" -> Intent.ACTION_SENDTO
                    "tel" -> Intent.ACTION_DIAL
                    else -> return true
                }
                runCatching { context.startActivity(Intent(action, uri)) }
                    .onFailure { androidUserMessageSink(context).showShortMessage(WidgetsStrings.noLinkHandler) }
            }
            return true
        }

        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
            super.onPageStarted(view, url, favicon)
            if (view is CustomWebView) view.onPageStartedCallback?.invoke()
        }

        override fun onPageFinished(view: WebView, url: String) {
            super.onPageFinished(view, url)
            Log.i("WebView-Page", "Page finished loading: $url")

            if (view is CustomWebView) {
                if (view.htmlClickListener != null) {
                    val clickListenerScript = view.loadJavaScriptFromAssets("click-listener.js")
                    if (clickListenerScript.isNotEmpty()) {
                        view.evaluateJavascript(clickListenerScript, null)
                    }
                }
                val footnoteScript = view.loadJavaScriptFromAssets("footnotes.js")
                if (footnoteScript.isNotEmpty()) {
                    view.evaluateJavascript(footnoteScript, null)
                }
                view.evaluateJavascript(
                    if (view.darkTheme) {
                        "document.body.classList.add('dark-theme');"
                    } else {
                        "document.body.classList.remove('dark-theme');"
                    },
                    null,
                )
                view.injectContentHeightReporter()
            }

            onPageFinished?.invoke(url)
        }
    }
}
