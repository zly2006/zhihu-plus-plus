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
import com.github.zly2006.zhihu.navigation.Daily
import com.github.zly2006.zhihu.navigation.HotList
import com.github.zly2006.zhihu.navigation.rememberZhihuNavController
import com.github.zly2006.zhihu.platform.rememberExternalUrlOpener
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.theme.ThemeMode
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.ZhihuTheme
import com.github.zly2006.zhihu.ui.components.iosUserInterfaceStyle
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import kotlinx.coroutines.delay
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

/**
 * iOS Kotlin/Native 主界面入口，供 `iosApp` 的 SwiftUI / UIKit 宿主直接挂载。
 * 支持通过启动参数 `-uiStyle liquid_glass`、`-themeMode dark|light` 供模拟器端到端测试切换视觉风格。
 */
@Suppress("ktlint:standard:function-naming", "FunctionName")
fun MainViewController(): UIViewController {
    applyIosLaunchArguments()
    return ComposeUIViewController {
        ZhihuTheme {
            IosZhihuMain()
        }
    }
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
fun IosZhihuMain() {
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
    val rootController = LocalUIViewController.current
    LaunchedEffect(rootController, isDark) {
        val style = iosUserInterfaceStyle(isDark)
        rootController.overrideUserInterfaceStyle = style
        rootController.view.window?.overrideUserInterfaceStyle = style
        delay(100)
        rootController.view.window?.overrideUserInterfaceStyle = style
    }
    LaunchedEffect(navController) {
        val args = NSProcessInfo.processInfo.arguments.mapNotNull { it as? String }
        val screenIdx = args.indexOf("-startScreen")
        if (screenIdx >= 0 && screenIdx + 1 < args.size) {
            delay(400)
            when (args[screenIdx + 1].lowercase()) {
                "daily" -> navController.navigateToMainTab(Daily, clearBackStack = true)
                "hotlist" -> navController.navigateToMainTab(HotList, clearBackStack = true)
                "account" -> navController.navigateToMainTab(Account, clearBackStack = true)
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
