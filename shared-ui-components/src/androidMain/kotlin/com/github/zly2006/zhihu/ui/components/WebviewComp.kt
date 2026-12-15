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

import android.view.ViewGroup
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
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.platform.androidSettingsStore
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.theme.LocalAppTheme
import com.github.zly2006.zhihu.ui.platform.openInSystemBrowser
import com.github.zly2006.zhihu.ui.platform.rememberImageSaver
import com.github.zly2006.zhihu.ui.platform.rememberImageSharer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun WebviewComp(
    modifier: Modifier = Modifier.wrapContentSize(),
    scrollState: ScrollState? = null,
    existingWebView: CustomWebView? = null,
    onDoubleTap: (() -> Unit)? = null,
    onPageFinished: ((String) -> Unit)? = null,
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
    val currentOnPageFinished by rememberUpdatedState(onPageFinished)
    val pageFinished: (String) -> Unit = remember { { url -> currentOnPageFinished?.invoke(url) } }
    val useHardwareAcceleration = remember(context) { androidSettingsStore(context).getBoolean("webviewHardwareAcceleration", true) }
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
                existingWebView.setupWebViewClient(pageFinished)
                existingWebView.darkTheme = darkTheme
                existingWebView
            } else {
                CustomWebView(ctx, pageFinished, useHardwareAcceleration, onNavigate, darkTheme)
            }
            FrameLayout(ctx).apply { addView(webView) }
        },
        update = { frameLayout ->
            val view = frameLayout.getChildAt(0) as? CustomWebView ?: run {
                frameLayout.removeAllViews()
                val newWebView = CustomWebView(frameLayout.context, pageFinished, useHardwareAcceleration, onNavigate, darkTheme)
                frameLayout.addView(newWebView)
                newWebView
            }
            view.onNavigateCallback = onNavigate
            view.onOpenImage = openImage
            view.onSaveImage = saveImage
            view.onShareImage = shareImage
            view.onImageContextMenu = if (miuix) showImageMenu else null
            view.darkTheme = darkTheme
            view.scrollToHeightCallback = scroll@{ elementY, maxY ->
                if (scrollState == null || maxY <= 0) return@scroll
                val range = scrollState.maxValue
                if (range == Int.MAX_VALUE) return@scroll
                // 长文中 CSS 坐标与像素滚动范围的乘积可能超过 Int。
                val target = elementY.coerceIn(0, maxY).toLong() * range / maxY
                coroutineScope.launch { scrollState.animateScrollTo(target.toInt()) }
            }
            view.onContentHeightCallback = { height -> contentHeightDp = height }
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
            view.scrollToHeightCallback = null
            view.onContentHeightCallback = null
            view.onPageStartedCallback = null
            view.onDoubleTapCallback = null
            frameLayout.removeView(view)
            if (existingWebView == null) {
                // 只释放当前正文，WebView 的资源缓存由整个应用共享。
                view.stopLoading()
                view.webChromeClient = null
                view.clearHistory()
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
