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

package com.github.zly2006.zhihu.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.zly2006.zhihu.account.createNativeAccountStore
import com.github.zly2006.zhihu.account.rememberAccountQrConfirmationOpener
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.notification.AppleSystemNotificationHost
import com.github.zly2006.zhihu.notification.installAppleSystemNotificationDelegate
import com.github.zly2006.zhihu.platform.LocalIosImageViewerSystemBars
import com.github.zly2006.zhihu.platform.applySavedAppLanguage
import com.github.zly2006.zhihu.reading.ReadingPlayerHost
import com.github.zly2006.zhihu.runtime.account.LocalZhihuAccountStore
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.NativeFileDeliveryHost
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.ZhihuTheme
import com.github.zly2006.zhihu.ui.components.AppKeyboardShortcutsHost
import com.github.zly2006.zhihu.ui.components.AppStartupSplash
import com.github.zly2006.zhihu.ui.components.ContinuousUsageReminderHost
import com.github.zly2006.zhihu.ui.components.LocalPageTurnDispatcher
import com.github.zly2006.zhihu.ui.components.PageTurnDispatcher
import com.github.zly2006.zhihu.ui.components.PageTurnFab
import com.github.zly2006.zhihu.ui.components.WindowUserMessageHost
import com.github.zly2006.zhihu.ui.navigation.rememberAppNavHost
import com.github.zly2006.zhihu.ui.platform.isSoftwareKeyboardVisible
import com.github.zly2006.zhihu.ui.subscreens.SystemUpdateAutoCheck
import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.UIStatusBarStyle
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewController
import platform.UIKit.addChildViewController
import platform.UIKit.didMoveToParentViewController

/** 冷启动时先由 Swift 安装代理；内容和路由只在账号对应的共享宿主就绪后处理。 */
fun installIosSystemNotifications(): Boolean {
    applySavedAppLanguage()
    return installAppleSystemNotificationDelegate()
}

/**
 * [onHomeIndicatorHiddenChange] 由 Swift 宿主接到 SwiftUI 的 persistentSystemOverlays：
 * UIKit 的主屏指示条偏好声明在分类里，Kotlin 子类无法覆盖。
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)
fun makeIosViewController(onHomeIndicatorHiddenChange: (Boolean) -> Unit): UIViewController =
    IosReadingContainerController(onHomeIndicatorHiddenChange).apply {
        content = makeIosContentController(::setReadingImmersive, ::setImageViewerImmersive)
    }

@OptIn(ExperimentalForeignApi::class)
private class IosReadingContainerController(
    private val onHomeIndicatorHiddenChange: (Boolean) -> Unit,
) : UIViewController(nibName = null, bundle = null) {
    lateinit var content: UIViewController
    private var readingImmersive = false
    private var imageViewerImmersive = false

    fun setReadingImmersive(value: Boolean) {
        if (readingImmersive == value) return
        readingImmersive = value
        setNeedsStatusBarAppearanceUpdate()
    }

    /** 图片预览与阅读沉浸式分开记录，关闭预览不会让仍处于沉浸式的阅读页露出状态栏。 */
    fun setImageViewerImmersive(value: Boolean) {
        if (imageViewerImmersive == value) return
        imageViewerImmersive = value
        setNeedsStatusBarAppearanceUpdate()
        onHomeIndicatorHiddenChange(value)
    }

    override fun prefersStatusBarHidden(): Boolean = readingImmersive || imageViewerImmersive

    override fun preferredStatusBarStyle(): UIStatusBarStyle =
        if (::content.isInitialized) content.preferredStatusBarStyle() else super.preferredStatusBarStyle()

    override fun viewDidLoad() {
        super.viewDidLoad()
        addChildViewController(content)
        content.view.setFrame(view.bounds)
        content.view.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        view.addSubview(content.view)
        content.didMoveToParentViewController(this)
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)
private fun makeIosContentController(
    onImmersiveChanged: (Boolean) -> Unit,
    onImageViewerImmersiveChanged: (Boolean) -> Unit,
): UIViewController = ComposeUIViewController(
    configure = {
        applySavedAppLanguage()
        onFocusBehavior = OnFocusBehavior.DoNothing
    },
) {
    val accountStore = remember { createNativeAccountStore() }
    val pageTurnDispatcher = remember { PageTurnDispatcher() }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow
        .collectAsState()
    val keyboardVisible = isSoftwareKeyboardVisible()
    DisposableEffect(accountStore) { onDispose(accountStore::close) }
    CompositionLocalProvider(
        LocalZhihuAccountStore provides accountStore,
        LocalPageTurnDispatcher provides pageTurnDispatcher,
        LocalNativeReadingImmersiveMode provides onImmersiveChanged,
        LocalIosImageViewerSystemBars provides onImageViewerImmersiveChanged,
    ) {
        AppStartupSplash {
            ZhihuTheme {
                WindowUserMessageHost {
                    SystemUpdateAutoCheck()
                    ContinuousUsageReminderHost()
                    AppKeyboardShortcutsHost {
                        Box(Modifier.fillMaxSize()) {
                            NativeFileDeliveryHost {
                                CompositionLocalProvider(LocalAccountQrConfirmationOpener provides rememberAccountQrConfirmationOpener()) {
                                    ReadingPlayerHost {
                                        IosZhihuMain()
                                    }
                                }
                            }
                            if (lifecycleState == Lifecycle.State.RESUMED && !keyboardVisible) {
                                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                                    PageTurnFab(dispatcher = pageTurnDispatcher)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IosZhihuMain() {
    val navHost = rememberAppNavHost(MainTabs)
    val tabsState = rememberZhihuMainTabsState()
    val accountStore = rememberZhihuAccountStore()
    val messages = rememberUserMessageSink()
    val openVideo = rememberVideoPlaybackOpener()
    val coordinator = remember(navHost, tabsState, messages, openVideo) {
        ZhihuMainNavigationCoordinator(
            mainHost = { navHost },
            tabs = { tabsState },
            showMessage = messages::showShortMessage,
            openVideo = openVideo,
        )
    }
    PlatformIncomingLinksHost { coordinator.navigate(it) }
    AppleSystemNotificationHost(accountStore, { coordinator.navigate(it) }) {
        ZhihuMain(
            navHost = navHost,
            tabsState = tabsState,
            navigate = { coordinator.navigate(it) },
            navigateContent = { destination, targetHost -> coordinator.navigate(destination, targetHost) },
            enableLandscapeListDetail = true,
        )
    }
}
