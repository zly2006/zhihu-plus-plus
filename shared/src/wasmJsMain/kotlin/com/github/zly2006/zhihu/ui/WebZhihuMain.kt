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

@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import com.github.zly2006.zhihu.account.createWebAccountStore
import com.github.zly2006.zhihu.account.rememberAccountQrConfirmationOpener
import com.github.zly2006.zhihu.i18n.AppStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.nlp.stopWebOfflineNlp
import com.github.zly2006.zhihu.notification.WebSystemNotificationHost
import com.github.zly2006.zhihu.notification.WebSystemNotificationOwner
import com.github.zly2006.zhihu.platform.applySavedAppLanguage
import com.github.zly2006.zhihu.reading.ReadingPlayerHost
import com.github.zly2006.zhihu.runtime.account.LocalZhihuAccountStore
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.runtime.storage.filter.closeWebContentFilterDatabase
import com.github.zly2006.zhihu.runtime.storage.local.closeWebLocalContentDatabase
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.theme.LocalAppTheme
import com.github.zly2006.zhihu.theme.ThemeStyle
import com.github.zly2006.zhihu.theme.ZhihuTheme
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppKeyboardShortcutsHost
import com.github.zly2006.zhihu.ui.components.AppStartupSplash
import com.github.zly2006.zhihu.ui.components.ContinuousUsageReminderHost
import com.github.zly2006.zhihu.ui.components.LocalPageTurnDispatcher
import com.github.zly2006.zhihu.ui.components.PageTurnDispatcher
import com.github.zly2006.zhihu.ui.components.PageTurnFab
import com.github.zly2006.zhihu.ui.components.WebUserMessageHost
import com.github.zly2006.zhihu.ui.components.platformPrefersRefreshButton
import com.github.zly2006.zhihu.ui.navigation.rememberAppNavHost
import com.github.zly2006.zhihu.ui.platform.rememberExternalUrlOpener
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event

