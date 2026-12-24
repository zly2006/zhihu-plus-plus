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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.account.defaultNativeAccountStore
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.Daily
import com.github.zly2006.zhihu.navigation.Follow
import com.github.zly2006.zhihu.navigation.Home
import com.github.zly2006.zhihu.navigation.HotList
import com.github.zly2006.zhihu.navigation.MyCollections
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.navigation.OnlineHistory
import com.github.zly2006.zhihu.navigation.Search
import com.github.zly2006.zhihu.navigation.rememberZhihuNavController
import com.github.zly2006.zhihu.platform.rememberExternalUrlOpener
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.ui.subscreens.navDestinationFromName
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel

/**
 * macOS Kotlin/Native 主界面入口。
 *
 * 窗口宿主只调用这个入口；所有页面、布局和统一单栈导航仍由共享 [ZhihuMain] 提供。
 */
@Composable
fun MacosZhihuMain(windowChrome: MacosWindowChromeHost? = null) {
    val accountStore = defaultNativeAccountStore
    val accounts by accountStore.accountsState.collectAsState()
    val httpClient = remember(accountStore, accounts.session) { accountStore.client.httpClient() }
    val openExternalUrl = rememberExternalUrlOpener()
    val userMessages = rememberUserMessageSink()
    val preferenceState = rememberZhihuMainPreferenceState()
    var currentMainTabDestination by remember { mutableStateOf(preferenceState.startDestination) }
    val navController = rememberZhihuNavController(
        onVideoNavigate = rememberExternalZhihuVideoHandler(
            httpClient = httpClient,
            cookiesProvider = { accountStore.session.cookies },
            openUrl = openExternalUrl::invoke,
        ),
    )

    val content: @Composable (Modifier) -> Unit = { modifier ->
        ZhihuMain(
            modifier = modifier,
            navController = navController,
            enableLandscapeListDetail = true,
            preferenceState = preferenceState,
            isDarkTheme = ThemeManager.isDarkTheme(),
            showMainNavigationBar = windowChrome == null,
            showHomeTopActions = windowChrome == null,
            onCurrentMainTabDestinationChange = { currentMainTabDestination = it },
            articleContent = { article: Article, navEntry ->
                val articleViewModel: ArticleViewModel = viewModel(navEntry) {
                    ArticleViewModel(article, httpClient, userMessages, openFrom = navEntry.openFrom)
                }
                ArticleScreen(article, articleViewModel)
            },
        )
    }

    if (windowChrome == null) {
        content(Modifier)
    } else {
        val navigationItems = preferenceState.selectedBottomBarItemKeys.mapNotNull { destinationName ->
            val destination = navDestinationFromName(destinationName)
            val action = { navController.navigateToMainTab(destination, clearBackStack = true) }
            when (destination) {
                Home -> MacosWindowNavigationItem(Home.name, "首页", "house", "内容", Home == currentMainTabDestination, action)
                Follow -> MacosWindowNavigationItem(Follow.name, "关注", "person.2", "内容", Follow == currentMainTabDestination, action)
                HotList -> MacosWindowNavigationItem(HotList.name, "热榜", "flame", "内容", HotList == currentMainTabDestination, action)
                Daily -> MacosWindowNavigationItem(Daily.name, "日报", "newspaper", "内容", Daily == currentMainTabDestination, action)
                OnlineHistory -> MacosWindowNavigationItem(
                    OnlineHistory.name,
                    "历史",
                    "clock.arrow.circlepath",
                    "资料",
                    OnlineHistory == currentMainTabDestination,
                    action,
                )
                MyCollections -> MacosWindowNavigationItem(
                    MyCollections.name,
                    "收藏",
                    "bookmark",
                    "资料",
                    MyCollections == currentMainTabDestination,
                    action,
                )
                Account -> MacosWindowNavigationItem(
                    Account.name,
                    "账号",
                    "person.crop.circle",
                    "账号",
                    Account == currentMainTabDestination,
                    action,
                )
                else -> null
            }
        }
        windowChrome(
            MacosWindowChrome(
                navigationItems = navigationItems,
                trailingToolbarItems = listOf(
                    MacosWindowToolbarItem("search", "搜索", "magnifyingglass") { navController.navigate(Search()) },
                    MacosWindowToolbarItem("notifications", "通知", "bell") { navController.navigate(Notification) },
                ),
            ),
            content,
        )
    }
}
