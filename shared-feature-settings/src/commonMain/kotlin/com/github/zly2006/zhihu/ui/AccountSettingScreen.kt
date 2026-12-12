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

import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Collections
import com.github.zly2006.zhihu.navigation.HistoryRoute
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.navigation.Person
import com.github.zly2006.zhihu.navigation.WebPage
import com.github.zly2006.zhihu.navigation.requestLoginNavigation
import com.github.zly2006.zhihu.platform.platformBottomBarItemLimit
import com.github.zly2006.zhihu.reading.isReadingPlayerSupported
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppBottomSheet
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.components.SettingsContent
import com.github.zly2006.zhihu.ui.components.appGroupedPageBackground
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberAppBottomSheetState
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.ui.platform.rememberPlainTextClipboard
import com.github.zly2006.zhihu.ui.state.rememberAccountUiState
import com.github.zly2006.zhihu.ui.subscreens.BOTTOM_BAR_ITEMS_PREFERENCE_KEY
import com.github.zly2006.zhihu.ui.subscreens.PREF_FONT_SIZE
import com.github.zly2006.zhihu.ui.subscreens.PREF_LINE_HEIGHT
import com.github.zly2006.zhihu.ui.subscreens.SystemUpdateState
import com.github.zly2006.zhihu.ui.subscreens.defaultBottomBarSelectionKeys
import com.github.zly2006.zhihu.ui.subscreens.normalizeBottomBarSelection
import com.github.zly2006.zhihu.ui.subscreens.rememberSystemUpdateState
import com.github.zly2006.zhihu.ui.subscreens.shouldShowAccountHistoryShortcut
import com.github.zly2006.zhihu.updater.UpdateStep
import com.github.zly2006.zhihu.util.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import zhihu.uicomponents.generated.resources.Res
import zhihu.uicomponents.generated.resources.ic_github_24dp
import zhihu.uicomponents.generated.resources.ic_launcher_foreground
import zhihu.uicomponents.generated.resources.ic_license_24dp

const val ACCOUNT_SETTINGS_SCROLL_TAG = "accountSettings.scroll"
const val ACCOUNT_SETTINGS_LOGIN_ITEM_TAG = "accountSettings.loginItem"
const val ACCOUNT_SETTINGS_PROFILE_HEADER_TAG = "accountSettings.profileHeader"
const val ACCOUNT_SETTINGS_PROFILE_NAME_TAG = "accountSettings.profileName"
const val ACCOUNT_SETTINGS_PROFILE_RETRY_TAG = "accountSettings.profileRetry"
const val ACCOUNT_SETTINGS_SCAN_TAG = "accountSettings.scan"
const val ACCOUNT_SETTINGS_SHORTCUT_COLLECTIONS_TAG = "accountSettings.shortcutCollections"
const val ACCOUNT_SETTINGS_SHORTCUT_SUBSCRIPTIONS_TAG = "accountSettings.shortcutSubscriptions"
const val ACCOUNT_SETTINGS_SHORTCUT_NOTIFICATION_TAG = "accountSettings.shortcutNotification"
const val ACCOUNT_SETTINGS_SHORTCUT_HISTORY_TAG = "accountSettings.shortcutHistory"
const val ACCOUNT_SETTINGS_CREATE_TAG = "accountSettings.create"
const val ACCOUNT_SETTINGS_SHEET_TAG = "accountSettings.sheet"
const val ACCOUNT_SETTINGS_APPEARANCE_TAG = "accountSettings.appearance"
const val ACCOUNT_SETTINGS_READING_TAG = "accountSettings.reading"
const val ACCOUNT_SETTINGS_RECOMMEND_TAG = "accountSettings.recommend"
const val ACCOUNT_SETTINGS_SEARCH_TAG = "accountSettings.search"
const val ACCOUNT_SETTINGS_SYSTEM_TAG = "accountSettings.system"
const val ACCOUNT_SETTINGS_DEVELOPER_TAG = "accountSettings.developer"
const val ACCOUNT_SETTINGS_LICENSES_TAG = "accountSettings.licenses"
const val ACCOUNT_SETTINGS_IDENTITY_MANAGEMENT_TAG = "accountSettings.identityManagement"

