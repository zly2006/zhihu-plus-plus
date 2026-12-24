package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.window.ComposeArkUIViewController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.account.defaultNativeAccountStore
import com.github.zly2006.zhihu.data.fetchHighestQualityZhihuVideoUrl
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.Daily
import com.github.zly2006.zhihu.navigation.Follow
import com.github.zly2006.zhihu.navigation.Home
import com.github.zly2006.zhihu.navigation.HotList
import com.github.zly2006.zhihu.navigation.MyCollections
import com.github.zly2006.zhihu.navigation.OnlineHistory
import com.github.zly2006.zhihu.navigation.rememberZhihuNavController
import com.github.zly2006.zhihu.navigation.resolveContent
import com.github.zly2006.zhihu.navigation.resolveVideoSourceParams
import com.github.zly2006.zhihu.platform.OHOS_GRIP_FOLLOW_ACTIONS_KEY
import com.github.zly2006.zhihu.platform.OHOS_IMMERSIVE_MATERIAL_MODE_KEY
import com.github.zly2006.zhihu.platform.OHOS_NATIVE_HDS_BOTTOM_BAR_KEY
import com.github.zly2006.zhihu.platform.OhosBackPressRegistry
import com.github.zly2006.zhihu.platform.OhosDeepLinkChannel
import com.github.zly2006.zhihu.platform.OhosHostBridge
import com.github.zly2006.zhihu.platform.OhosImmersiveMaterialMode
import com.github.zly2006.zhihu.platform.OhosImmersiveRuntimeState
import com.github.zly2006.zhihu.platform.platformBottomBarItemLimit
import com.github.zly2006.zhihu.platform.rememberExternalUrlOpener
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.ThemeManager
import com.github.zly2006.zhihu.theme.UI_STYLE_PREFERENCE_KEY
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.ui.subscreens.BOTTOM_BAR_ITEMS_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.subscreens.BOTTOM_BAR_ITEM_ORDER_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.subscreens.COLLECTION_DIRECT_BROWSE_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.subscreens.LANDSCAPE_LIST_DETAIL_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.subscreens.START_DESTINATION_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.subscreens.bottomBarItemOrderFromPreference
import com.github.zly2006.zhihu.ui.subscreens.defaultBottomBarSelectionKeys
import com.github.zly2006.zhihu.ui.subscreens.navDestinationFromName
import com.github.zly2006.zhihu.ui.subscreens.normalizeBottomBarSelection
import com.github.zly2006.zhihu.ui.subscreens.resolveValidStartDestinationKey
import com.github.zly2006.zhihu.util.signZhihuFetchRequest
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.initMainHandler
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    val accountSession = accounts.session
    val httpClient = remember(accountStore, accountSession) { accountStore.client.httpClient() }
    val coroutineScope = rememberCoroutineScope()
    val openExternalUrl = rememberExternalUrlOpener()
    val userMessages = rememberUserMessageSink()
    val preferenceState = rememberOhosZhihuMainPreferenceState()
    val navController = rememberZhihuNavController(
        onVideoNavigate = { video, source ->
            val (contentId, contentType) = resolveVideoSourceParams(source) ?: run {
                userMessages.showMessage("无法打开视频：未知的内容类型")
                return@rememberZhihuNavController
            }
            coroutineScope.launch {
                val cookies = accountStore.session.cookies
                val videoUrl = withContext(Dispatchers.Default) {
                    runCatching {
                        fetchHighestQualityZhihuVideoUrl(
                            httpClient = httpClient,
                            videoId = video.id.toString(),
                            contentId = contentId,
                            contentType = contentType,
                            xsrfToken = cookies["_xsrf"],
                        ) {
                            signZhihuFetchRequest(cookies)
                        }
                    }.getOrNull()
                }
                if (videoUrl == null) {
                    userMessages.showMessage("获取视频链接失败")
                } else if (!OhosHostBridge.playVideo(videoUrl, title = "知乎视频 #${video.id}")) {
                    openExternalUrl(videoUrl)
                }
            }
        },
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
                ArticleViewModel(article, httpClient, userMessages)
            }
            ArticleScreen(article, articleViewModel)
        },
    )
}

@Composable
private fun rememberOhosZhihuMainPreferenceState(): ZhihuMainPreferenceState {
    val settings = rememberSettingsStore()
    val allBottomBarItemKeys = remember {
        listOf(Home.name, Follow.name, HotList.name, Daily.name, OnlineHistory.name, MyCollections.name, Account.name)
    }
    return rememberZhihuMainPreferenceState {
        val duo3HomeAccount = settings.getBoolean("duo3_home_account", false)
        val selectedKeys = normalizeBottomBarSelection(
            settings.getStringSet(
                BOTTOM_BAR_ITEMS_PREFERENCE_KEY,
                defaultBottomBarSelectionKeys(duo3HomeAccount, platformBottomBarItemLimit),
            ),
            duo3HomeAccount,
            enforceMinimumSelection = true,
            maximumSelection = platformBottomBarItemLimit,
        )
        val orderedSelectedKeys = bottomBarItemOrderFromPreference(
            settings.getStringOrNull(BOTTOM_BAR_ITEM_ORDER_PREFERENCE_KEY),
            selectedKeys,
        )
        ZhihuMainPreferenceSnapshot(
            duo3HomeAccount = duo3HomeAccount,
            tapToScrollToTopEnabled = settings.getBoolean("bottomBarTapScrollToTop", true),
            autoHideBottomBar = settings.getBoolean("autoHideBottomBar", false),
            collectionDirectBrowseEnabled = settings.getBoolean(COLLECTION_DIRECT_BROWSE_PREFERENCE_KEY, false),
            landscapeListDetailEnabled = settings.getBoolean(LANDSCAPE_LIST_DETAIL_PREFERENCE_KEY, true),
            selectedBottomBarItemKeys = orderedSelectedKeys,
            startDestination = navDestinationFromName(
                resolveValidStartDestinationKey(
                    settings.getString(START_DESTINATION_PREFERENCE_KEY, Home.name),
                    orderedSelectedKeys.ifEmpty { allBottomBarItemKeys.filter { it in selectedKeys } },
                ),
            ),
        )
    }
}
