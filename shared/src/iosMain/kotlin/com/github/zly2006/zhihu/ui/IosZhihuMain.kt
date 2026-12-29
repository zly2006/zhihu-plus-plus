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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.account.defaultNativeAccountStore
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.Daily
import com.github.zly2006.zhihu.navigation.Follow
import com.github.zly2006.zhihu.navigation.HotList
import com.github.zly2006.zhihu.navigation.Login
import com.github.zly2006.zhihu.navigation.MyCollections
import com.github.zly2006.zhihu.navigation.OnlineHistory
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.Search
import com.github.zly2006.zhihu.navigation.rememberZhihuNavController
import com.github.zly2006.zhihu.platform.rememberExternalUrlOpener
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalModalOverlaySuppressor
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.theme.ThemeMode
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.ZhihuTheme
import com.github.zly2006.zhihu.ui.components.IosNativeOverlayHost
import com.github.zly2006.zhihu.ui.components.LocalIosOverlayHost
import com.github.zly2006.zhihu.ui.components.iosUserInterfaceStyle
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.delay
import platform.Foundation.NSProcessInfo
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIViewController
import platform.UIKit.addChildViewController
import platform.UIKit.didMoveToParentViewController

/**
 * iOS Kotlin/Native 主界面入口：
 * 顶层使用轻量 `UIViewController` 将 `ComposeUIViewController`（底层，零挖洞 Metal 画布）
 * 与透明透传的 `IosNativeOverlayHost`（顶层，宿主原生 iOS 26 `UITabBar` / `UIButton` / `UISwitch` /
 * `UISlider` / `UISegmentedControl` / `UIMenu`）上下叠放，使系统 `UIGlassEffect` 能够真实折射
 * 底层滚动的 Compose 图文内容，彻底消除 `UIKitView` 挖洞导致的硬截断与圆角黑边。
 */
@OptIn(ExperimentalForeignApi::class)
@Suppress("ktlint:standard:function-naming", "FunctionName")
fun MainViewController(): UIViewController {
    applyIosLaunchArguments()
    val rootVc = UIViewController(nibName = null, bundle = null)
    val overlayHost = IosNativeOverlayHost(rootController = rootVc)
    val composeVc = ComposeUIViewController {
        ZhihuTheme {
            CompositionLocalProvider(
                LocalIosOverlayHost provides overlayHost,
                LocalModalOverlaySuppressor provides overlayHost,
            ) {
                IosZhihuMain(rootVc = rootVc, overlayHost = overlayHost)
            }
        }
    }
    overlayHost.composeController = composeVc

    rootVc.addChildViewController(composeVc)
    composeVc.view.translatesAutoresizingMaskIntoConstraints = false
    rootVc.view.addSubview(composeVc.view)
    composeVc.didMoveToParentViewController(rootVc)

    val overlayView = overlayHost.containerView
    overlayView.translatesAutoresizingMaskIntoConstraints = false
    rootVc.view.addSubview(overlayView)

    NSLayoutConstraint.activateConstraints(
        listOf(
            composeVc.view.leadingAnchor.constraintEqualToAnchor(rootVc.view.leadingAnchor),
            composeVc.view.trailingAnchor.constraintEqualToAnchor(rootVc.view.trailingAnchor),
            composeVc.view.topAnchor.constraintEqualToAnchor(rootVc.view.topAnchor),
            composeVc.view.bottomAnchor.constraintEqualToAnchor(rootVc.view.bottomAnchor),
            overlayView.leadingAnchor.constraintEqualToAnchor(rootVc.view.leadingAnchor),
            overlayView.trailingAnchor.constraintEqualToAnchor(rootVc.view.trailingAnchor),
            overlayView.topAnchor.constraintEqualToAnchor(rootVc.view.topAnchor),
            overlayView.bottomAnchor.constraintEqualToAnchor(rootVc.view.bottomAnchor),
        ),
    )

    return rootVc
}

private fun applyIosLaunchArguments() {
    val args = NSProcessInfo.processInfo.arguments.mapNotNull { it as? String }
    val styleIdx = args.indexOf("-uiStyle")
    if (styleIdx >= 0 && styleIdx + 1 < args.size) {
        ThemeManager.setUiStyle(UiStyle.fromValueOrDefault(args[styleIdx + 1]))
    }
    val modeIdx = args.indexOf("-themeMode")
    if (modeIdx >= 0 && modeIdx + 1 < args.size) {
        val mode = when (args[modeIdx + 1].lowercase()) {
            "dark" -> ThemeMode.DARK
            "light" -> ThemeMode.LIGHT
            else -> ThemeMode.SYSTEM
        }
        ThemeManager.setThemeMode(mode)
    }
}

