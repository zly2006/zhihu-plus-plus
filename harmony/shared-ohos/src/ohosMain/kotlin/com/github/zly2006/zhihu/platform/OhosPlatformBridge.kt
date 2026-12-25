@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.zly2006.zhihu.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.data.ohosAppDataDirectoryPath
import com.github.zly2006.zhihu.ui.components.AppNavigationItem
import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.locks.reentrantLock
import kotlinx.atomicfu.locks.withLock
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.cstr
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.io.RawSource
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

typealias OhosNativeEventCallback = CPointer<CFunction<(CPointer<ByteVar>, CPointer<ByteVar>) -> Unit>>

object OhosHostBridge {
    var appVersionName: String = "0.32.1"
    var resourceDirectoryPath: String? = null
    var onOpenUrl: ((String) -> Unit)? = null
    var onCopyText: ((String) -> Unit)? = null
    var onShowToast: ((String) -> Unit)? = null

    private val eventLock = reentrantLock()
    private var nativeEventCallback: OhosNativeEventCallback? = null

    private val nextRequestId = atomic(1)
    private val pendingFilePickers = mutableMapOf<Int, (() -> Pair<String, RawSource>) -> Unit>()
    private val pendingQrScans = mutableMapOf<Int, (String?) -> Unit>()

    internal fun setNativeEventCallback(callback: OhosNativeEventCallback?) {
        eventLock.withLock {
            nativeEventCallback = callback
        }
    }

    fun hasNativeEventCallback(): Boolean = eventLock.withLock { nativeEventCallback != null }

    fun emit(action: String, payload: JsonObject = buildJsonObject {}): Boolean {
        val cb = eventLock.withLock { nativeEventCallback } ?: return false
        val json = payload.toString()
        memScoped {
            cb.invoke(action.cstr.ptr, json.cstr.ptr)
        }
        return true
    }

    fun openUrl(url: String, mode: String = "external") {
        val handled = emit(
            "open_url",
            buildJsonObject {
                put("url", url)
                put("mode", mode)
            },
        )
        if (!handled) {
            onOpenUrl?.invoke(url) ?: println("[OhosOpenUrl][$mode] $url")
        }
    }

    fun copyText(text: String) {
        val handled = emit("copy_text", buildJsonObject { put("text", text) })
        if (!handled) {
            onCopyText?.invoke(text) ?: println("[OhosClipboard] $text")
        }
    }

    fun showToast(message: String) {
        val handled = emit("show_toast", buildJsonObject { put("message", message) })
        if (!handled) {
            onShowToast?.invoke(message) ?: println("[OhosToast] $message")
        }
    }

    fun triggerHaptic(kind: String = "light") {
        emit("haptic", buildJsonObject { put("kind", kind) })
    }

    fun syncSystemBarDarkTheme(isDark: Boolean) {
        emit("system_bar", buildJsonObject { put("isDark", isDark) })
    }

    fun syncImmersiveMode(immersive: Boolean) {
        emit("immersive_mode", buildJsonObject { put("immersive", immersive) })
    }

    fun shareTextOrUrl(title: String, text: String): Boolean = emit(
        "share",
        buildJsonObject {
            put("kind", "text")
            put("title", title)
            put("text", text)
        },
    )

    fun saveImageToGallery(filePath: String): Boolean = emit(
        "save_image",
        buildJsonObject {
            put("filePath", filePath)
        },
    )

    fun saveDocument(fileName: String, mimeType: String, filePath: String): Boolean = emit(
        "save_document",
        buildJsonObject {
            put("fileName", fileName)
            put("mimeType", mimeType)
            put("filePath", filePath)
        },
    )

    fun startTts(title: String, text: String): Boolean = emit(
        "tts_start",
        buildJsonObject {
            put("title", title)
            put("text", text)
        },
    )

    fun stopTts(): Boolean = emit("tts_stop")

    fun playVideo(url: String, title: String = ""): Boolean = emit(
        "video_play",
        buildJsonObject {
            put("url", url)
            put("title", title)
        },
    )

