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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.MarkUnreadChatAlt
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.github.zly2006.zhihu.i18n.FeedStrings
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.WriteAnswerChooser
import com.github.zly2006.zhihu.navigation.WriteArticle
import com.github.zly2006.zhihu.navigation.WritePin
import com.github.zly2006.zhihu.navigation.WriteQuestion
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.theme.LocalAppTheme
import com.github.zly2006.zhihu.theme.ThemeMode
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppPageHeader
import com.github.zly2006.zhihu.ui.components.AppSearchBar
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.state.AccountUiState
import com.github.zly2006.zhihu.updater.SystemUpdateState

@Composable
internal fun AccountSettingSecuritySection(
    loggedIn: Boolean,
    onNavigate: (NavDestination) -> Unit,
) {
    SettingItemGroup(title = ReaderStrings.accountSecurity) {
        if (loggedIn) {
            SettingItem(
                title = { Text(ReaderStrings.accountsIdentities) },
                description = { Text(ReaderStrings.accountsIdentitiesDescription) },
                icon = { AppIcon(Icons.Default.SwitchAccount, null) },
                modifier = Modifier.testTag(ACCOUNT_SETTINGS_IDENTITY_MANAGEMENT_TAG),
                onClick = { onNavigate(Account.IdentityManagement) },
            )
        }
        SettingItem(
            title = { Text(ReaderStrings.accountMaintenance) },
            description = { Text(ReaderStrings.accountMaintenanceDescription) },
            icon = { AppIcon(Icons.Default.ManageAccounts, null) },
            modifier = Modifier.testTag(ACCOUNT_SETTINGS_DEVELOPER_TAG),
            onClick = { onNavigate(Account.AccountTools) },
        )
    }
}

@Composable
internal fun AccountSettingDisplaySection(
    fontSize: Int,
    lineHeight: Int,
    readingPlayerSupported: Boolean,
    onNavigate: (NavDestination) -> Unit,
) {
    SettingItemGroup(title = ReaderStrings.displayReading) {
        SettingItem(
            title = { Text(ReaderStrings.appearance) },
            description = { Text(appearanceSummary()) },
            icon = { AppIcon(Icons.Default.Palette, null) },
            modifier = Modifier.testTag(ACCOUNT_SETTINGS_APPEARANCE_TAG),
            onClick = { onNavigate(Account.AppearanceSettings()) },
        )
        SettingItem(
            title = { Text(ReaderStrings.navigationInteraction) },
            description = { Text(ReaderStrings.navigationDescription) },
            icon = { AppIcon(Icons.Default.Explore, null) },
            modifier = Modifier.testTag("accountSettings.navigation"),
            onClick = { onNavigate(Account.NavigationSettings()) },
        )
        SettingItem(
            title = { Text(ReaderStrings.readingLayout) },
            description = { Text(ReaderStrings.readingLayoutSummary(fontSize, lineHeight)) },
            icon = { AppIcon(Icons.Default.Book, null) },
            modifier = Modifier.testTag("accountSettings.readingLayout"),
            onClick = { onNavigate(Account.ReadingSettings()) },
        )
        if (readingPlayerSupported) {
            SettingItem(
                title = { Text(ReaderStrings.readingPlayback) },
                description = { Text(ReaderStrings.readingPlaybackDescription) },
                icon = { AppIcon(Icons.AutoMirrored.Filled.VolumeUp, null) },
                modifier = Modifier.testTag(ACCOUNT_SETTINGS_READING_TAG),
                onClick = { onNavigate(Account.ReadingPlaybackSettings()) },
            )
        }
    }
}

@Composable
private fun appearanceSummary(): String {
    val mode = when (LocalAppTheme.current.snapshot.themeMode) {
        ThemeMode.SYSTEM -> ReaderStrings.themeSystem
        ThemeMode.LIGHT -> ReaderStrings.themeLight
        ThemeMode.DARK -> ReaderStrings.themeDark
    }
    return "${LocalAppTheme.current.style.displayName} · $mode"
}

@Composable
internal fun AccountSettingHeader() {
    AppPageHeader(
        title = ReaderStrings.accountSettings,
        subtitle = ReaderStrings.accountSettingsDescription,
        modifier = Modifier.testTag(ACCOUNT_SETTINGS_SCROLL_TAG + ":header"),
    )
}

