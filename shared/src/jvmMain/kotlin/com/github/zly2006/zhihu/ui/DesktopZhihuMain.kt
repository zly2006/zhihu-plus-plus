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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.github.zly2006.zhihu.account.rememberAccountQrConfirmationOpener
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.notification.JvmSystemNotificationHost
import com.github.zly2006.zhihu.notification.LocalJvmNotificationWindow
import com.github.zly2006.zhihu.reading.ReadingPlayerHost
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppKeyboardShortcutsHost
import com.github.zly2006.zhihu.ui.components.ContinuousUsageReminderHost
import com.github.zly2006.zhihu.ui.components.LocalPageTurnDispatcher
import com.github.zly2006.zhihu.ui.components.PageTurnDispatcher
import com.github.zly2006.zhihu.ui.components.PageTurnFab
import com.github.zly2006.zhihu.ui.navigation.rememberAppNavHost
import com.github.zly2006.zhihu.ui.subscreens.SystemUpdateAutoCheck

@Composable
fun DesktopZhihuMain() {
    SystemUpdateAutoCheck()
    CompositionLocalProvider(LocalAccountQrConfirmationOpener provides rememberAccountQrConfirmationOpener()) {
        ReadingPlayerHost { DesktopMainContent() }
    }
}

@Composable
private fun DesktopMainContent() {
    val navHost = rememberAppNavHost(MainTabs)
    val pageTurnDispatcher = remember { PageTurnDispatcher() }
    val tabsState = rememberZhihuMainTabsState()
    val accountStore = rememberZhihuAccountStore()
    val userMessages = rememberUserMessageSink()

    val currentOpenVideo by rememberUpdatedState(rememberVideoPlaybackOpener())
    val currentShowMessage by rememberUpdatedState<(String) -> Unit>({ userMessages.showMessage(it) })
    val navigationCoordinator = remember(navHost, tabsState) {
        ZhihuMainNavigationCoordinator(
            mainHost = { navHost },
            tabs = { tabsState },
            showMessage = { currentShowMessage(it) },
            openVideo = { video, contentId, contentType -> currentOpenVideo(video, contentId, contentType) },
        )
    }

    val wakeWindow = LocalJvmNotificationWindow.current
    // 运行中收到的系统链接与通知点击一致，先唤起窗口再切换，避免路由已变而窗口仍在后台；无唤起能力时直接切换。
    PlatformIncomingLinksHost { destination ->
        if (wakeWindow?.invoke() != false) navigationCoordinator.navigate(destination)
    }
    JvmSystemNotificationHost(
        accounts = accountStore,
        onOpen = { navigationCoordinator.navigate(it) },
        wakeWindow = wakeWindow,
    ) {
        CompositionLocalProvider(LocalPageTurnDispatcher provides pageTurnDispatcher) {
            ContinuousUsageReminderHost()
            AppKeyboardShortcutsHost(enableRefresh = true) {
                ZhihuMain(
                    navHost = navHost,
                    tabsState = tabsState,
                    navigate = { navigationCoordinator.navigate(it) },
                    navigateContent = { destination, targetHost -> navigationCoordinator.navigate(destination, targetHost) },
                    enableLandscapeListDetail = true,
                )
                PageTurnFab(dispatcher = pageTurnDispatcher)
            }
        }
    }
}
