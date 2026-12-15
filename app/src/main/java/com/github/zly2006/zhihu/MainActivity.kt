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

package com.github.zly2006.zhihu

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.lifecycleScope
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.NetworkClient
import coil3.network.NetworkFetcher
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.ktor3.asNetworkClient
import coil3.request.crossfade
import com.github.zly2006.zhihu.account.AndroidZhihuAccountOwner
import com.github.zly2006.zhihu.account.InvalidRefreshTokenException
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.account.androidZhihuAccountStore
import com.github.zly2006.zhihu.account.createAndroidAccountStore
import com.github.zly2006.zhihu.data.AccountData
import com.github.zly2006.zhihu.data.isZhihuRequestHost
import com.github.zly2006.zhihu.data.redactDiagnosticText
import com.github.zly2006.zhihu.data.resolveVideoPlaybackUrl
import com.github.zly2006.zhihu.i18n.AppLocale
import com.github.zly2006.zhihu.i18n.HostStrings
import com.github.zly2006.zhihu.navigation.AndroidArticleNavigationHandoff
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.Video
import com.github.zly2006.zhihu.navigation.WebPage
import com.github.zly2006.zhihu.navigation.resolveContent
import com.github.zly2006.zhihu.navigation.resolveNavigationUrl
import com.github.zly2006.zhihu.nlp.KeywordWeightExtractor
import com.github.zly2006.zhihu.nlp.NLPService
import com.github.zly2006.zhihu.nlp.NlpServiceKeywordSemanticMatcher
import com.github.zly2006.zhihu.nlp.SentenceEmbeddingManager
import com.github.zly2006.zhihu.notification.androidSystemNotifications
import com.github.zly2006.zhihu.platform.androidSettingsStore
import com.github.zly2006.zhihu.platform.applySavedAppLanguage
import com.github.zly2006.zhihu.reading.ContentReadingService
import com.github.zly2006.zhihu.runtime.account.LocalZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.AndroidWindowMessageSink
import com.github.zly2006.zhihu.runtime.platform.clearShareImageCache
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.runtime.storage.filter.getContentFilterDatabase
import com.github.zly2006.zhihu.theme.THEME_STYLE_PREFERENCE_KEY
import com.github.zly2006.zhihu.theme.ThemeStyle
import com.github.zly2006.zhihu.theme.ZhihuTheme
import com.github.zly2006.zhihu.ui.AndroidZhihuMain
import com.github.zly2006.zhihu.ui.ZhihuMainNavigationCoordinator
import com.github.zly2006.zhihu.ui.ZhihuMainTabsState
import com.github.zly2006.zhihu.ui.components.AppHostlessAlertDialog
import com.github.zly2006.zhihu.ui.components.AppStartupSplash
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.LocalPageTurnDispatcher
import com.github.zly2006.zhihu.ui.components.PageTurnCommand
import com.github.zly2006.zhihu.ui.components.PageTurnDispatcher
import com.github.zly2006.zhihu.ui.components.PageTurnFab
import com.github.zly2006.zhihu.ui.components.WindowUserMessageHost
import com.github.zly2006.zhihu.ui.navigation.AppNavHost
import com.github.zly2006.zhihu.ui.navigation.rememberAppNavHost
import com.github.zly2006.zhihu.ui.rememberZhihuMainTabsState
import com.github.zly2006.zhihu.ui.subscreens.PREF_VOLUME_KEY_PAGE_TURN
import com.github.zly2006.zhihu.updater.UpdateManager
import com.github.zly2006.zhihu.util.ContinuousUsageReminderManager
import com.github.zly2006.zhihu.util.EmojiManager
import com.github.zly2006.zhihu.util.PowerSaveModeCompat
import com.github.zly2006.zhihu.util.clipboardManager
import com.github.zly2006.zhihu.util.enableEdgeToEdgeCompat
import com.github.zly2006.zhihu.util.telemetry
import com.github.zly2006.zhihu.viewmodel.filter.androidKeywordSemanticMatcher
import com.github.zly2006.zhihu.viewmodel.filter.androidKeywordWeightExtractor
import io.ktor.client.HttpClient
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Coil 从 applicationContext 读取 factory，确保首次图片请求早于 Activity 创建时也使用应用配置。 */
open class ZhihuApplication :
    Application(),
    SingletonImageLoader.Factory,
    AndroidZhihuAccountOwner {
    override val zhihuAccountStore by lazy { createAndroidAccountStore(this) }
    private val publicImageClient by lazy { HttpClient().asNetworkClient() }

    override fun onCreate() {
        super.onCreate()
        val settings = androidSettingsStore(this)
        applySavedAppLanguage(settings)
        val processName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            getSystemService(ActivityManager::class.java)?.runningAppProcesses?.firstOrNull { it.pid == Process.myPid() }?.processName
        }
        if (processName != applicationInfo.processName) return
        // 首次升级延续旧版选中的 Miuix；之后只认新设置，不覆盖手动换肤。
        if (settings.getStringOrNull(THEME_STYLE_PREFERENCE_KEY) == null && settings.getStringOrNull("ui_style") == "miuix") {
            settings.putString(THEME_STYLE_PREFERENCE_KEY, ThemeStyle.MIUIX.name)
        }
        val fatalErrors = FatalErrorHandler(this)
        registerActivityLifecycleCallbacks(fatalErrors)
        Thread.setDefaultUncaughtExceptionHandler(fatalErrors)
        androidSystemNotifications(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLocale.refreshSystemLanguage()
    }

    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: Context): ImageLoader {
        val applicationContext = context.applicationContext
        return ImageLoader
            .Builder(applicationContext)
            .crossfade(true)
            .components {
                add(
                    NetworkFetcher.Factory(networkClient = {
                        object : NetworkClient {
                            override suspend fun <T> executeRequest(request: NetworkRequest, block: suspend (NetworkResponse) -> T): T {
                                val network = if (isZhihuRequestHost(Url(request.url).host)) {
                                    androidZhihuAccountStore(applicationContext)
                                        .client
                                        .httpClient(useCookies = false)
                                        .asNetworkClient()
                                } else {
                                    publicImageClient
                                }
                                return network.executeRequest(request, block)
                            }
                        }
                    }),
                )
            }.memoryCache {
                MemoryCache
                    .Builder()
                    .maxSizePercent(applicationContext, 0.25)
                    .build()
            }.diskCache {
                DiskCache
                    .Builder()
                    .directory(applicationContext.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(50L * 1024 * 1024)
                    .build()
            }.build()
    }
}

