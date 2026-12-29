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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Collections
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.navigation.OnlineHistory
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.requestLoginNavigation
import com.github.zly2006.zhihu.platform.platformBottomBarItemLimit
import com.github.zly2006.zhihu.platform.rememberPlainTextClipboard
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.platform.rememberSystemUrlOpener
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.reading.isReadingPlayerSupported
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppFilledTonalIconButton
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.SettingGroupDividerStyle
import com.github.zly2006.zhihu.ui.components.SettingIconPresentation
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.components.SettingRowKind
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.subscreens.BOTTOM_BAR_ITEMS_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.subscreens.SystemUpdateState
import com.github.zly2006.zhihu.ui.subscreens.defaultBottomBarSelectionKeys
import com.github.zly2006.zhihu.ui.subscreens.normalizeBottomBarSelection
import com.github.zly2006.zhihu.ui.subscreens.rememberSystemUpdateController
import com.github.zly2006.zhihu.ui.subscreens.shouldShowAccountHistoryShortcut
import com.github.zly2006.zhihu.util.Log
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.painterResource
import zhihu.shared.generated.resources.Res
import zhihu.shared.generated.resources.ic_github_24dp
import zhihu.shared.generated.resources.ic_launcher_foreground
import zhihu.shared.generated.resources.ic_license_24dp

const val ACCOUNT_SETTINGS_SCROLL_TAG = "accountSettings.scroll"
const val ACCOUNT_SETTINGS_LOGIN_ITEM_TAG = "accountSettings.loginItem"
const val ACCOUNT_SETTINGS_PROFILE_HEADER_TAG = "accountSettings.profileHeader"
const val ACCOUNT_SETTINGS_PROFILE_NAME_TAG = "accountSettings.profileName"
const val ACCOUNT_SETTINGS_SCAN_TAG = "accountSettings.scan"
const val ACCOUNT_SETTINGS_SHORTCUT_COLLECTIONS_TAG = "accountSettings.shortcutCollections"
const val ACCOUNT_SETTINGS_SHORTCUT_SUBSCRIPTIONS_TAG = "accountSettings.shortcutSubscriptions"
const val ACCOUNT_SETTINGS_SHORTCUT_NOTIFICATION_TAG = "accountSettings.shortcutNotification"
const val ACCOUNT_SETTINGS_SHORTCUT_HISTORY_TAG = "accountSettings.shortcutHistory"
const val ACCOUNT_SETTINGS_APPEARANCE_TAG = "accountSettings.appearance"
const val ACCOUNT_SETTINGS_READING_TAG = "accountSettings.reading"
const val ACCOUNT_SETTINGS_RECOMMEND_TAG = "accountSettings.recommend"
const val ACCOUNT_SETTINGS_SEARCH_TAG = "accountSettings.search"
const val ACCOUNT_SETTINGS_SYSTEM_TAG = "accountSettings.system"
const val ACCOUNT_SETTINGS_DEVELOPER_TAG = "accountSettings.developer"
const val ACCOUNT_SETTINGS_LICENSES_TAG = "accountSettings.licenses"
const val ACCOUNT_SETTINGS_IDENTITY_MANAGEMENT_TAG = "accountSettings.identityManagement"

