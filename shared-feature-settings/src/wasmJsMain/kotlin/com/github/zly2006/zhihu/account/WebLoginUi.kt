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

package com.github.zly2006.zhihu.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.github.zly2006.zhihu.i18n.AccountStrings
import com.github.zly2006.zhihu.i18n.AppStrings
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.platform.rememberSystemUrlOpener
import com.github.zly2006.zhihu.util.isZhihuLoginRiskControl
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import org.jetbrains.skia.Image
import kotlin.io.encoding.Base64

actual val supportedLoginMethods: List<LoginMethod> = listOf(LoginMethod.Phone, LoginMethod.Qr, LoginMethod.Web)
actual val isLoginRiskControlSupported = true

/** 安装当前受信部署的配套脚本；空地址交由既有外链宿主提示无效入口。 */
@JsFun(
    """() => {
        const page = new URL(location.href);
        const allowed = (page.origin === 'http://127.0.0.1:8080' && ['/', '/index.html'].includes(page.pathname)) ||
            (page.origin === 'https://zly2006.github.io' && ['/zhihu-plus-plus/', '/zhihu-plus-plus/index.html'].includes(page.pathname));
        if (window.top !== window || !allowed || page.username || page.password) return '';
        return new URL('zhihu-web-bridge.user.js', page.href).href;
    }""",
)
private external fun browserBridgeInstallUrl(): String

@Composable
actual fun WebLoginPane(onLoginSuccess: (String) -> Unit) {
    val store = rememberZhihuAccountStore()
    val owner = store.client
    val accounts by store.accountsState.collectAsState()
    val verification by owner.humanVerification.state.collectAsState()
    val open = rememberSystemUrlOpener()
    val scope = rememberCoroutineScope()
    val onVerified by rememberUpdatedState(onLoginSuccess)
    val bridgeIssue = browserLoginIssue(requireCookies = true)
    var refreshing by remember(owner) { mutableStateOf(false) }
    var failure by remember(owner) { mutableStateOf<(() -> String)?>(null) }
    var awaitingConfirmation by remember(owner) { mutableStateOf(false) }

    if (awaitingConfirmation && !verification.blocksSessionChange) {
        AppDialog(
            title = AccountStrings.webLoginConfirmTitle,
            summary = bridgeIssue?.invoke() ?: failure?.invoke() ?: AccountStrings.webLoginConfirmSummary,
            confirmText = if (refreshing) AccountStrings.webVerifying else AccountStrings.webChallengeAuthorized,
            confirmEnabled = !refreshing && bridgeIssue == null,
            dismissText = AccountStrings.cancel,
            onDismissRequest = { if (!refreshing) awaitingConfirmation = false },
            onConfirm = {
                if (!refreshing && store.client === owner && owner.isCurrent) {
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        refreshing = true
                        failure = null
                        try {
                            val cookies = webBridgeCookies()
                            if (cookies["z_c0"].isNullOrBlank()) {
                                failure = { AccountStrings.webSessionGuest }
                            } else if (store.login(owner, cookies.toMutableMap())) {
                                awaitingConfirmation = false
                                store.reportLoginSuccess(store.client, store.session.username)
                                onVerified(store.session.username)
                            } else {
                                failure = { AccountStrings.webVerificationFailed }
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            failure = { browserBridgeFailureMessage(error) }
                        } finally {
                            refreshing = false
                        }
                    }
                }
            },
            modifier = Modifier.testTag("login_web_authorize_dialog"),
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = AppDimens.ContentMaxWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(AppDimens.Space16),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.Space12, Alignment.CenterVertically),
        ) {
            Text(
                bridgeIssue?.invoke() ?: failure?.invoke() ?: if (accounts.session.login) {
                    AccountStrings.webSessionAuthenticated
                } else {
                    AccountStrings.webSessionUnchecked
                },
                Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }.testTag("login_web_status"),
                textAlign = TextAlign.Center,
            )
            AppButton(
                text = AccountStrings.webOpenSignIn,
                onClick = {
                    failure = null
                    open(ZHIHU_SIGNIN_REFERER_URL)
                    awaitingConfirmation = bridgeIssue == null
                },
                modifier = Modifier.fillMaxWidth().testTag("login_web_official"),
            )
            AppButton(
                text = AccountStrings.webUseBrowserSession,
                enabled = !refreshing && !verification.blocksSessionChange && bridgeIssue == null,
                onClick = {
                    failure = null
                    awaitingConfirmation = true
                },
                modifier = Modifier.fillMaxWidth().testTag("login_web_refresh"),
            )
            AppTextButton(text = AppStrings.installBridge, onClick = { open(browserBridgeInstallUrl()) })
        }
    }
}