@Composable
fun AccountSettingScreen(
    innerPadding: PaddingValues,
    unreadCount: Int = 0,
    showUnreadBadge: Boolean = true,
    onDismissRequest: () -> Unit = {},
    refreshAccountProfileOnEnter: Boolean = true,
    isActive: Boolean = true,
) = AccountSettingContent(
    innerPadding = innerPadding,
    unreadCount = unreadCount,
    showUnreadBadge = showUnreadBadge,
    refreshAccountProfileOnEnter = refreshAccountProfileOnEnter,
    isActive = isActive,
    onLeave = { action ->
        onDismissRequest()
        action()
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSettingSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    unreadCount: Int = 0,
    showUnreadBadge: Boolean = true,
) {
    if (!visible) return
    val sheetState = rememberAppBottomSheetState()
    val onDismiss by rememberUpdatedState(onDismissRequest)
    var dismissed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var navigationJob by remember { mutableStateOf<Job?>(null) }

    fun dismissOnce(afterDismiss: (() -> Unit)? = null) {
        if (dismissed || sheetState.isVisible) return
        dismissed = true
        onDismiss()
        afterDismiss?.invoke()
    }

    val miuix = settingSkinIsMiuix()
    AppBottomSheet(
        onDismissRequest = { dismissOnce() },
        modifier = Modifier.testTag(ACCOUNT_SETTINGS_SHEET_TAG),
        sheetState = sheetState,
        containerColor = if (miuix) appGroupedPageBackground() else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        AccountSettingContent(
            innerPadding = PaddingValues(AppDimens.ElevationNone),
            inheritPanelSurface = miuix,
            unreadCount = unreadCount,
            showUnreadBadge = showUnreadBadge,
            onLeave = { action ->
                if (!dismissed && navigationJob?.isActive != true) {
                    navigationJob = scope.launch {
                        if (sheetState.hide()) {
                            currentCoroutineContext().ensureActive()
                            dismissOnce(action)
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun AccountSettingContent(
    innerPadding: PaddingValues,
    unreadCount: Int,
    showUnreadBadge: Boolean,
    refreshAccountProfileOnEnter: Boolean = true,
    isActive: Boolean = true,
    inheritPanelSurface: Boolean = false,
    onLeave: (action: () -> Unit) -> Unit,
) {
    val navigator by rememberUpdatedState(LocalNavigator.current)
    val navigateAway: (NavDestination) -> Unit = { destination ->
        onLeave { navigator.onNavigate(destination) }
    }
    val accountStore = rememberZhihuAccountStore()
    val accountClient = accountStore.client
    val verification by accountClient.humanVerification.state.collectAsState()
    val accountState = rememberAccountUiState()
    val settings = rememberSettingsStore()
    val copyPlainText = rememberPlainTextClipboard()
    val userMessages = rememberUserMessageSink()
    val systemUpdateState = rememberSystemUpdateState()
    val updateState by systemUpdateState.collectAsState()
    val versionInfo = rememberAppVersionInfo()
    val readingPlayerSupported = isReadingPlayerSupported
    val launchQrScanner = if (isAccountQrScanSupported) rememberAccountQrScanAction() else null

    val bottomBarItemKeys by rememberObservedSetting(settings, BOTTOM_BAR_ITEMS_PREFERENCE_KEY) {
        getStringSet(BOTTOM_BAR_ITEMS_PREFERENCE_KEY, defaultBottomBarSelectionKeys(platformBottomBarItemLimit))
    }
    val showHistoryShortcut = shouldShowAccountHistoryShortcut(
        normalizeBottomBarSelection(
            bottomBarItemKeys,
            enforceMinimumSelection = true,
            maximumSelection = platformBottomBarItemLimit,
        ),
    )
    val fontSize by rememberObservedSetting(settings, PREF_FONT_SIZE) { getInt(PREF_FONT_SIZE, 100) }
    val lineHeight by rememberObservedSetting(settings, PREF_LINE_HEIGHT) { getInt(PREF_LINE_HEIGHT, 160) }
    val data by accountState
    var profileRefresh by remember(accountClient, data.id) { mutableStateOf(ProfileRefresh.Idle) }
    var profileRetryKey by remember(accountClient, data.id) { mutableIntStateOf(0) }
    val accountActions = rememberCoroutineScope()
    var signingOut by remember { mutableStateOf(false) }
    var logoutTarget by remember { mutableStateOf<ZhihuAccountClient?>(null) }
    var logoutError by remember { mutableStateOf<String?>(null) }
    val showLogoutDialog = logoutTarget != null
    LaunchedEffect(accountClient) {
        if (logoutTarget != null && logoutTarget !== accountClient) {
            logoutTarget = null
            logoutError = null
        }
    }
    val scrollState = rememberScrollState()
    val pageTurnTarget = rememberPageTurnTarget(
        scrollState = scrollState,
        enabled = isActive && !showLogoutDialog,
    )
    LaunchedEffect(accountClient, data.id, data.login, refreshAccountProfileOnEnter, profileRetryKey) {
        if (!refreshAccountProfileOnEnter || !data.login) {
            profileRefresh = ProfileRefresh.Idle
            return@LaunchedEffect
        }
        profileRefresh = if (profileRefresh == ProfileRefresh.Failed) ProfileRefresh.Retrying else ProfileRefresh.Silent
        val refreshed = try {
            if (accountClient.refreshAndSaveProfile() != null) ProfileRefresh.Idle else ProfileRefresh.Failed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            if (accountStore.client !== accountClient) return@LaunchedEffect
            AppLog.e("AccountSettingScreen", "Failed to refresh account profile", e)
            ProfileRefresh.Failed
        }
        currentCoroutineContext().ensureActive()
        if (accountStore.client === accountClient) profileRefresh = refreshed
    }

    LaunchedEffect(updateState) {
        if (accountStore.isBrowserPlatform) return@LaunchedEffect
        when (val state = updateState) {
            is SystemUpdateState.UpdateAvailable -> {
                val versionType = if (state.isNightly) ReaderStrings.nightlyRelease else ReaderStrings.stableRelease
                userMessages.showShortMessage(ReaderStrings.newReleaseAvailable(versionType, state.version))
            }
            is SystemUpdateState.Error -> if (state.step == UpdateStep.Check) {
                userMessages.showLongMessage(ReaderStrings.updateCheckFailed(state.message))
            }
            else -> {}
        }
    }

    AppScaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = if (inheritPanelSurface) Color.Transparent else appGroupedPageBackground(),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(innerPadding)
                .testTag(ACCOUNT_SETTINGS_SCROLL_TAG)
                .pageTurnViewportWithGuide(pageTurnTarget, PaddingValues())
                .verticalScroll(scrollState)
                .padding(padding),
        ) {
            SettingsContent {
                AccountSettingHeader()

                if (data.login) {
                    AccountProfileCard(
                        data = data,
                        refresh = profileRefresh,
                        onRetryRefresh = { profileRetryKey++ },
                        onOpenProfile = {
                            navigateAway(
                                Person(
                                    id = data.id,
                                    urlToken = data.urlToken ?: "",
                                    name = data.username,
                                ),
                            )
                        },
                        onScan = launchQrScanner,
                        onLogout = {
                            logoutTarget = accountClient
                            logoutError = null
                        },
                    )
                    AccountSettingQuickAccessSection(
                        data = data,
                        showUnreadBadge = showUnreadBadge,
                        unreadCount = unreadCount,
                        showHistoryShortcut = showHistoryShortcut,
                        onOpenCollections = { token -> navigateAway(Collections(token)) },
                        onOpenSubscriptions = {
                            navigateAway(
                                Person(
                                    id = data.id,
                                    urlToken = data.urlToken ?: "",
                                    name = data.username,
                                    jumpTo = "关注订阅",
                                ),
                            )
                        },
                        onOpenNotification = { navigateAway(Notification) },
                        onOpenHistory = { navigateAway(HistoryRoute()) },
                    )
                }
                if (!data.login) {
                    AccountSettingLoginSection(
                        showHistoryShortcut = showHistoryShortcut,
                        onLogin = { onLeave(::requestLoginNavigation) },
                        onOpenHistory = { navigateAway(HistoryRoute()) },
                    )
                }

                AccountSettingCreateSection(onNavigate = navigateAway)

                SettingItemGroup { PlatformLinkActions() }

                AccountSettingSearch(onClick = { navigateAway(Account.SettingsSearch) })

                AccountSettingSecuritySection(
                    loggedIn = data.login,
                    onNavigate = navigateAway,
                )

                AccountSettingDisplaySection(
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    readingPlayerSupported = readingPlayerSupported,
                    onNavigate = navigateAway,
                )

                AccountSettingContentSection(
                    onOpenFeedSettings = { navigateAway(Account.FeedSettings()) },
                    onOpenRecommendSettings = { navigateAway(Account.RecommendSettings()) },
                    onOpenNotificationSettings = { navigateAway(Notification.NotificationSettings()) },
                )

                AccountSettingSystemSection(
                    updateState = updateState,
                    onOpenSystemSettings = { navigateAway(Account.SystemAndUpdateSettings()) },
                )

                AccountSettingAboutSection(
                    versionInfo = versionInfo,
                    onCopyVersion = {
                        copyPlainText("version", versionInfo)
                        userMessages.showShortMessage(ReaderStrings.versionCopied)
                    },
                    openWebUrl = { navigateAway(WebPage(it)) },
                    onOpenCommunityCredits = { navigateAway(Account.CommunityCredits) },
                    onOpenLicenses = { navigateAway(Account.OpenSourceLicenses) },
                    onOpenWebDav = { navigateAway(Account.WebDavSync) },
                )
            }
        }
    }

    logoutTarget?.let { owner ->
        AccountSettingLogoutDialog(
            accountCount = accountStore.accounts.size,
            error = logoutError?.let { ReaderStrings.logoutFailed(it) },
            busy = signingOut,
            confirmEnabled = !signingOut && accountStore.client === owner && !verification.blocksSessionChange,
            onDismissRequest = {
                if (!signingOut) {
                    logoutTarget = null
                    logoutError = null
                }
            },
            onConfirm = {
                if (!signingOut && accountStore.client === owner && !owner.humanVerification.state.value.blocksSessionChange) {
                    accountActions.launch(start = CoroutineStart.UNDISPATCHED) {
                        signingOut = true
                        val accountsBefore = accountStore.accountsState.value
                        try {
                            if (accountStore.signOut(owner)) {
                                logoutTarget = null
                                logoutError = null
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (accountStore.accountsState.value === accountsBefore) {
                                /** 保存失败会重建可用客户端；账号快照未变时，确认和错误归还给恢复的客户端。 */
                                logoutTarget = accountStore.client
                                logoutError = e.message.orEmpty()
                            } else {
                                logoutTarget = null
                                logoutError = null
                            }
                        } finally {
                            signingOut = false
                        }
                    }
                }
            },
            onCancel = {
                logoutTarget = null
                logoutError = null
            },
        )
    }
}

@Composable
private fun AccountSettingAboutSection(
    versionInfo: String,
    onCopyVersion: () -> Unit,
    openWebUrl: (String) -> Unit,
    onOpenCommunityCredits: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenWebDav: () -> Unit,
) {
    SettingItemGroup(
        title = ReaderStrings.about,
        footer = { Text(ReaderStrings.aboutNotice) },
    ) {
        SettingItem(
            title = { Text(ReaderStrings.appName) },
            description = { Text(ReaderStrings.versionInfo(versionInfo)) },
            icon = {
                Image(
                    painterResource(Res.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier
                        .clip(CircleShape)
                        .size(AppDimens.IconSizeLarge),
                )
            },
            modifier = Modifier.combinedClickable(
                enabled = true,
                onClick = onCopyVersion,
                onLongClick = onCopyVersion,
            ),
        )
        SettingItem(
            title = { Text(ReaderStrings.githubProject) },
            description = { Text("https://github.com/zly2006/zhihu-plus-plus") },
            icon = { Icon(painterResource(Res.drawable.ic_github_24dp), null) },
            onClick = {
                openWebUrl("https://github.com/zly2006/zhihu-plus-plus")
            },
            endAction = {
                AppIcon(
                    Icons.Default.ArrowOutward,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
        SettingItem(
            title = { Text(ReaderStrings.projectLicense) },
            description = { Text("AGPL-3.0-only") },
            icon = { Icon(painterResource(Res.drawable.ic_license_24dp), null) },
            onClick = {
                openWebUrl("https://github.com/zly2006/zhihu-plus-plus/blob/master/LICENSE")
            },
            endAction = {
                AppIcon(
                    Icons.Default.ArrowOutward,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
        SettingItem(
            title = { Text(ReaderStrings.openSourceLicenses) },
            description = { Text(ReaderStrings.licensesDescription) },
            icon = { Icon(painterResource(Res.drawable.ic_license_24dp), null) },
            modifier = Modifier.testTag(ACCOUNT_SETTINGS_LICENSES_TAG),
            onClick = onOpenLicenses,
        )
        SettingItem(
            title = { Text(ReaderStrings.webdavSync) },
            description = { Text(ReaderStrings.webdavDescription) },
            icon = { AppIcon(Icons.Default.Cloud, null) },
            modifier = Modifier.testTag("accountSettings.webdav"),
            onClick = onOpenWebDav,
        )
        SettingItem(
            title = { Text(ReaderStrings.communityCredits) },
            description = { Text(ReaderStrings.communityCreditsDescription) },
            icon = { AppIcon(Icons.Default.Groups, null) },
            modifier = Modifier.testTag("accountSettings.communityCredits"),
            onClick = onOpenCommunityCredits,
        )
    }
}
