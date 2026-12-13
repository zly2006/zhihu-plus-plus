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

package com.github.zly2006.zhihu.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import com.github.zly2006.zhihu.i18n.AccountStrings
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.components.AppCompactTopBar
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppSegmentedControl
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.appGroupedPageBackground
import com.github.zly2006.zhihu.ui.rememberSetting

internal const val ZHIHU_TERMS_URL = "https://www.zhihu.com/term/zhihu-terms"
internal const val ZHIHU_PRIVACY_URL = "https://www.zhihu.com/term/privacy"
internal const val ZHIHU_OFFICIAL_APP_URL = "https://www.zhihu.com/app/"
internal const val LOGIN_BACK_TAG = "login_back"

enum class LoginMethod(
    private val labelText: () -> String,
    val tag: String,
) {
    Phone({ AccountStrings.loginPhone }, "login_mode_phone"),
    Qr({ AccountStrings.loginQr }, "login_mode_qr"),
    Web({ AccountStrings.loginWebFallback }, "login_mode_web"),
    ;

    val label: String get() = labelText()
}

/** 平台能力检查只读取本机桥状态，不自动请求账号或发起登录。 */
@Composable
internal expect fun LoginMethodReady(method: LoginMethod): Boolean

@Composable
expect fun QrLoginPane()

@Composable
expect fun WebLoginPane()

/** 手机表单状态跨登录方式切换保留；onBack=null 表示根页面入口。 */
@Composable
fun LoginScreen(
    onLoginComplete: () -> Unit,
    onOpenTelemetrySettings: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val uriHandler = LocalUriHandler.current
    val settings = rememberSettingsStore()
    val phoneLoginState = rememberPhoneLoginState()
    var noticesConfirmed by rememberSetting(settings, "loginNoticesConfirmed", false)
    val accountStore = rememberZhihuAccountStore()
    val hasExistingAccount = remember(accountStore) { accountStore.accounts.any { it.session.login } }
    val pageOwner = remember(accountStore) { accountStore.client }
    val loginReceipt by accountStore.loginSuccessReceipt.collectAsState()

    if (!noticesConfirmed && !hasExistingAccount) {
        LoginWelcomeStage(
            onBack = onBack,
            onOpenTerms = { uriHandler.openUri(ZHIHU_TERMS_URL) },
            onOpenTelemetrySettings = onOpenTelemetrySettings,
            onOpenOfficialApp = { uriHandler.openUri(ZHIHU_OFFICIAL_APP_URL) },
            onConfirm = { noticesConfirmed = true },
        )
        return
    }
    LoginMethodsStage(
        onBack = onBack,
        onContinueAsGuest = {
            settings.putBoolean("loginForRecommendation", false)
            onLoginComplete()
        },
        phoneLoginState = phoneLoginState,
    ) {
        loginReceipt?.takeIf { !accountStore.isBrowserPlatform || pageOwner.isCurrent }?.let { receipt ->
            val complete = { if (accountStore.consumeLoginSuccess(receipt)) onLoginComplete() }
            AppDialog(
                onDismissRequest = complete,
                title = AccountStrings.loginSuccess,
                summary = AccountStrings.loginWelcome(receipt.username),
                confirmText = AccountStrings.confirm,
                onConfirm = complete,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LoginMethodsStage(
    onBack: (() -> Unit)?,
    onContinueAsGuest: () -> Unit,
    phoneLoginState: PhoneLoginState,
    overlays: @Composable () -> Unit,
) {
    val methods = LoginMethod.entries
    var selectedMethod by rememberSaveable { mutableStateOf(LoginMethod.Phone) }
    val background = appGroupedPageBackground()
    AppScaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = background,
        topBar = {
            if (selectedMethod == LoginMethod.Web) {
                AppCompactTopBar(
                    title = AccountStrings.loginWeb,
                    onBack = onBack,
                    backTag = LOGIN_BACK_TAG,
                    containerColor = background,
                    actions = {
                        AppTextButton(
                            text = AccountStrings.loginOtherMethods,
                            onClick = { selectedMethod = LoginMethod.Phone },
                            modifier = Modifier.testTag("login_method_return"),
                        )
                    },
                )
            } else {
                AppCompactTopBar(
                    title = AccountStrings.loginTitle,
                    onBack = onBack,
                    backTag = LOGIN_BACK_TAG,
                    containerColor = background,
                    actions = {
                        AppTextButton(
                            text = AccountStrings.loginGuest,
                            onClick = onContinueAsGuest,
                            modifier = Modifier.testTag("login_guest"),
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        if (selectedMethod == LoginMethod.Web) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .testTag("login_web_content"),
            ) {
                WebLoginPane()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = AppDimens.ContentMaxWidth)
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(
                            horizontal = AppDimens.PageHeaderM3eHorizontalPadding,
                            vertical = AppDimens.Space4,
                        ),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.Space12),
                ) {
                    AppSegmentedControl(
                        options = methods.map(LoginMethod::label),
                        selectedIndex = methods.indexOf(selectedMethod),
                        onSelect = { selectedMethod = methods[it] },
                        modifier = Modifier.testTag("login_mode_selector"),
                        testTags = methods.map(LoginMethod::tag),
                        enabled = !phoneLoginState.isBusy,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        if (LoginMethodReady(selectedMethod)) {
                            if (selectedMethod == LoginMethod.Phone) {
                                PhoneLoginPane(phoneLoginState)
                            } else {
                                QrLoginPane()
                            }
                        }
                    }
                }
            }
        }
        overlays()
    }
}