@Composable
fun IosZhihuMain(
    rootVc: UIViewController? = null,
    overlayHost: IosNativeOverlayHost? = null,
) {
    val accountStore = defaultNativeAccountStore
    val accounts by accountStore.accountsState.collectAsState()
    val httpClient = remember(accountStore, accounts.session) { accountStore.client.httpClient() }
    val openExternalUrl = rememberExternalUrlOpener()
    val userMessages = rememberUserMessageSink()
    val preferenceState = rememberZhihuMainPreferenceState()
    val navController = rememberZhihuNavController(
        onVideoNavigate = rememberExternalZhihuVideoHandler(
            httpClient = httpClient,
            cookiesProvider = { accountStore.session.cookies },
            openUrl = openExternalUrl::invoke,
        ),
    )

    val isDark = ThemeManager.isDarkTheme()
    val hostController = rootVc ?: LocalUIViewController.current
    LaunchedEffect(hostController, overlayHost, isDark) {
        val style = iosUserInterfaceStyle(isDark)
        hostController.overrideUserInterfaceStyle = style
        overlayHost?.setUserInterfaceStyle(style)
        hostController.view.window?.overrideUserInterfaceStyle = style
        delay(100)
        hostController.view.window?.overrideUserInterfaceStyle = style
    }
    LaunchedEffect(navController) {
        val args = NSProcessInfo.processInfo.arguments.mapNotNull { it as? String }
        val screenIdx = args.indexOf("-startScreen")
        if (screenIdx >= 0 && screenIdx + 1 < args.size) {
            delay(400)
            when (args[screenIdx + 1].lowercase()) {
                "follow" -> navController.navigateToMainTab(Follow, clearBackStack = true)
                "daily" -> navController.navigateToMainTab(Daily, clearBackStack = true)
                "hotlist" -> navController.navigateToMainTab(HotList, clearBackStack = true)
                "history" -> navController.navigateToMainTab(OnlineHistory, clearBackStack = true)
                "collections" -> navController.navigateToMainTab(MyCollections, clearBackStack = true)
                "account" -> navController.navigateToMainTab(Account, clearBackStack = true)
                "search" -> navController.navigate(Search())
                "login" -> navController.navigate(Login)
                "appearance" -> {
                    navController.navigateToMainTab(Account, clearBackStack = true)
                    navController.navigate(Account.AppearanceSettings())
                }
                "reading" -> {
                    navController.navigateToMainTab(Account, clearBackStack = true)
                    navController.navigate(Account.ReadingSettings)
                }
                "system" -> {
                    navController.navigateToMainTab(Account, clearBackStack = true)
                    navController.navigate(Account.SystemAndUpdateSettings())
                }
                "filter" -> {
                    navController.navigateToMainTab(Account, clearBackStack = true)
                    navController.navigate(Account.RecommendSettings())
                }
                "identity" -> {
                    navController.navigateToMainTab(Account, clearBackStack = true)
                    navController.navigate(Account.IdentityManagement)
                }
                "settings_search" -> {
                    navController.navigateToMainTab(Account, clearBackStack = true)
                    navController.navigate(Account.SettingsSearch)
                }
                "licenses" -> {
                    navController.navigateToMainTab(Account, clearBackStack = true)
                    navController.navigate(Account.OpenSourceLicenses)
                }
                "question" -> navController.navigate(Question(questionId = 19550225L))
                "article" -> navController.navigate(Article(id = 478962675L, type = ArticleType.Article))
            }
        }
    }

    ZhihuMain(
        navController = navController,
        enableLandscapeListDetail = false,
        preferenceState = preferenceState,
        isDarkTheme = isDark,
        articleContent = { article: Article, navEntry ->
            val articleViewModel: ArticleViewModel = viewModel(navEntry) {
                ArticleViewModel(article, httpClient, userMessages, openFrom = navEntry.openFrom)
            }
            ArticleScreen(article, articleViewModel)
        },
    )
}