@Composable
fun WebZhihuMain(stopResources: suspend () -> Unit) {
    remember { applySavedAppLanguage() }
    val store = remember { createWebAccountStore() }
    val notifications = remember { WebSystemNotificationOwner() }
    val modelOwner = remember {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    // Not rememberCoroutineScope: deleting Settings or the entire UI must not cancel the root shutdown.
    val shutdownScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
    val unmounted = remember { CompletableDeferred<Unit>() }
    var running by remember { mutableStateOf(true) }
    DisposableEffect(store) {
        var clientJob: Job? = null
        var accountStopped = false
        attachWebDeletionHost { done ->
            shutdownScope.launch {
                var success = true

                suspend fun attempt(action: suspend () -> Unit) {
                    try {
                        action()
                    } catch (_: Exception) {
                        success = false
                    }
                }
                attempt {
                    if (!accountStopped) {
                        if (clientJob == null) {
                            clientJob = store.client
                                .httpClient()
                                .coroutineContext.job
                        }
                        store.close()
                        clientJob.join()
                        accountStopped = true
                    }
                }
                attempt { notifications.stopForDeletion() }
                attempt { stopWebOfflineNlp() }
                running = false
                unmounted.await()
                attempt { modelOwner.viewModelStore.clear() }
                attempt { stopResources() }
                attempt { closeWebContentFilterDatabase() }
                attempt { closeWebLocalContentDatabase() }
                done(success)
            }
        }
        onDispose(store::close)
    }
    if (!running) return
    val navigationOwner = rememberNavigationEventDispatcherOwner(parent = LocalNavigationEventDispatcherOwner.current)
    CompositionLocalProvider(
        LocalZhihuAccountStore provides store,
        LocalViewModelStoreOwner provides modelOwner,
        LocalNavigationEventDispatcherOwner provides navigationOwner,
    ) {
        DisposableEffect(Unit) { onDispose { unmounted.complete(Unit) } }
        AppStartupSplash {
            ZhihuTheme {
                WebDialogThemeEffect()
                WebUserMessageHost(
                    blockedLinkPrompt = { host, retry, dismiss ->
                        AppDialog(
                            onDismissRequest = dismiss,
                            title = WidgetsStrings.externalWebPage,
                            summary = WidgetsStrings.webPopupBlocked(host),
                            confirmText = WidgetsStrings.openInNewTab,
                            onConfirm = retry,
                            dismissText = WidgetsStrings.cancel,
                        )
                    },
                ) {
                    WebContinuousUsageReminder()
                    // 尚未统一账号业务所有权的页面仍依赖此边界，不能仅因文章入口已迁移就移除。
                    key(store.client) {
                        val pageTurnDispatcher = remember { PageTurnDispatcher() }
                        val openQrConfirmation = rememberAccountQrConfirmationOpener()
                        CompositionLocalProvider(
                            LocalPageTurnDispatcher provides pageTurnDispatcher,
                            LocalAccountQrConfirmationOpener provides openQrConfirmation,
                        ) {
                            AppKeyboardShortcutsHost(enablePageTurn = false, enableRefresh = platformPrefersRefreshButton()) {
                                ReadingPlayerHost {
                                    WebMainContent(notifications)
                                }
                                PageTurnFab(dispatcher = pageTurnDispatcher)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 仅将已解析主题投影到同一文档内的应用 DOM 对话框。 */
@Composable
private fun WebDialogThemeEffect() {
    val theme = LocalAppTheme.current
    val colors = LocalAppSkinTokens.current
    DisposableEffect(theme.style, theme.isDarkTheme, colors) {
        val root = document.documentElement as? HTMLElement ?: return@DisposableEffect onDispose {}
        val miuix = theme.style == ThemeStyle.MIUIX
        root.setAttribute("data-zhihu-dialog-skin", if (miuix) "miuix" else "m3e")
        root.setAttribute("data-zhihu-dialog-mode", if (theme.isDarkTheme) "dark" else "light")
        val palette = mapOf(
            "--zhihu-dialog-surface" to (if (miuix) colors.surfaceContainer else colors.surfaceContainerHigh),
            "--zhihu-dialog-on-surface" to colors.onSurface,
            "--zhihu-dialog-supporting" to colors.onSurfaceVariantSummary,
            "--zhihu-dialog-primary" to colors.primary,
            "--zhihu-dialog-on-primary" to colors.onPrimary,
            "--zhihu-dialog-secondary" to colors.secondaryVariant,
            "--zhihu-dialog-on-secondary" to colors.onSecondaryVariant,
        )
        palette.forEach { (name, color) -> root.style.setProperty(name, color.toCssColor()) }
        onDispose {
            root.removeAttribute("data-zhihu-dialog-skin")
            root.removeAttribute("data-zhihu-dialog-mode")
            palette.keys.forEach { root.style.removeProperty(it) }
        }
    }
}

private fun Color.toCssColor(): String {
    val argb = toArgb().toUInt().toString(16).padStart(8, '0')
    return "#${argb.drop(2)}${argb.take(2)}"
}

@JsFun("(stop) => globalThis.zhihuAppDeletion.attachHost(() => new Promise((resolve, reject) => stop(ok => ok ? resolve() : reject(new Error('Root shutdown incomplete')))))")
private external fun attachWebDeletionHost(stop: ((Boolean) -> Unit) -> Unit)

@JsFun("() => document.visibilityState === 'visible'")
private external fun webPageIsVisible(): Boolean

@Composable
private fun WebContinuousUsageReminder() {
    var visible by remember { mutableStateOf(webPageIsVisible()) }
    DisposableEffect(Unit) {
        val onVisible: (Event) -> Unit = { visible = webPageIsVisible() }
        val onHidden: (Event) -> Unit = { visible = false }
        document.addEventListener("visibilitychange", onVisible)
        document.addEventListener("freeze", onHidden)
        document.addEventListener("resume", onVisible)
        window.addEventListener("pagehide", onHidden)
        window.addEventListener("pageshow", onVisible)
        onDispose {
            document.removeEventListener("visibilitychange", onVisible)
            document.removeEventListener("freeze", onHidden)
            document.removeEventListener("resume", onVisible)
            window.removeEventListener("pagehide", onHidden)
            window.removeEventListener("pageshow", onVisible)
        }
    }
    ContinuousUsageReminderHost(active = visible)
}

@Composable
private fun WebMainContent(notifications: WebSystemNotificationOwner) {
    val main = rememberAppNavHost(MainTabs)
    val tabsState = rememberZhihuMainTabsState()
    val messages = rememberUserMessageSink()
    val openUrl = rememberExternalUrlOpener()
    val openVideo = rememberVideoPlaybackOpener()
    val coordinator = remember(main, tabsState, messages, openVideo) {
        ZhihuMainNavigationCoordinator(
            mainHost = { main },
            tabs = { tabsState },
            showMessage = messages::showShortMessage,
            openVideo = openVideo,
        )
    }
    WebSystemNotificationHost(rememberZhihuAccountStore(), notifications, { coordinator.navigate(it) }) {
        WebBrowserNavigation(main, tabsState, onUnsupported = { messages.showShortMessage(AppStrings.unsupportedLink) }) {
            ZhihuMain(
                navHost = main,
                tabsState = tabsState,
                navigate = { coordinator.navigate(it) },
                navigateContent = { destination, target -> coordinator.navigate(destination, target) },
                openWebPage = openUrl::invoke,
                enableLandscapeListDetail = true,
            )
        }
    }
}
