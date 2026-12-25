package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeArkUIViewController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.account.defaultNativeAccountStore
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.rememberZhihuNavController
import com.github.zly2006.zhihu.navigation.resolveContent
import com.github.zly2006.zhihu.platform.OHOS_GRIP_FOLLOW_ACTIONS_KEY
import com.github.zly2006.zhihu.platform.OHOS_IMMERSIVE_MATERIAL_MODE_KEY
import com.github.zly2006.zhihu.platform.OHOS_NATIVE_HDS_BOTTOM_BAR_KEY
import com.github.zly2006.zhihu.platform.OhosBackPressRegistry
import com.github.zly2006.zhihu.platform.OhosDeepLinkChannel
import com.github.zly2006.zhihu.platform.OhosHostBridge
import com.github.zly2006.zhihu.platform.OhosImmersiveMaterialMode
import com.github.zly2006.zhihu.platform.OhosImmersiveRuntimeState
import com.github.zly2006.zhihu.platform.rememberExternalUrlOpener
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.theme.UI_STYLE_PREFERENCE_KEY
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.initMainHandler
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_env
import platform.ArkTS.ArkTS_Napi_NativeModule.napi_value
import kotlin.experimental.ExperimentalNativeApi

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
@CName("MainArkUIViewController")
fun MainArkUIViewController(env: napi_env): napi_value {
    initMainHandler(env)
    return ComposeArkUIViewController(env) {
        OhosZhihuMain()
    }
}

@Composable
fun OhosZhihuMain() {
    val settings = rememberSettingsStore()
    LaunchedEffect(settings) {
        // 首次启动默认启用 LiquidGlass 以便展示鸿蒙双轨沉浸玻璃；用户后续可在外观设置中自由切换。
        if (settings.getStringOrNull(UI_STYLE_PREFERENCE_KEY) == null) {
            settings.putString(UI_STYLE_PREFERENCE_KEY, UiStyle.LiquidGlass.prefValue)
        }
        val persistedMode = OhosImmersiveMaterialMode.fromKey(
            settings.getStringOrNull(OHOS_IMMERSIVE_MATERIAL_MODE_KEY),
        )
        OhosImmersiveRuntimeState.materialMode = persistedMode
        OhosImmersiveRuntimeState.gripFollowActionsEnabled =
            settings.getBoolean(OHOS_GRIP_FOLLOW_ACTIONS_KEY, false)
        settings.getStringOrNull(OHOS_NATIVE_HDS_BOTTOM_BAR_KEY)?.toBooleanStrictOrNull()?.let {
            OhosImmersiveRuntimeState.nativeHdsBottomBarActive = it
        }
        OhosHostBridge.emitMaterialModeSync(persistedMode.key)
    }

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
            openUrl = { videoUrl ->
                if (!OhosHostBridge.playVideo(videoUrl)) {
                    openExternalUrl(videoUrl)
                }
            },
        ),
    )

    DisposableEffect(navController) {
        OhosBackPressRegistry.register { navController.popBackStack() }
        onDispose { OhosBackPressRegistry.clear() }
    }

    LaunchedEffect(navController) {
        OhosDeepLinkChannel.links.collect { rawUrl ->
            val destination = resolveContent(rawUrl)
            if (destination != null) {
                navController.navigate(destination)
            } else {
                openExternalUrl(rawUrl)
            }
        }
    }

    ZhihuMain(
        navController = navController,
        enableLandscapeListDetail = true,
        preferenceState = preferenceState,
        isDarkTheme = ThemeManager.isDarkTheme(),
        articleContent = { article: Article, navEntry ->
            val articleViewModel: ArticleViewModel = viewModel(navEntry) {
                ArticleViewModel(article, httpClient, userMessages, openFrom = navEntry.openFrom)
            }
            ArticleScreen(article, articleViewModel)
        },
    )
}