@Composable
internal fun AccountSettingQuickAccessSection(
    data: AccountUiState,
    showUnreadBadge: Boolean,
    unreadCount: Int,
    showHistoryShortcut: Boolean,
    onOpenCollections: (String) -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenNotification: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    AccountQuickAccessRow(
        actions = buildList {
            data.urlToken?.let { token ->
                add(
                    AccountQuickAccessAction(
                        label = ReaderStrings.collections,
                        icon = Icons.Default.Bookmark,
                        testTag = ACCOUNT_SETTINGS_SHORTCUT_COLLECTIONS_TAG,
                        onClick = { onOpenCollections(token) },
                    ),
                )
            }
            add(
                AccountQuickAccessAction(
                    label = ReaderStrings.subscriptions,
                    icon = Icons.Default.Groups,
                    testTag = ACCOUNT_SETTINGS_SHORTCUT_SUBSCRIPTIONS_TAG,
                    onClick = onOpenSubscriptions,
                ),
            )
            add(
                AccountQuickAccessAction(
                    label = ReaderStrings.notifications,
                    icon = Icons.Default.Notifications,
                    testTag = ACCOUNT_SETTINGS_SHORTCUT_NOTIFICATION_TAG,
                    badgeCount = if (showUnreadBadge) unreadCount else 0,
                    onClick = onOpenNotification,
                ),
            )
            if (showHistoryShortcut) {
                add(
                    AccountQuickAccessAction(
                        label = ReaderStrings.browsingHistory,
                        icon = Icons.Default.History,
                        testTag = ACCOUNT_SETTINGS_SHORTCUT_HISTORY_TAG,
                        // 历史不在底栏时走普通页面，避免顶层导航回退到主页。
                        onClick = onOpenHistory,
                    ),
                )
            }
        },
    )
}

@Composable
internal fun AccountSettingLoginSection(
    showHistoryShortcut: Boolean,
    onLogin: () -> Unit,
    onOpenHistory: () -> Unit,
    description: String? = null,
) {
    SettingItemGroup {
        SettingItem(
            title = { Text(ReaderStrings.signInZhihu) },
            description = description?.let { { Text(it) } },
            icon = { AppIcon(Icons.AutoMirrored.Filled.Login, null) },
            modifier = Modifier.testTag(ACCOUNT_SETTINGS_LOGIN_ITEM_TAG),
            onClick = onLogin,
        )
        if (showHistoryShortcut) {
            SettingItem(
                title = { Text(ReaderStrings.browsingHistory) },
                description = { Text(ReaderStrings.historySignInNotice) },
                icon = { AppIcon(Icons.Default.History, null) },
                modifier = Modifier.testTag(ACCOUNT_SETTINGS_SHORTCUT_HISTORY_TAG),
                onClick = onOpenHistory,
            )
        }
    }
}

@Composable
internal fun AccountSettingCreateSection(onNavigate: (NavDestination) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    SettingItemGroup {
        SettingItem(
            title = { Text(FeedStrings.create) },
            icon = { AppIcon(Icons.Default.Add, contentDescription = null) },
            onClick = { expanded = !expanded },
            endAction = {
                AppIcon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(AppDimens.SettingChevronSize),
                    tint = LocalAppSkinTokens.current.onSurfaceVariantActions,
                )
            },
            modifier = Modifier
                .testTag(ACCOUNT_SETTINGS_CREATE_TAG)
                .semantics { stateDescription = if (expanded) FeedStrings.expanded else FeedStrings.collapsed },
        )
        if (expanded) {
            AccountCreateAction(
                title = FeedStrings.askQuestion,
                hint = FeedStrings.askQuestionHint,
                icon = Icons.AutoMirrored.Default.HelpOutline,
                tag = "question",
            ) { onNavigate(WriteQuestion) }
            AccountCreateAction(
                title = FeedStrings.writeAnswer,
                hint = FeedStrings.writeAnswerHint,
                icon = Icons.Default.Edit,
                tag = "answer",
            ) { onNavigate(WriteAnswerChooser(defaultSelectedPage = 1)) }
            AccountCreateAction(
                title = FeedStrings.writeArticle,
                hint = FeedStrings.writeArticleHint,
                icon = Icons.Default.Description,
                tag = "article",
            ) { onNavigate(WriteArticle) }
            AccountCreateAction(
                title = FeedStrings.writePin,
                hint = FeedStrings.writePinHint,
                icon = Icons.Default.MarkUnreadChatAlt,
                tag = "pin",
            ) { onNavigate(WritePin()) }
        }
    }
}

