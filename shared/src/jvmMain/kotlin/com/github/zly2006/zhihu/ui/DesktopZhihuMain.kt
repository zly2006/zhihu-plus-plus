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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.desktop.defaultDesktopAccountStore
import com.github.zly2006.zhihu.desktop.openDesktopExternalUrl
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.rememberZhihuNavController
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import kotlinx.coroutines.Dispatchers

/**
 * Desktop 平台的 Zhihu++ 主界面入口。
 */
@Composable
fun DesktopZhihuMain() {
    val accountStore = defaultDesktopAccountStore
    val accounts by accountStore.accountsState.collectAsState()
    val httpClient = remember(accountStore, accounts.session) { accountStore.client.httpClient() }
    val userMessages = rememberUserMessageSink()
    val navController = rememberZhihuNavController(
        onVideoNavigate = rememberExternalZhihuVideoHandler(
            httpClient = httpClient,
            cookiesProvider = { accountStore.session.cookies },
            openUrl = ::openDesktopExternalUrl,
            fetchDispatcher = Dispatchers.IO,
        ),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyUp) return@onKeyEvent false
                val isPlainEscape = event.key == Key.Escape &&
                    !event.isAltPressed &&
                    !event.isCtrlPressed &&
                    !event.isMetaPressed &&
                    !event.isShiftPressed
                val isAltBack = event.key == Key.DirectionLeft &&
                    event.isAltPressed &&
                    !event.isCtrlPressed &&
                    !event.isMetaPressed &&
                    !event.isShiftPressed
                if (isPlainEscape || isAltBack) {
                    navController.popBackStack()
                } else {
                    false
                }
            },
    ) {
        ZhihuMain(
            navController = navController,
            enableLandscapeListDetail = true,
            preferenceState = rememberZhihuMainPreferenceState(),
            isDarkTheme = ThemeManager.isDarkTheme(),
            articleContent = { article: Article, navEntry ->
                val articleViewModel: ArticleViewModel = viewModel(navEntry) {
                    ArticleViewModel(article, httpClient, userMessages, openFrom = navEntry.openFrom)
                }
                ArticleScreen(article, articleViewModel)
            },
        )
    }
}