private const val UNSUPPORTED_LINK_URL_KEY = "unsupported_link_url"

class MainActivity : ComponentActivity() {
    private var pendingClipboardCheck = false
    private val unsupportedLinkUrl = mutableStateOf<String?>(null)

    private data class VideoLaunch(
        val owner: ZhihuAccountClient,
        val mainEntry: String?,
        val sourceEntry: String,
        val videoId: Long,
    )

    private var pendingVideo: VideoLaunch? = null
    private var videoJob: Job? = null

    /** 主栈持有页面访问 ID，与详情栏栈独立。 */
    lateinit var navHost: AppNavHost
    lateinit var tabsState: ZhihuMainTabsState
        internal set
    private lateinit var continuousUsageReminderManager: ContinuousUsageReminderManager
    private val pageTurnDispatcher = PageTurnDispatcher()
    private val userMessages by lazy { AndroidWindowMessageSink(applicationContext) }
    private val navigationCoordinator = ZhihuMainNavigationCoordinator(
        mainHost = { navHost },
        tabs = { tabsState },
        showMessage = { userMessages.showShortMessage(it) },
        openVideo = ::openVideo,
    )

    /** 详情栏和主栈都可能发起播放。只允许原页面、原账号的最后一次选择打开播放器。 */
    private fun openVideo(source: AppNavHost, video: Video, contentId: String, contentType: String) {
        val entry = source.topEntryId ?: return
        val owner = androidZhihuAccountStore(this).client
        val request = VideoLaunch(owner, navHost.topEntryId, entry, video.id)
        if (pendingVideo == request && videoJob?.isActive == true) return
        videoJob?.cancel()
        pendingVideo = request
        videoJob = lifecycleScope.launch {
            val url = try {
                owner.resolveVideoPlaybackUrl(video, contentId, contentType)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            } finally {
                if (pendingVideo === request) pendingVideo = null
            }
            ensureActive()
            if (!owner.isCurrent || isFinishing || source.topEntryId != entry || navHost.topEntryId != request.mainEntry) return@launch
            if (url == null) {
                userMessages.showShortMessage(HostStrings.videoLinkFailed)
                return@launch
            }
            startActivity(
                Intent(this@MainActivity, VideoPlayerActivity::class.java).apply {
                    putExtra("video_url", url)
                    putExtra("video_id", video.id)
                },
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setOnExitAnimationListener { it.remove() }
        enableEdgeToEdgeCompat()
        super.onCreate(savedInstanceState)
        unsupportedLinkUrl.value = savedInstanceState?.getString(UNSUPPORTED_LINK_URL_KEY)
        if (savedInstanceState == null) {
            lifecycleScope.launch(Dispatchers.IO) { clearShareImageCache(applicationContext) }
        }
        continuousUsageReminderManager = ContinuousUsageReminderManager(this)
        AccountData.loadData(this)
        androidKeywordSemanticMatcher = NlpServiceKeywordSemanticMatcher
        androidKeywordWeightExtractor = KeywordWeightExtractor { text, topN ->
            NLPService.extractKeywordsWithWeight(text, topN)
        }
        getContentFilterDatabase()

        val settings = androidSettingsStore(this)
        val lastLaunchTimestamp = settings.getLong(KEY_LAST_LAUNCH_TIMESTAMP, 0L)
        val now = System.currentTimeMillis()
        val accountClient = androidZhihuAccountStore(this).client
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                accountClient.refreshCredentials()
            } catch (_: InvalidRefreshTokenException) {
                // 原账号的失效弹窗已接收脱敏原因，不再弹出网络重试提示。
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (_: Exception) {
                withContext(Dispatchers.Main.immediate) {
                    if (androidZhihuAccountStore(this@MainActivity).client === accountClient) {
                        userMessages.showLongMessage(HostStrings.refreshLoginFailed)
                    }
                }
            }
        }
        if (now - lastLaunchTimestamp >= TimeUnit.DAYS.toMillis(1)) {
            lifecycleScope.launch(Dispatchers.IO) {
                if (!PowerSaveModeCompat.getPowerSaveMode(this@MainActivity).isPowerSaveMode) {
                    try {
                        SentenceEmbeddingManager.ensureModel(this@MainActivity)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to initialize NLP embedding model", e)
                    }
                }
            }
        }
        settings.putLong(KEY_LAST_LAUNCH_TIMESTAMP, now)

        lifecycleScope.launch {
            try {
                EmojiManager
                    .initialize(this@MainActivity, accountClient)
                Log.i(TAG, "Emoji manager initialized")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize emoji manager", e)
            }
        }

        val playStartup = Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            savedInstanceState == null &&
            intent.action == Intent.ACTION_MAIN &&
            intent.hasCategory(Intent.CATEGORY_LAUNCHER)
        setContent {
            navHost = rememberAppNavHost(MainTabs)
            tabsState = rememberZhihuMainTabsState()
            AppStartupSplash(enabled = playStartup) {
                ZhihuTheme {
                    CompositionLocalProvider(
                        LocalZhihuAccountStore provides androidZhihuAccountStore(this@MainActivity),
                        LocalPageTurnDispatcher provides pageTurnDispatcher,
                    ) {
                        WindowUserMessageHost(modifier = Modifier.semantics { testTagsAsResourceId = true }) {
                            val messages = rememberUserMessageSink()
                            LifecycleStartEffect(messages) {
                                val binding = userMessages.bind(messages)
                                onStopOrDispose { binding.close() }
                            }
                            LaunchedEffect(navHost) {
                                val checkClipboard = pendingClipboardCheck
                                pendingClipboardCheck = false
                                if (!handleIntentData(intent) && checkClipboard) openClipboardLink()
                            }
                            AndroidZhihuMain(navHost = navHost, navigationCoordinator = navigationCoordinator)
                            PageTurnFab(dispatcher = pageTurnDispatcher)
                            unsupportedLinkUrl.value?.let { url ->
                                AppHostlessAlertDialog(
                                    onDismissRequest = { unsupportedLinkUrl.value = null },
                                    title = { Text(HostStrings.unsupportedLink) },
                                    text = { Text(HostStrings.unrecognizedLink(url)) },
                                    confirmButton = {
                                        AppTextButton(onClick = { unsupportedLinkUrl.value = null }) { Text(HostStrings.actionClose) }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (savedInstanceState == null) {
            val app = applicationContext
            telemetry(app, "start")

            // 启动检查跨配置变化延续，不保留发起检查的窗口。
            @OptIn(DelicateCoroutinesApi::class)
            GlobalScope.launch(Dispatchers.IO) {
                try {
                    UpdateManager.autoCheckForUpdate(app, androidZhihuAccountStore(app).engine)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to check for updates", e)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        continuousUsageReminderManager.onAppForeground()
        androidSystemNotifications(this).refresh()
    }

    override fun onStop() {
        videoJob?.cancel()
        continuousUsageReminderManager.onAppBackground()
        super.onStop()
    }

    private var pageTurnLongPressConsumed = false

    private fun pageTurnCommand(keyCode: Int): PageTurnCommand? = when (keyCode) {
        KeyEvent.KEYCODE_PAGE_DOWN -> {
            PageTurnCommand.PageDown
        }

        KeyEvent.KEYCODE_PAGE_UP -> {
            PageTurnCommand.PageUp
        }

        KeyEvent.KEYCODE_VOLUME_DOWN if (androidSettingsStore(this).getBoolean(PREF_VOLUME_KEY_PAGE_TURN, false)) -> {
            PageTurnCommand.PageDown
        }

        KeyEvent.KEYCODE_VOLUME_UP if (androidSettingsStore(this).getBoolean(PREF_VOLUME_KEY_PAGE_TURN, false)) -> {
            PageTurnCommand.PageUp
        }

        else -> {
            null
        }
    }

    // androidx.core 把 ComponentActivity.dispatchKeyEvent 标成库内限定，Lint 把正常的重写和 super 调用也算进去。
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val command = pageTurnCommand(event.keyCode) ?: return super.dispatchKeyEvent(event)
        if (!pageTurnDispatcher.hasActiveTarget) return super.dispatchKeyEvent(event)

        return when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                when {
                    event.isLongPress -> {
                        pageTurnLongPressConsumed = true
                        pageTurnDispatcher.dispatch(
                            if (command == PageTurnCommand.PageDown) {
                                PageTurnCommand.JumpToBottom
                            } else {
                                PageTurnCommand.JumpToTop
                            },
                        )
                    }

                    event.repeatCount == 0 -> {
                        pageTurnLongPressConsumed = false
                        true
                    }

                    else -> {
                        true
                    }
                }
            }

            KeyEvent.ACTION_UP -> {
                val consumed = pageTurnLongPressConsumed || pageTurnDispatcher.dispatch(command)
                pageTurnLongPressConsumed = false
                consumed
            }

            else -> {
                super.dispatchKeyEvent(event)
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        pendingClipboardCheck = hasFocus && !::navHost.isInitialized
        if (!hasFocus || pendingClipboardCheck || handleIntentData(intent)) return
        openClipboardLink()
    }

    private fun openClipboardLink() {
        val text = try {
            val clip = clipboardManager.primaryClip ?: return
            if (clip.itemCount == 0) return
            clip.getItemAt(0).text?.toString() ?: return
        } catch (_: SecurityException) {
            // 系统限制后台或跨配置文件读取时，跳过这次被动识别。
            return
        }
        if (AndroidArticleNavigationHandoff.isOwnClipboardText(text)) return
        val destination = clipboardUrl.findAll(text).firstNotNullOfOrNull { resolveContent(it.value) } ?: return
        if (destination == AndroidArticleNavigationHandoff.clipboardDestination) return
        AndroidArticleNavigationHandoff.markClipboardDestination(destination)
        navigationCoordinator.navigate(destination, targetHost = navHost, popup = true)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(UNSUPPORTED_LINK_URL_KEY, unsupportedLinkUrl.value)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::navHost.isInitialized) handleIntentData(intent, newIntent = true)
    }

    /** [newIntent] 是运行中收到的新链接，同一目标也要打开；冷启动、重新获得焦点和重建时重读同一 Intent 才去重。 */
    private fun handleIntentData(incomingIntent: Intent, newIntent: Boolean = false): Boolean {
        val notifications = androidSystemNotifications(this)
        if (notifications.handles(incomingIntent)) {
            if (!::navHost.isInitialized) return true
            val hasPayload = incomingIntent.data != null
            val consumed = runCatching {
                notifications.consumeClick(incomingIntent) { navigationCoordinator.navigate(it, targetHost = navHost, popup = true) }
            }.getOrDefault(false)
            if (hasPayload && !consumed) {
                userMessages.showShortMessage(HostStrings.notificationExpired)
            }
            return true
        }
        val data = incomingIntent.data ?: return incomingIntent.action == Intent.ACTION_VIEW
        if (data.authority == "zhihu-plus.internal") return true
        if (!::navHost.isInitialized) return true
        val forceNavigation = incomingIntent.getBooleanExtra(ContentReadingService.READING_NOTIFICATION_INTENT_EXTRA, false)
        incomingIntent.removeExtra(ContentReadingService.READING_NOTIFICATION_INTENT_EXTRA)

        val destination = resolveNavigationUrl(data.toString())
        if (destination is WebPage) {
            incomingIntent.data = null
            navigationCoordinator.navigate(destination, targetHost = navHost)
        } else if (destination != null) {
            if (newIntent || forceNavigation || destination != AndroidArticleNavigationHandoff.clipboardDestination) {
                AndroidArticleNavigationHandoff.markClipboardDestination(destination)
                navigationCoordinator.navigate(destination, targetHost = navHost, popup = true)
            }
        } else {
            unsupportedLinkUrl.value = redactDiagnosticText(data.toString())
            incomingIntent.data = null
        }
        return true
    }

    override fun onDestroy() {
        continuousUsageReminderManager.onDestroy()
        super.onDestroy()
    }

    companion object {
        private const val KEY_LAST_LAUNCH_TIMESTAMP = "last_main_launch_timestamp"
        private val clipboardUrl = Regex("""https?://[-a-zA-Z0-9@:%_+.~#?&/=]*""")
        const val TAG = "MainActivity"
    }
}
