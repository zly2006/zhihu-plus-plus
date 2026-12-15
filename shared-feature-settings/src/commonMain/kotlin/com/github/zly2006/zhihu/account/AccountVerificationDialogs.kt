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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.DialogProperties
import com.github.zly2006.zhihu.data.feedbackText
import com.github.zly2006.zhihu.i18n.AccountStrings
import com.github.zly2006.zhihu.navigation.requestLoginNavigation
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppCompactTopBar
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppWindowDialog
import com.github.zly2006.zhihu.ui.components.RegisterOverlayBlur
import com.github.zly2006.zhihu.ui.platform.exportTestTagsForUiAutomation
import com.github.zly2006.zhihu.ui.platform.rememberPlainTextClipboard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountVerificationDialogs(
    client: ZhihuAccountClient,
    visible: Boolean = true,
    onLogin: () -> Unit = ::requestLoginNavigation,
) {
    val state by client.humanVerification.state.collectAsState()
    val loginPrompt by client.loginPrompt.collectAsState()
    if (visible && loginPrompt == SessionExpiryPrompt.SHOWING && state.phase == HumanVerificationPhase.ACTIVE) {
        AppDialog(
            title = AccountStrings.loginRequiredTitle,
            summary = AccountStrings.loginRequiredSummary,
            confirmText = AccountStrings.loginGo,
            dismissText = AccountStrings.later,
            onConfirm = {
                client.dismissLoginRequirement()
                onLogin()
            },
            onDismissRequest = client::dismissLoginRequirement,
            modifier = Modifier.testTag("login_requirement_prompt"),
        )
        return
    }
    val feedback by client.http403Log.pendingFeedback.collectAsState()
    val copyText = rememberPlainTextClipboard()
    val url = state.url
    val initialCookies = remember(client, url) { client.humanVerification.cookiesForPage() }
    val changedCookies = remember(client, url) { mutableMapOf<String, String>() }
    var readCookies by remember(client, url) { mutableStateOf<(suspend () -> Map<String, String>)?>(null) }
    var completing by remember(client, url) { mutableStateOf(false) }
    var completionError by remember(client, url) { mutableStateOf<(() -> String)?>(null) }
    val scope = rememberCoroutineScope()
    val accountStore = rememberZhihuAccountStore()
    val uriHandler = LocalUriHandler.current
    if (!visible) return

    when (state.phase) {
        HumanVerificationPhase.PROMPT -> {
            AppDialog(
                title = if (state.isZseCookieCollection) AccountStrings.zseCookieTitle else AccountStrings.verificationRequiredTitle,
                summary = if (state.isZseCookieCollection) AccountStrings.zseCookieSummary else AccountStrings.verificationRequiredSummary,
                confirmText = if (state.isZseCookieCollection) AccountStrings.zseCookieTitle else AccountStrings.verificationGo,
                confirmEnabled = !url.isNullOrBlank(),
                onConfirm = {
                    if (accountStore.isBrowserPlatform && !url.isNullOrBlank()) {
                        uriHandler.openUri(url)
                        client.humanVerification.dismiss()
                    } else {
                        client.humanVerification.begin()
                    }
                },
                onDismissRequest = {},
                modifier = Modifier.testTag("human_verification_prompt"),
            )
        }

        HumanVerificationPhase.VERIFYING -> {
            if (url.isNullOrBlank()) {
                AppDialog(
                    title = AccountStrings.verificationOpenFailed,
                    summary = AccountStrings.verificationUrlMissingSummary,
                    confirmText = AccountStrings.verificationUrlMissing,
                    confirmEnabled = false,
                    onConfirm = {},
                    onDismissRequest = {},
                )
                return
            }

            fun complete(automaticallyVerified: Boolean) {
                if (!completing && client.humanVerification.state.value.phase == HumanVerificationPhase.VERIFYING) {
                    completing = true
                    completionError = null
                    scope.launch {
                        try {
                            checkNotNull(readCookies).invoke().forEach { (name, value) ->
                                if (initialCookies[name] != value) changedCookies[name] = value else changedCookies.remove(name)
                            }
                            val confirmed = if (automaticallyVerified) {
                                client.humanVerification.complete(changedCookies)
                            } else {
                                client.humanVerification.confirm(changedCookies)
                            }
                            if (!confirmed && client.isCurrent && client.humanVerification.state.value.phase == HumanVerificationPhase.VERIFYING) {
                                completionError = { AccountStrings.verificationNotConfirmed }
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            completionError = { AccountStrings.verificationSaveFailed }
                        } finally {
                            completing = false
                        }
                    }
                }
            }
            LaunchedEffect(client, url, readCookies, state.isZseCookieCollection) {
                val reader = readCookies ?: return@LaunchedEffect
                if (!state.isZseCookieCollection) return@LaunchedEffect
                while (client.humanVerification.state.value.phase == HumanVerificationPhase.VERIFYING) {
                    val cookies = runCatching { reader() }.getOrDefault(emptyMap())
                    val zse = cookies["__zse_ck"]?.trim()
                    if (!zse.isNullOrEmpty() && zse != "\"\"") {
                        complete(automaticallyVerified = true)
                        break
                    }
                    delay(600)
                }
            }
            RegisterOverlayBlur()
            AppWindowDialog(
                onDismissRequest = {},
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false,
                ),
            ) {
                AppScaffold(
                    modifier = Modifier.fillMaxSize().exportTestTagsForUiAutomation().testTag("human_verification_page"),
                    topBar = {
                        AppCompactTopBar(
                            title = if (state.isZseCookieCollection) AccountStrings.zseCookieTitle else AccountStrings.verificationTitle,
                        )
                    },
                    bottomBar = {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(AppDimens.Space12),
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                        ) {
                            AppButton(
                                text = when {
                                    completing -> AccountStrings.verificationConfirming
                                    state.isZseCookieCollection -> AccountStrings.webChallengeAuthorized
                                    else -> AccountStrings.verificationDone
                                },
                                enabled = !completing && readCookies != null,
                                onClick = { complete(automaticallyVerified = state.isZseCookieCollection) },
                                modifier = Modifier.testTag("human_verification_complete"),
                            )
                        }
                    },
                ) { innerPadding ->
                    Column(Modifier.fillMaxSize().padding(innerPadding)) {
                        Text(
                            if (state.isZseCookieCollection) AccountStrings.zseCookieInstructions else AccountStrings.verificationInstructions,
                            modifier = Modifier.padding(horizontal = AppDimens.Space12, vertical = AppDimens.Space8),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        completionError?.let {
                            Text(
                                it(),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = AppDimens.Space12),
                            )
                        }
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            Box(Modifier.fillMaxWidth().height(maxHeight)) {
                                key(client, url) {
                                    LoginRiskControlPane(
                                        url = url,
                                        cookies = initialCookies,
                                        onCookiesChanged = { updated ->
                                            // 仅合并本次验证改变的凭据，避免旧快照覆盖并发请求更新的 Cookie。
                                            updated.forEach { (name, value) ->
                                                if (initialCookies[name] != value) changedCookies[name] = value else changedCookies.remove(name)
                                            }
                                            val oldZse = initialCookies["__zse_ck"]?.trim()
                                            val newZse = updated["__zse_ck"]?.trim()
                                            if ((oldZse.isNullOrEmpty() || oldZse == "\"\"") && !newZse.isNullOrEmpty() && newZse != "\"\"") {
                                                complete(automaticallyVerified = true)
                                            }
                                        },
                                        onCookieReaderReady = { readCookies = it },
                                        onVerificationComplete = { complete(automaticallyVerified = true) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HumanVerificationPhase.RESTART_REQUIRED -> {
            AppDialog(
                title = AccountStrings.restartTitle,
                summary = AccountStrings.verificationRestartSummary,
                confirmText = AccountStrings.acknowledge,
                onConfirm = client.humanVerification::acknowledgeRestart,
                onDismissRequest = {},
                modifier = Modifier.testTag("human_verification_restart"),
            )
        }

        HumanVerificationPhase.ACTIVE, HumanVerificationPhase.DISMISSED -> {
            feedback?.let { first ->
                AppDialog(
                    title = AccountStrings.http403Title,
                    summary = first.errorMessage?.takeIf(String::isNotBlank) ?: AccountStrings.http403Summary,
                    confirmText = AccountStrings.http403Copy,
                    onConfirm = {
                        copyText(AccountStrings.http403Clipboard, first.feedbackText()) {
                            if (client.http403Log.pendingFeedback.value == first) client.http403Log.dismissFeedback()
                        }
                    },
                    dismissText = AccountStrings.later,
                    onDismissRequest = client.http403Log::dismissFeedback,
                    modifier = Modifier.testTag("http403_feedback_prompt"),
                )
            }
        }
    }
}