/**
 * 账号与设置入口页。
 *
 * 已登录时顶部展示头像、昵称、重新登录和退出登录，Duo3 账号入口迁移开启后会额外展示收藏夹、关注订阅、通知和历史等快捷块；
 * 未登录时只展示登录入口。下方设置区是外观、推荐过滤、系统更新、开发者选项和开源许可的统一入口，其中开发者选项通过连续点击版本号开启。
 *
 * 这个页面既可以作为底部栏 tab 展示，也可以作为主页头像弹出的账号面板内容使用，所以 [innerPadding]、[onDismissRequest] 和
 * `duo3_home_account` 相关逻辑都不能随意删除。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSettingScreen(
    innerPadding: PaddingValues,
    unreadCount: Int = 0,
    showUnreadBadge: Boolean = true,
    onDismissRequest: () -> Unit = {},
    refreshAccountProfileOnEnter: Boolean = true,
    isActive: Boolean = true,
) {
    val navigator = LocalNavigator.current
    val accountStore = rememberZhihuAccountStore()
    val accountState = rememberAccountSettingsAccountState()
    val requestLogin = ::requestLoginNavigation
    val settings = rememberSettingsStore()
    val copyPlainText = rememberPlainTextClipboard()
    val openSystemUrl = rememberSystemUrlOpener()
    val userMessages = rememberUserMessageSink()
    val systemUpdateState = rememberSystemUpdateController().state
    val versionInfo = rememberAppVersionInfo()
    val readingPlayerSupported = isReadingPlayerSupported
    val launchQrScanner = rememberAccountQrScanAction()

    val useDuo3HomeAccount = remember { settings.getBoolean("duo3_home_account", false) }
    val selectedBottomBarItemKeys = remember {
        normalizeBottomBarSelection(
            settings.getStringSet(
                BOTTOM_BAR_ITEMS_PREFERENCE_KEY,
                defaultBottomBarSelectionKeys(useDuo3HomeAccount, platformBottomBarItemLimit),
            ),
            useDuo3HomeAccount,
            enforceMinimumSelection = true,
            maximumSelection = platformBottomBarItemLimit,
        )
    }
    var isDeveloper by remember { mutableStateOf(settings.getBoolean("developer", false)) }
    var clickTimes by remember { mutableIntStateOf(0) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val pageTurnTarget = rememberPageTurnTarget(
        scrollState = scrollState,
        enabled = isActive && !showLogoutDialog,
    )
    LaunchedEffect(isDeveloper) {
        settings.putBoolean("developer", isDeveloper)
    }
    val liveData by accountState
    val data = liveData
    val uiStyle = LocalUiStyle.current
    val glassTokens = liquidGlassSemanticTokens()
    val isEmbeddedOverlay = com.github.zly2006.zhihu.theme.LocalLiquidGlassOverlay.current

    AppScaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        enableBackdrop = false,
        containerColor = when {
            isEmbeddedOverlay -> androidx.compose.ui.graphics.Color.Transparent
            uiStyle == UiStyle.Material3 -> MaterialTheme.colorScheme.surfaceContainer
            else -> MaterialTheme.colorScheme.surface
        },
        settingsAmbientBackground = !isEmbeddedOverlay,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ACCOUNT_SETTINGS_SCROLL_TAG)
                    .pageTurnViewportWithGuide(pageTurnTarget, innerPadding)
                    .verticalScroll(scrollState)
                    .padding(innerPadding),
            ) {
                LaunchedEffect(data.login, refreshAccountProfileOnEnter) {
                    if (refreshAccountProfileOnEnter && data.login) {
                        try {
                            accountStore.client.refreshAndSaveProfile()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.e("AccountSettingScreen", "Failed to refresh account profile", e)
                            userMessages.showShortMessage("获取用户信息失败")
                        }
                    }
                }

                if (data.login) {
                    val profileCardModifier = when (uiStyle) {
                        UiStyle.LiquidGlass ->
                            Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(glassTokens.formGroupCornerRadius))
                                .background(glassTokens.contentSurface)
                                .padding(16.dp)
                        UiStyle.Miuix ->
                            Modifier
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(16.dp)
                        UiStyle.Material3 -> Modifier.padding(16.dp, 0.dp, 16.dp, 16.dp)
                    }
                    Row(
                        profileCardModifier
                            .testTag(ACCOUNT_SETTINGS_PROFILE_HEADER_TAG)
                            .clickable {
                                navigator.onNavigate(
                                    Person(
                                        id = data.id,
                                        urlToken = data.urlToken ?: "",
                                        name = data.username,
                                    ),
                                )
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = data.avatarUrl,
                            contentDescription = "头像",
                            modifier = Modifier
                                .size(64.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                                .clip(CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = data.username,
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.testTag(ACCOUNT_SETTINGS_PROFILE_NAME_TAG),
                        )
                        Spacer(Modifier.weight(1f))
                        if (launchQrScanner != null) {
                            AppFilledTonalIconButton(
                                onClick = launchQrScanner,
                                modifier = Modifier.size(40.dp).testTag(ACCOUNT_SETTINGS_SCAN_TAG),
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "扫码登录")
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        AppFilledTonalIconButton(
                            onClick = {
                                showLogoutDialog = true
                            },
                            modifier = Modifier.size(40.dp),
                            colors = IconButtonDefaults.iconButtonColors().copy(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "退出登录",
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                } else {
                    SettingItemGroup(dividerStyle = SettingGroupDividerStyle.IconAligned) {
                        SettingItem(
                            title = { Text("登录知乎") },
                            icon = { Icon(Icons.AutoMirrored.Filled.Login, null) },
                            iconTileColor = glassTokens.settingIconBlue,
                            rowKind = SettingRowKind.Navigation,
                            modifier = Modifier.testTag(ACCOUNT_SETTINGS_LOGIN_ITEM_TAG),
                            onClick = {
                                requestLogin()
                            },
                        )
                    }
                }

                if (useDuo3HomeAccount) {
                    val shortcutOuterCorner = when (uiStyle) {
                        UiStyle.Miuix -> 16.dp
                        UiStyle.LiquidGlass -> glassTokens.formGroupCornerRadius
                        UiStyle.Material3 -> 24.dp
                    }
                    val shortcutTileCorner = when (uiStyle) {
                        UiStyle.Miuix -> 12.dp
                        UiStyle.LiquidGlass -> 16.dp
                        UiStyle.Material3 -> 4.dp
                    }
                    val shortcutTileBg = when (uiStyle) {
                        UiStyle.Miuix -> MaterialTheme.colorScheme.surfaceContainer
                        UiStyle.LiquidGlass -> glassTokens.contentSurface
                        UiStyle.Material3 -> MaterialTheme.colorScheme.primaryContainer
                    }
                    val shortcutTileFg = when (uiStyle) {
                        UiStyle.Material3 -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Row(
                        Modifier
                            .padding(horizontal = if (uiStyle == UiStyle.Miuix) 12.dp else 16.dp)
                            .padding(top = 16.dp, bottom = 24.dp)
                            .clip(RoundedCornerShape(shortcutOuterCorner)),
                        horizontalArrangement = Arrangement.spacedBy(if (uiStyle == UiStyle.Material3) 2.dp else 8.dp),
                    ) {
                        if (data.login) {
                            Column(
                                Modifier
                                    .testTag(ACCOUNT_SETTINGS_SHORTCUT_COLLECTIONS_TAG)
                                    .weight(1f)
                                    .clip(RoundedCornerShape(shortcutTileCorner))
                                    .background(shortcutTileBg)
                                    .clickable {
                                        data.urlToken?.let { navigator.onNavigate(Collections(it)) }
                                    }.padding(8.dp, 16.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    Icons.Default.Bookmark,
                                    null,
                                    tint = if (uiStyle == UiStyle.LiquidGlass) glassTokens.settingIconOrange else shortcutTileFg,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "收藏夹",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = shortcutTileFg,
                                )
                            }
                            Column(
                                Modifier
                                    .testTag(ACCOUNT_SETTINGS_SHORTCUT_SUBSCRIPTIONS_TAG)
                                    .weight(1f)
                                    .clip(RoundedCornerShape(shortcutTileCorner))
                                    .background(shortcutTileBg)
                                    .clickable {
                                        navigator.onNavigate(
                                            Person(
                                                id = data.id,
                                                urlToken = data.urlToken ?: "",
                                                name = data.username,
                                                jumpTo = "关注订阅",
                                            ),
                                        )
                                    }.padding(8.dp, 16.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    Icons.Default.Groups,
                                    null,
                                    tint = if (uiStyle == UiStyle.LiquidGlass) glassTokens.settingIconTeal else shortcutTileFg,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "关注订阅",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = shortcutTileFg,
                                )
                            }
                            Column(
                                Modifier
                                    .testTag(ACCOUNT_SETTINGS_SHORTCUT_NOTIFICATION_TAG)
                                    .weight(1f)
                                    .clip(RoundedCornerShape(shortcutTileCorner))
                                    .background(shortcutTileBg)
                                    .clickable {
                                        onDismissRequest()
                                        navigator.onNavigate(Notification)
                                    }.padding(8.dp, 16.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (showUnreadBadge && unreadCount > 0) {
                                            Badge { Text(unreadCount.toString()) }
                                        }
                                    },
                                ) {
                                    Icon(
                                        Icons.Default.Notifications,
                                        null,
                                        tint = if (uiStyle == UiStyle.LiquidGlass) glassTokens.settingIconRed else shortcutTileFg,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "通知",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = shortcutTileFg,
                                )
                            }
                            if (shouldShowAccountHistoryShortcut(useDuo3HomeAccount, selectedBottomBarItemKeys)) {
                                Column(
                                    Modifier
                                        .testTag(ACCOUNT_SETTINGS_SHORTCUT_HISTORY_TAG)
                                        .weight(1f)
                                        .clip(RoundedCornerShape(shortcutTileCorner))
                                        .background(shortcutTileBg)
                                        .clickable {
                                            onDismissRequest()
                                            navigator.onNavigateTopLevel(OnlineHistory)
                                        }.padding(8.dp, 16.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(
                                        Icons.Default.History,
                                        null,
                                        tint = if (uiStyle == UiStyle.LiquidGlass) glassTokens.settingIconBlue else shortcutTileFg,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "浏览历史",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = shortcutTileFg,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.height(16.dp))
                    SettingItemGroup(dividerStyle = SettingGroupDividerStyle.IconAligned) {
                        if (data.login) {
                            SettingItem(
                                title = { Text("查看收藏夹") },
                                icon = { Icon(Icons.Default.BookmarkBorder, null) },
                                iconTileColor = glassTokens.settingIconOrange,
                                rowKind = SettingRowKind.Navigation,
                                onClick = {
                                    data.urlToken?.let { navigator.onNavigate(Collections(it)) }
                                },
                            )
                            SettingItem(
                                title = { Text("查看关注订阅") },
                                description = { Text("话题、问题、专栏和收藏夹") },
                                icon = { Icon(Icons.Default.Groups, null) },
                                iconTileColor = glassTokens.settingIconTeal,
                                rowKind = SettingRowKind.Navigation,
                                modifier = Modifier.testTag(ACCOUNT_SETTINGS_SHORTCUT_SUBSCRIPTIONS_TAG),
                                onClick = {
                                    navigator.onNavigate(
                                        Person(
                                            id = data.id,
                                            urlToken = data.urlToken ?: "",
                                            name = data.username,
                                            jumpTo = "关注订阅",
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }

                Column(Modifier.padding(horizontal = if (uiStyle == UiStyle.Miuix) 12.dp else 16.dp)) {
                    Surface(
                        modifier = Modifier
                            .height(42.dp)
                            .testTag(ACCOUNT_SETTINGS_SEARCH_TAG),
                        shape = RoundedCornerShape(
                            when (uiStyle) {
                                UiStyle.Miuix -> 16.dp
                                UiStyle.LiquidGlass -> glassTokens.formGroupCornerRadius
                                UiStyle.Material3 -> 24.dp
                            },
                        ),
                        color = when (uiStyle) {
                            UiStyle.Miuix -> MaterialTheme.colorScheme.surfaceContainer
                            UiStyle.LiquidGlass -> glassTokens.contentSurface
                            UiStyle.Material3 -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        onClick = {
                            navigator.onNavigate(Account.SettingsSearch)
                        },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = "搜索",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "搜索设置项",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }

                SettingItemGroup(dividerStyle = SettingGroupDividerStyle.IconAligned) {
                    if (data.login) {
                        SettingItem(
                            title = { Text("身份管理") },
                            description = { Text("创建马甲号或切换当前账号") },
                            icon = { Icon(Icons.Default.SwitchAccount, null) },
                            iconTileColor = glassTokens.settingIconBlue,
                            rowKind = SettingRowKind.Navigation,
                            modifier = Modifier.testTag(ACCOUNT_SETTINGS_IDENTITY_MANAGEMENT_TAG),
                            onClick = { navigator.onNavigate(Account.IdentityManagement) },
                        )
                    }

                    SettingItem(
                        title = { Text("外观与阅读体验") },
                        description = { Text("主题颜色、字体大小等") },
                        icon = { Icon(Icons.Default.Palette, null) },
                        iconTileColor = glassTokens.settingIconBlue,
                        rowKind = SettingRowKind.Navigation,
                        modifier = Modifier.testTag(ACCOUNT_SETTINGS_APPEARANCE_TAG),
                        onClick = { navigator.onNavigate(Account.AppearanceSettings()) },
                    )

                    if (readingPlayerSupported) {
                        SettingItem(
                            title = { Text("朗读与播放") },
                            description = { Text("朗读内容、播放队列与条目过渡") },
                            icon = { Icon(Icons.AutoMirrored.Filled.VolumeUp, null) },
                            iconTileColor = glassTokens.settingIconPurple,
                            rowKind = SettingRowKind.Navigation,
                            modifier = Modifier.testTag(ACCOUNT_SETTINGS_READING_TAG),
                            onClick = { navigator.onNavigate(Account.ReadingSettings) },
                        )
                    }

                    SettingItem(
                        title = { Text("推荐系统与内容过滤") },
                        description = { Text("推荐、智能过滤、关键词屏蔽等") },
                        icon = { Icon(Icons.Default.FilterAlt, null) },
                        iconTileColor = glassTokens.settingIconOrange,
                        rowKind = SettingRowKind.Navigation,
                        modifier = Modifier.testTag(ACCOUNT_SETTINGS_RECOMMEND_TAG),
                        onClick = { navigator.onNavigate(Account.RecommendSettings()) },
                    )

                    SettingItem(
                        title = { Text("系统与更新") },
                        description = { Text("GitHub、更新设置等") },
                        icon = { Icon(Icons.Default.Settings, null) },
                        iconTileColor = glassTokens.settingIconNeutral,
                        rowKind = SettingRowKind.Navigation,
                        modifier = Modifier.testTag(ACCOUNT_SETTINGS_SYSTEM_TAG),
                        onClick = { navigator.onNavigate(Account.SystemAndUpdateSettings()) },
                    )

                    AnimatedVisibility(isDeveloper) {
                        SettingItem(
                            title = { Text("开发者选项") },
                            icon = { Icon(Icons.Default.Code, null) },
                            iconTileColor = glassTokens.settingIconNeutral,
                            rowKind = SettingRowKind.Navigation,
                            modifier = Modifier.testTag(ACCOUNT_SETTINGS_DEVELOPER_TAG),
                            onClick = { navigator.onNavigate(Account.DeveloperSettings) },
                        )
                    }
                }

                val updateState by systemUpdateState.collectAsState()
                LaunchedEffect(updateState) {
                    if (updateState is SystemUpdateState.UpdateAvailable) {
                        val state = updateState as SystemUpdateState.UpdateAvailable
                        val versionType = if (state.isNightly) "Nightly版本" else "正式版本"
                        userMessages.showShortMessage("发现新$versionType ${state.version}")
                    }
                    if (updateState is SystemUpdateState.Error) {
                        userMessages.showLongMessage("检查更新失败: ${(updateState as SystemUpdateState.Error).message}")
                    }
                }

                SettingItemGroup(
                    title = "关于",
                    dividerStyle = SettingGroupDividerStyle.IconAligned,
                    footer = { Text("本软件仅供学习交流使用，应用内内容由知乎网站提供，著作权归其对应作者所有。") },
                ) {
                    SettingItem(
                        title = { Text("知乎++") },
                        description = { Text("版本号：$versionInfo") },
                        iconPresentation = SettingIconPresentation.Avatar,
                        icon = {
                            Image(
                                painterResource(Res.drawable.ic_launcher_foreground),
                                contentDescription = null,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .size(32.dp),
                            )
                        },
                        modifier = Modifier.combinedClickable(
                            enabled = true,
                            onClick = {
                                clickTimes++
                                if (clickTimes == 5) {
                                    clickTimes = 0
                                    isDeveloper = true
                                    userMessages.showShortMessage("You are now a developer")
                                }
                            },
                            onLongClick = {
                                copyPlainText("version", versionInfo)
                                userMessages.showShortMessage("已复制版本号")
                            },
                        ),
                    )
                    SettingItem(
                        title = { Text("GitHub 项目地址") },
                        description = { Text("https://github.com/zly2006/zhihu-plus-plus") },
                        icon = { Icon(painterResource(Res.drawable.ic_github_24dp), null) },
                        iconTileColor = glassTokens.settingIconNeutral,
                        onClick = {
                            openSystemUrl("https://github.com/zly2006/zhihu-plus-plus")
                        },
                        endAction = {
                            Icon(
                                Icons.Default.ArrowOutward,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )

                    SettingItem(
                        title = { Text("项目协议") },
                        description = { Text("AGPL-3.0-only") },
                        icon = { Icon(painterResource(Res.drawable.ic_license_24dp), null) },
                        iconTileColor = glassTokens.settingIconTeal,
                        onClick = {
                            openSystemUrl("https://github.com/zly2006/zhihu-plus-plus/blob/master/LICENSE")
                        },
                        endAction = {
                            Icon(
                                Icons.Default.ArrowOutward,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                    SettingItem(
                        title = { Text("开源许可") },
                        description = { Text("查看第三方组件许可证") },
                        icon = { Icon(painterResource(Res.drawable.ic_license_24dp), null) },
                        iconTileColor = glassTokens.settingIconBlue,
                        rowKind = SettingRowKind.Navigation,
                        modifier = Modifier.testTag(ACCOUNT_SETTINGS_LICENSES_TAG),
                        onClick = { navigator.onNavigate(Account.OpenSourceLicenses) },
                    )
                }
            }
            if (uiStyle == UiStyle.LiquidGlass && !isEmbeddedOverlay) {
                val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                if (statusBarTop > 0.dp) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(statusBarTop + 20.dp)
                            .drawBehind {
                                val fraction = (scrollState.value / 80f).coerceIn(0f, 1f)
                                if (fraction > 0.01f && size.height > 0f) {
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0f to glassTokens.canvas.copy(alpha = 0.96f * fraction),
                                                0.78f to glassTokens.canvas.copy(alpha = 0.84f * fraction),
                                                1f to glassTokens.canvas.copy(alpha = 0f),
                                            ),
                                            startY = 0f,
                                            endY = size.height,
                                        ),
                                    )
                                }
                            },
                    )
                }
            }
        }
    }

    if (showLogoutDialog) {
        AppAlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            isDestructive = true,
            title = { Text("退出登录") },
            text = {
                Text(
                    if (accountStore.accounts.size > 1) {
                        "确定退出并移除当前登录账号吗？退出后会自动切换到另一个已保存账号。"
                    } else {
                        "确定要退出登录吗？"
                    },
                )
            },
            confirmButton = {
                AppTextButton(
                    onClick = {
                        accountStore.clear()
                        showLogoutDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text("退出")
                }
            },
            dismissButton = {
                AppTextButton(onClick = { showLogoutDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}
