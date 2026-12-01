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

package com.github.zly2006.zhihu.ui.subscreens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.account.SwitchAccountRequest
import com.github.zly2006.zhihu.account.ZhihuIdentityAccount
import com.github.zly2006.zhihu.account.ZhihuIdentityAccountListResponse
import com.github.zly2006.zhihu.account.ZhihuRequestProfile
import com.github.zly2006.zhihu.account.ZhihuSavedAccount
import com.github.zly2006.zhihu.account.applyIdentityHeaders
import com.github.zly2006.zhihu.account.identitySuccessBody
import com.github.zly2006.zhihu.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.requestLoginNavigation
import com.github.zly2006.zhihu.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppCheckbox
import com.github.zly2006.zhihu.ui.components.AppCircularProgressIndicator
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppLargeTopAppBar
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import io.ktor.client.request.get
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

const val IDENTITY_MANAGEMENT_SCREEN_TAG = "identityManagement.screen"
const val IDENTITY_MANAGEMENT_CREATE_TAG = "identityManagement.create"
const val IDENTITY_MANAGEMENT_RETRY_TAG = "identityManagement.retry"
const val IDENTITY_MANAGEMENT_CREATE_CONFIRM_TAG = "identityManagement.createConfirm"

data class IdentityManagementState(
    val accounts: List<ZhihuIdentityAccount> = emptyList(),
    val currentAccountId: String = "",
    val loading: Boolean = false,
    val switchingToAccountId: String? = null,
    val creating: Boolean = false,
    val errorMessage: String? = null,
) {
    val busy: Boolean
        get() = loading || switchingToAccountId != null || creating

    val canCreateSubAccount: Boolean
        get() = accounts.size < 2 &&
            accounts.any {
                it.canCreateSubAccount &&
                    it.subAccountControlStatus == 0
            }
}