@Composable
internal actual fun LoginMethodReady(method: LoginMethod): Boolean {
    val issue = browserLoginIssue()
    if (issue != null) {
        val open = rememberSystemUrlOpener()
        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space12)) {
            Text(issue(), Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("login_bridge_status"))
            AppTextButton(text = AppStrings.installBridge, onClick = { open(browserBridgeInstallUrl()) })
        }
    }
    return issue == null
}

/** 能力检查不读取官网 Cookie，也不自动探测账号。 */
private fun browserLoginIssue(requireCookies: Boolean = false): (() -> String)? = try {
    val status = webBridgeStatus()
    (status.readIssue ?: status.cookieIssue?.takeIf { requireCookies })?.let { issue -> { issue.message } }
} catch (error: Exception) {
    { browserBridgeFailureMessage(error) }
}

internal actual val phoneLoginDeviceInfo: ZhihuPhoneLoginDeviceInfo
    get() = ZhihuPhoneLoginDeviceInfo(
        timezoneOffsetSeconds = 0,
        appInstallTimeMillis = 0,
        notificationEnabled = false,
        bluetoothAvailable = false,
        phoneBrand = platformName,
        phoneModel = platformName,
        androidRelease = "12",
        cpuType = platformName,
        cpuCount = 1,
        cpuUsage = "0.0",
        totalMemoryMegabytes = 0,
        freeMemoryMegabytes = 0,
        totalStorageMegabytes = 0,
        freeStorageMegabytes = 0,
    )

actual fun decodePhoneLoginCaptchaImage(content: String): ImageBitmap? = runCatching {
    val bytes = Base64.Default.decode(content.substringAfter("base64,", content).filterNot { it == '\r' || it == '\n' })
    Image.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

actual fun generateQrLoginBitmap(content: String): ImageBitmap = webQrLoginBitmap(content)

@Composable
actual fun QrLoginPane(onLoginSuccess: (String) -> Unit) = AccountQrLoginPane(onLoginSuccess)

@Composable
internal actual fun AccountQrConfirmationPane(url: String, owner: ZhihuAccountClient, modifier: Modifier) =
    ExternalAccountQrConfirmationPane(url, modifier)

@Composable
actual fun LoginRiskControlPane(
    url: String,
    cookies: Map<String, String>,
    onCookiesChanged: (Map<String, String>) -> Unit,
    onCookieReaderReady: ((suspend () -> Map<String, String>)?) -> Unit,
    onVerificationComplete: () -> Unit,
) {
    val target = Url(url)
    require(target.isZhihuLoginRiskControl() && target.port == 443 && target.user == null && target.password == null)
    val owner = rememberZhihuAccountStore().client
    val open = rememberSystemUrlOpener()
    val scope = rememberCoroutineScope()
    val readerReady by rememberUpdatedState(onCookieReaderReady)
    val cookiesChanged by rememberUpdatedState(onCookiesChanged)
    val issue = browserLoginIssue(requireCookies = true)
    var opening by remember(owner, url) { mutableStateOf(false) }
    var opened by remember(owner, url) { mutableStateOf(false) }
    var failure by remember(owner, url) { mutableStateOf<(() -> String)?>(null) }
    DisposableEffect(owner, url, opened, opening) {
        readerReady(if (opened && !opening) ({ webBridgeCookies().also(cookiesChanged) }) else null)
        onDispose { readerReady(null) }
    }
    Column(
        Modifier.fillMaxWidth().padding(AppDimens.Space16),
        verticalArrangement = Arrangement.spacedBy(AppDimens.Space12),
    ) {
        Text(AccountStrings.webChallengeInstructions)
        AppButton(
            text = AccountStrings.webChallengeOpen,
            enabled = issue == null && !opening,
            onClick = {
                if (!opening && owner.isCurrent) {
                    opening = true
                    failure = null
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            // 仅显式打开官网验证时同步候选；普通 App 登录不修改官网账号。
                            setWebBridgeCookies(cookies)
                            if (owner.isCurrent) {
                                open(url)
                                opened = true
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            failure = { browserBridgeFailureMessage(error) }
                        } finally {
                            opening = false
                        }
                    }
                }
            },
            modifier = Modifier.testTag("web_verification_open"),
        )
        (issue ?: failure)?.let {
            Text(it(), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
        }
    }
}