@Composable
private fun AccountCreateAction(title: String, hint: String, icon: ImageVector, tag: String, onClick: () -> Unit) {
    SettingItem(
        title = { Text(title) },
        description = { Text(hint) },
        icon = { AppIcon(icon, contentDescription = null) },
        modifier = Modifier.testTag("$ACCOUNT_SETTINGS_CREATE_TAG.$tag"),
        onClick = onClick,
    )
}

@Composable
internal fun AccountSettingSearch(
    onClick: () -> Unit,
) {
    AppSearchBar(
        hint = ReaderStrings.searchSettings,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = AppDimens.PageHorizontalPadding,
                vertical = AppDimens.Space8,
            ).testTag(ACCOUNT_SETTINGS_SEARCH_TAG),
    )
}

@Composable
internal fun AccountSettingContentSection(
    onOpenFeedSettings: () -> Unit,
    onOpenRecommendSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    SettingItemGroup(title = ReaderStrings.contentPrivacy) {
        SettingItem(
            title = { Text(ReaderStrings.recommendationsFeed) },
            description = { Text(ReaderStrings.feedDescription) },
            icon = { AppIcon(Icons.Default.DynamicFeed, null) },
            modifier = Modifier.testTag("accountSettings.feed"),
            onClick = onOpenFeedSettings,
        )
        SettingItem(
            title = { Text(ReaderStrings.contentFiltering) },
            description = { Text(ReaderStrings.filteringDescription) },
            icon = { AppIcon(Icons.Default.FilterAlt, null) },
            modifier = Modifier.testTag(ACCOUNT_SETTINGS_RECOMMEND_TAG),
            onClick = onOpenRecommendSettings,
        )
        SettingItem(
            title = { Text(ReaderStrings.notificationSettings) },
            description = { Text(ReaderStrings.notificationsDescription) },
            icon = { AppIcon(Icons.Default.Notifications, null) },
            onClick = onOpenNotificationSettings,
        )
    }
}

@Composable
internal fun AccountSettingSystemSection(
    updateState: SystemUpdateState,
    onOpenSystemSettings: () -> Unit,
) {
    SettingItemGroup(title = ReaderStrings.system) {
        SettingItem(
            title = { Text(ReaderStrings.systemUpdates) },
            description = { SystemUpdateSummary(updateState) },
            icon = { AppIcon(Icons.Default.Settings, null) },
            modifier = Modifier.testTag(ACCOUNT_SETTINGS_SYSTEM_TAG),
            onClick = onOpenSystemSettings,
        )
    }
}

@Composable
private fun SystemUpdateSummary(state: SystemUpdateState) {
    when (state) {
        is SystemUpdateState.UpdateAvailable -> {
            Text(
                ReaderStrings.updateAvailable(state.version),
                color = MaterialTheme.colorScheme.primary,
            )
        }

        is SystemUpdateState.Web -> {
            val candidate = state.snapshot.candidate
            if (candidate == null) {
                Text(ReaderStrings.systemUpdatesDescription)
            } else {
                Text(
                    ReaderStrings.updateAvailable(candidate.versionName),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        is SystemUpdateState.Downloading -> {
            Text(ReaderStrings.updateDownloading(state.update.version))
        }

        is SystemUpdateState.Downloaded -> {
            Text(
                ReaderStrings.updateReady(state.update.version),
                color = MaterialTheme.colorScheme.primary,
            )
        }

        is SystemUpdateState.Error -> {
            Text(
                ReaderStrings.updateFailed(state.message),
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        else -> {
            Text(ReaderStrings.systemUpdatesDescription)
        }
    }
}

@Composable
internal fun AccountSettingLogoutDialog(
    accountCount: Int,
    error: String?,
    busy: Boolean = false,
    confirmEnabled: Boolean,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(ReaderStrings.signOut) },
        text = {
            Column {
                Text(
                    if (accountCount > 1) {
                        ReaderStrings.signOutRemoveConfirmation
                    } else {
                        ReaderStrings.signOutConfirmation
                    },
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            AppTextButton(
                enabled = confirmEnabled,
                onClick = onConfirm,
            ) {
                Text(ReaderStrings.confirmSignOut)
            }
        },
        dismissButton = {
            AppTextButton(enabled = !busy, onClick = onCancel) {
                Text(ReaderStrings.cancel)
            }
        },
    )
}
