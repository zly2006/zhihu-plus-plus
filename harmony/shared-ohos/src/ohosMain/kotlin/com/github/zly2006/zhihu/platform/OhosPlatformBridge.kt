package com.github.zly2006.zhihu.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.data.ohosAppDataDirectoryPath
import kotlinx.io.RawSource

object OhosHostBridge {
    var appVersionName: String = "0.32.1"
    var resourceDirectoryPath: String? = null
    var onOpenUrl: ((String) -> Unit)? = null
    var onCopyText: ((String) -> Unit)? = null
    var onShowToast: ((String) -> Unit)? = null
}

internal actual val nativeIsDesktop: Boolean = false

internal actual val nativeAppVersionName: String
    get() = OhosHostBridge.appVersionName

actual val platformName: String = "HarmonyOS"

actual val isAigcVoteSupported: Boolean = false

internal actual val platformBottomBarItemLimit: Int? = 5

internal actual fun copyNativePlainText(text: String) {
    OhosHostBridge.onCopyText?.invoke(text) ?: println("[OhosClipboard] $text")
}

internal actual fun nativeAccountFilePath(): String = "${nativeAppPrivateDirectoryPath()}/account.json"

internal actual fun nativeAppPrivateDirectoryPath(): String = ohosAppDataDirectoryPath()

internal actual fun nativeDownloadsDirectoryPath(): String = "${nativeAppPrivateDirectoryPath()}/Downloads"

internal actual fun nativeBundledResourcePath(relativePath: String): String? =
    OhosHostBridge.resourceDirectoryPath?.let { "$it/$relativePath" }

@Composable
actual fun rememberExternalUrlOpener(): ExternalUrlOpener = remember {
    object : ExternalUrlOpener {
        override fun invoke(url: String) {
            OhosHostBridge.onOpenUrl?.invoke(url) ?: println("[OhosOpenUrl] $url")
        }
    }
}

@Composable
actual fun rememberWebViewUrlOpener(): WebViewUrlOpener = remember {
    object : WebViewUrlOpener {
        override fun invoke(url: String) {
            OhosHostBridge.onOpenUrl?.invoke(url) ?: println("[OhosOpenWebView] $url")
        }
    }
}

@Composable
actual fun rememberImageGalleryOpener(): ImageGalleryOpener {
    val openExternalUrl = rememberExternalUrlOpener()
    return remember(openExternalUrl) {
        object : ImageGalleryOpener {
            override fun invoke(urls: List<String>, initialIndex: Int) {
                if (urls.isNotEmpty()) {
                    openExternalUrl(urls[initialIndex.coerceIn(0, urls.lastIndex)])
                }
            }
        }
    }
}

@Composable
actual fun rememberUserMessageSink(): UserMessageSink = remember {
    object : UserMessageSink {
        override fun showShortMessage(message: String) {
            OhosHostBridge.onShowToast?.invoke(message) ?: println("[OhosToast] $message")
        }
    }
}

@Composable
internal actual fun rememberFilePicker(
    title: String,
    mimeTypes: List<String>,
    extensions: List<String>,
    onPicked: (() -> Pair<String, RawSource>) -> Unit,
): () -> Unit {
    val messages = rememberUserMessageSink()
    return remember(messages, title) {
        { messages.showShortMessage("HarmonyOS 文件选择器尚未接入 ArkTS 桥接") }
    }
}