/**
 * “身份管理”页面。
 *
 * 账号列表来自 `/people/account/list`。切换和创建都会签发一套新的会话凭证，并由账户 store 原子替换当前会话和
 * 与它绑定的客户端。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdentityManagementScreen() {
    val accountStore = rememberZhihuAccountStore()
    val savedAccounts by accountStore.accountsState.collectAsState()
    key(savedAccounts.activeAccountId, savedAccounts.session.profile?.id) {
        val navigator = LocalNavigator.current
        val userMessages = rememberUserMessageSink()
        val coroutineScope = rememberCoroutineScope()
        val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        var state by remember(accountStore) {
            mutableStateOf(
                IdentityManagementState(
                    currentAccountId = accountStore.session.profile
                        ?.id
                        .orEmpty(),
                    loading = true,
                ),
            )
        }

        var switchTarget by remember { mutableStateOf<ZhihuIdentityAccount?>(null) }
        var showCreateDialog by remember { mutableStateOf(false) }
        var acceptedCreateRules by remember { mutableStateOf(false) }
        var switchLoginAccount by remember { mutableStateOf<ZhihuSavedAccount?>(null) }
        var removeLoginAccount by remember { mutableStateOf<ZhihuSavedAccount?>(null) }
        val scrollState = rememberScrollState()
        val pageTurnTarget = rememberPageTurnTarget(
            scrollState = scrollState,
            enabled = !showCreateDialog && switchTarget == null && switchLoginAccount == null && removeLoginAccount == null,
        )

        suspend fun refresh() {
            if (state.switchingToAccountId != null || state.creating) return
            state = state.copy(loading = true, errorMessage = null)
            state = try {
                val sourceClient = accountStore.client
                state.copy(
                    accounts = ZhihuJson
                        .decodeJson<ZhihuIdentityAccountListResponse>(
                            ZhihuJson.json.parseToJsonElement(
                                sourceClient
                                    .request("https://api.zhihu.com/people/account/list", profile = ZhihuRequestProfile.Mobile) {
                                        applyIdentityHeaders(sourceClient.load())
                                    }.identitySuccessBody("获取身份列表"),
                            ),
                        ).data,
                    currentAccountId = sourceClient
                        .load()
                        .profile
                        ?.id
                        .orEmpty(),
                    loading = false,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state.copy(loading = false, errorMessage = e.message ?: "获取身份列表失败")
            }
        }

        LaunchedEffect(accountStore) {
            refresh()
        }

        AppScaffold(
            settingsAmbientBackground = true,
            modifier = Modifier
                .fillMaxSize()
                .testTag(IDENTITY_MANAGEMENT_SCREEN_TAG)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            topBar = {
                AppLargeTopAppBar(
                    title = { Text("身份管理") },
                    navigationIcon = {
                        AppIconButton(
                            onClick = navigator.onNavigateBack,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors().copy(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .pageTurnViewportWithGuide(pageTurnTarget, innerPadding)
                    .verticalScroll(scrollState)
                    .padding(innerPadding)
                    .padding(vertical = 16.dp),
            ) {
                if (state.loading && state.accounts.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppCircularProgressIndicator()
                    }
                }

                state.errorMessage?.let { errorMessage ->
                    SettingItemGroup {
                        SettingItem(
                            title = { Text("加载失败") },
                            description = { Text(errorMessage) },
                            icon = { Icon(Icons.Default.ErrorOutline, null) },
                            endAction = { Icon(Icons.Default.Refresh, contentDescription = "重试") },
                            modifier = Modifier.testTag(IDENTITY_MANAGEMENT_RETRY_TAG),
                            enabled = !state.busy,
                            onClick = {
                                coroutineScope.launch {
                                    refresh()
                                }
                            },
                        )
                    }
                }

                if (state.accounts.isNotEmpty()) {
                    SettingItemGroup(
                        title = "当前手机号下的账号",
                    ) {
                        state.accounts.forEachIndexed { index, account ->
                            val isCurrent = account.id == state.currentAccountId
                            val isSwitching = account.id == state.switchingToAccountId
                            SettingItem(
                                title = { Text(account.name) },
                                description = {
                                    Text(
                                        when (account.accountType) {
                                            1 -> "主账号"
                                            2 -> "马甲号"
                                            else -> "知乎账号"
                                        },
                                    )
                                },
                                iconPresentation = com.github.zly2006.zhihu.ui.components.SettingIconPresentation.Avatar,
                                icon = {
                                    AsyncImage(
                                        model = account.avatarUrl,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape),
                                    )
                                },
                                endAction = {
                                    when {
                                        isSwitching -> AppCircularProgressIndicator(Modifier.size(20.dp))
                                        isCurrent -> Text(
                                            "当前登录",
                                            color = MaterialTheme.colorScheme.primary,
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                        else -> Icon(Icons.Default.SwitchAccount, contentDescription = "切换")
                                    }
                                },
                                modifier = Modifier.testTag("identityManagement.account.$index"),
                                enabled = !state.busy,
                                onClick = if (isCurrent) {
                                    null
                                } else {
                                    { switchTarget = account }
                                },
                            )
                        }
                    }
                } else if (!state.loading && state.errorMessage == null) {
                    SettingItemGroup {
                        SettingItem(
                            title = { Text("未找到可管理的账号") },
                            description = { Text("请确认当前登录状态后重试") },
                            icon = { Icon(Icons.Default.ErrorOutline, null) },
                        )
                    }
                }

                if (state.accounts.isNotEmpty()) {
                    val otherAccounts = savedAccounts.accounts.filterNot { it.id == savedAccounts.activeAccountId }
                    SettingItemGroup(
                        title = "其他登录账号",
                    ) {
                        otherAccounts.forEach { account ->
                            SettingItem(
                                title = { Text(account.session.profile?.name ?: account.session.username) },
                                description = { Text("切换到这个登录账号") },
                                icon = { Icon(Icons.Default.SwitchAccount, null) },
                                endAction = {
                                    AppIconButton(onClick = { removeLoginAccount = account }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "移除登录账号")
                                    }
                                },
                                onClick = { switchLoginAccount = account },
                            )
                        }
                        SettingItem(
                            title = { Text("添加其他手机号登录账号") },
                            icon = { Icon(Icons.AutoMirrored.Filled.Login, null) },
                            onClick = ::requestLoginNavigation,
                        )
                    }

                    SettingItemGroup(
                        title = "新账号",
                        footer = {
                            Text(
                                if (state.canCreateSubAccount) {
                                    "新账号会先使用系统昵称完成初始化。昵称修改受知乎次数限制，本客户端不会自动改名。"
                                } else if (state.accounts.size >= 2) {
                                    "当前手机号下已经存在主账号和马甲号。"
                                } else {
                                    "当前登录账号暂不满足创建新账号的条件。"
                                },
                            )
                        },
                    ) {
                        SettingItem(
                            title = { Text("创建新账号") },
                            icon = { Icon(Icons.Default.Add, null) },
                            modifier = Modifier.testTag(IDENTITY_MANAGEMENT_CREATE_TAG),
                            enabled = state.canCreateSubAccount && !state.busy,
                            endAction = {
                                if (state.creating) {
                                    AppCircularProgressIndicator(Modifier.size(20.dp))
                                }
                            },
                            onClick = {
                                acceptedCreateRules = false
                                showCreateDialog = true
                            },
                        )
                    }
                }
            }
        }

        switchTarget?.let { account ->
            AppAlertDialog(
                onDismissRequest = {
                    if (!state.busy) switchTarget = null
                },
                title = { Text("切换账号") },
                text = {
                    Text("将切换到“${account.name}”。之后的推荐、内容和互动行为都属于该账号。")
                },
                confirmButton = {
                    AppTextButton(
                        enabled = !state.busy,
                        onClick = {
                            switchTarget = null
                            coroutineScope.launch {
                                runCatching {
                                    check(!state.busy) { "另一个账号操作正在进行" }
                                    state = state.copy(switchingToAccountId = account.id, errorMessage = null)
                                    try {
                                        require(account.id.isNotBlank()) { "目标账号不能为空" }
                                        val sourceClient = accountStore.client
                                        val response = sourceClient.request(
                                            "https://api.zhihu.com/account/switch",
                                            HttpMethod.Post,
                                            ZhihuRequestProfile.Mobile,
                                        ) {
                                            applyIdentityHeaders(sourceClient.load())
                                            contentType(ContentType.Application.Json)
                                            setBody(SwitchAccountRequest(account.id))
                                        }
                                        val result = accountStore.completeIdentityChange(
                                            sourceClient,
                                            response.identitySuccessBody("切换账号"),
                                            account.id,
                                        )
                                        state = state.copy(
                                            currentAccountId = result.account.id,
                                            switchingToAccountId = null,
                                        )
                                    } catch (e: Exception) {
                                        if (e is CancellationException) throw e
                                        state = state.copy(
                                            switchingToAccountId = null,
                                            errorMessage = e.message ?: "切换账号失败",
                                        )
                                        throw e
                                    }
                                }.onSuccess {
                                    userMessages.showShortMessage("已切换到 ${account.name}")
                                    navigator.onNavigateBack()
                                }.onFailure {
                                    userMessages.showLongMessage(it.message ?: "切换账号失败")
                                }
                            }
                        },
                    ) {
                        Text("切换")
                    }
                },
                dismissButton = {
                    AppTextButton(
                        enabled = !state.busy,
                        onClick = { switchTarget = null },
                    ) {
                        Text("取消")
                    }
                },
            )
        }

        if (showCreateDialog) {
            AppAlertDialog(
                onDismissRequest = {
                    if (!state.busy) showCreateDialog = false
                },
                title = { Text("新账号使用规则") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "您即将创建的新账号，与当前账号共用同一手机号，为两个相互独立的账号身份。" +
                                "新账号拥有独立的昵称、头像与个人主页，账号之间的内容、数据、互动行为完全隔离。" +
                                "两个账号均需遵守社区规范与用户协议，任一账号存在违规行为，可能影响同一手机号下其他账号的使用权限。",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !state.busy) {
                                    acceptedCreateRules = !acceptedCreateRules
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppCheckbox(
                                checked = acceptedCreateRules,
                                enabled = !state.busy,
                                onCheckedChange = { acceptedCreateRules = it },
                            )
                            Text("我已知悉创建机会有限，创建后将立即切换")
                        }
                    }
                },
                confirmButton = {
                    AppTextButton(
                        modifier = Modifier.testTag(IDENTITY_MANAGEMENT_CREATE_CONFIRM_TAG),
                        enabled = acceptedCreateRules && !state.busy,
                        onClick = {
                            showCreateDialog = false
                            coroutineScope.launch {
                                runCatching {
                                    check(!state.busy) { "另一个账号操作正在进行" }
                                    check(state.canCreateSubAccount) { "当前账号暂不能创建新账号" }
                                    state = state.copy(creating = true, errorMessage = null)
                                    try {
                                        val sourceClient = accountStore.client
                                        val response = sourceClient.request(
                                            "https://api.zhihu.com/account/sub/register",
                                            HttpMethod.Post,
                                            ZhihuRequestProfile.Mobile,
                                        ) {
                                            applyIdentityHeaders(sourceClient.load())
                                        }
                                        val result = accountStore.completeIdentityChange(
                                            sourceClient,
                                            response.identitySuccessBody("创建新账号"),
                                        )
                                        state = state.copy(
                                            accounts = state.accounts + result.account,
                                            currentAccountId = result.account.id,
                                            creating = false,
                                        )
                                    } catch (e: Exception) {
                                        if (e is CancellationException) throw e
                                        state = state.copy(
                                            creating = false,
                                            errorMessage = e.message ?: "创建新账号失败",
                                        )
                                        throw e
                                    }
                                }.onSuccess {
                                    userMessages.showLongMessage("新账号已创建并初始化，正在重新加载")
                                    navigator.onNavigateBack()
                                }.onFailure {
                                    userMessages.showLongMessage(it.message ?: "创建新账号失败")
                                }
                            }
                        },
                    ) {
                        Text("同意并创建")
                    }
                },
                dismissButton = {
                    AppTextButton(
                        enabled = !state.busy,
                        onClick = { showCreateDialog = false },
                    ) {
                        Text("取消")
                    }
                },
            )
        }

        switchLoginAccount?.let { account ->
            AppAlertDialog(
                onDismissRequest = { switchLoginAccount = null },
                title = { Text("切换登录账号") },
                text = { Text("将切换到“${account.session.profile?.name ?: account.session.username}”。") },
                confirmButton = {
                    AppTextButton(
                        onClick = {
                            switchLoginAccount = null
                            coroutineScope.launch {
                                try {
                                    if (!accountStore.switchAccount(account.id)) {
                                        userMessages.showLongMessage("登录凭据已失效，请重新添加这个账号")
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    userMessages.showLongMessage(e.message ?: "切换登录账号失败")
                                }
                            }
                        },
                    ) {
                        Text("切换")
                    }
                },
                dismissButton = {
                    AppTextButton(onClick = { switchLoginAccount = null }) {
                        Text("取消")
                    }
                },
            )
        }

        removeLoginAccount?.let { account ->
            AppAlertDialog(
                onDismissRequest = { removeLoginAccount = null },
                title = { Text("移除登录账号") },
                text = { Text("将从本机删除“${account.session.profile?.name ?: account.session.username}”的登录凭据，不会注销知乎账号。") },
                confirmButton = {
                    AppTextButton(
                        onClick = {
                            accountStore.removeAccount(account.id)
                            removeLoginAccount = null
                        },
                    ) {
                        Text("移除")
                    }
                },
                dismissButton = {
                    AppTextButton(onClick = { removeLoginAccount = null }) {
                        Text("取消")
                    }
                },
            )
        }
    }
}