    fun requestFilePicker(
        title: String,
        mimeTypes: List<String>,
        extensions: List<String>,
        onPicked: (() -> Pair<String, RawSource>) -> Unit,
    ): Boolean {
        val requestId = nextRequestId.getAndIncrement()
        eventLock.withLock {
            pendingFilePickers[requestId] = onPicked
        }
        val sent = emit(
            "pick_file",
            buildJsonObject {
                put("requestId", requestId)
                put("title", title)
                put("mimeTypes", buildJsonArray { mimeTypes.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                put("extensions", buildJsonArray { extensions.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            },
        )
        if (!sent) {
            eventLock.withLock { pendingFilePickers.remove(requestId) }
        }
        return sent
    }

    internal fun deliverPickedFile(requestId: Int, fileName: String, sandboxFilePath: String) {
        val callback = eventLock.withLock { pendingFilePickers.remove(requestId) } ?: return
        if (sandboxFilePath.isBlank()) return
        val path = Path(sandboxFilePath)
        if (!SystemFileSystem.exists(path)) return
        val resolvedName = fileName.ifBlank { sandboxFilePath.substringAfterLast('/') }
        callback {
            resolvedName to SystemFileSystem.source(path)
        }
    }

    fun requestQrScan(onScanned: (String?) -> Unit): Boolean {
        val requestId = nextRequestId.getAndIncrement()
        eventLock.withLock {
            pendingQrScans[requestId] = onScanned
        }
        val sent = emit("qr_scan", buildJsonObject { put("requestId", requestId) })
        if (!sent) {
            eventLock.withLock { pendingQrScans.remove(requestId) }
        }
        return sent
    }

    internal fun deliverQrScanResult(requestId: Int, content: String) {
        val callback = eventLock.withLock { pendingQrScans.remove(requestId) } ?: return
        callback(content.takeIf { it.isNotBlank() })
    }

    fun emitMaterialModeSync(modeKey: String) {
        emit("material_mode_sync", buildJsonObject { put("mode", modeKey) })
    }

    fun emitMainTabsSync(
        visible: Boolean,
        tabs: List<Pair<String, String>>,
        selectedIndex: Int,
    ) {
        emit(
            "main_tabs_sync",
            buildJsonObject {
                put("visible", visible)
                put("selectedIndex", selectedIndex)
                put(
                    "tabs",
                    buildJsonArray {
                        tabs.forEach { (tag, label) ->
                            add(
                                buildJsonObject {
                                    put("tag", tag)
                                    put("label", label)
                                },
                            )
                        }
                    },
                )
            },
        )
    }
}

object OhosNativeBottomBarRegistry {
    private val lock = reentrantLock()
    private var currentItems: List<AppNavigationItem> = emptyList()

    fun update(items: List<AppNavigationItem>, selectedIndex: Int) {
        lock.withLock {
            currentItems = items
        }
        OhosHostBridge.emitMainTabsSync(
            visible = items.isNotEmpty(),
            tabs = items.map { it.tag to it.label },
            selectedIndex = selectedIndex,
        )
    }

    fun hide() {
        lock.withLock {
            currentItems = emptyList()
        }
        OhosHostBridge.emitMainTabsSync(
            visible = false,
            tabs = emptyList(),
            selectedIndex = 0,
        )
    }

    fun selectTab(index: Int) {
        val target = lock.withLock { currentItems.getOrNull(index) } ?: return
        target.onClick()
    }
}

object OhosDeepLinkChannel {
    val links = MutableSharedFlow<String>(
        replay = 1,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    fun offer(url: String) {
        if (url.isNotBlank()) {
            links.tryEmit(url)
        }
    }
}

object OhosBackPressRegistry {
    private val lock = reentrantLock()
    private var handler: (() -> Boolean)? = null

    fun register(onBack: () -> Boolean) {
        lock.withLock { handler = onBack }
    }

    fun clear() {
        lock.withLock { handler = null }
    }

    fun dispatch(): Boolean = lock.withLock { handler }?.invoke() ?: false
}

internal actual val nativeIsDesktop: Boolean = false

internal actual val nativeAppVersionName: String
    get() = OhosHostBridge.appVersionName

actual val platformName: String = "HarmonyOS"

actual val isAigcVoteSupported: Boolean = false

internal actual val platformBottomBarItemLimit: Int? = 5

internal actual fun copyNativePlainText(text: String) {
    OhosHostBridge.copyText(text)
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
            OhosHostBridge.openUrl(url, mode = "external")
        }
    }
}

@Composable
actual fun rememberWebViewUrlOpener(): WebViewUrlOpener = remember {
    object : WebViewUrlOpener {
        override fun invoke(url: String) {
            OhosHostBridge.openUrl(url, mode = "webview")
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
            OhosHostBridge.showToast(message)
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
    return remember(messages, title, mimeTypes, extensions, onPicked) {
        {
            if (!OhosHostBridge.requestFilePicker(title, mimeTypes, extensions, onPicked)) {
                messages.showShortMessage("当前运行环境尚未接入 HarmonyOS 文件选择器桥接")
            }
        }
    }
}
