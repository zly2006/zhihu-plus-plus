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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.AIGC_MARKING_ENABLED_PREFERENCE_KEY
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.platform.rememberExternalUrlOpener
import com.github.zly2006.zhihu.platform.rememberSettingsStore
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppExposedDropdownMenu
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppLargeTopAppBar
import com.github.zly2006.zhihu.ui.components.AppOutlinedTextField
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.components.SettingItemWithSwitch
import com.github.zly2006.zhihu.ui.components.pageTurnViewportWithGuide
import com.github.zly2006.zhihu.ui.components.rememberPageTurnTarget
import com.github.zly2006.zhihu.util.ContinuousUsageReminderPolicy
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import top.yukonga.miuix.kmp.theme.MiuixTheme
import zhihu.shared.generated.resources.Res
import zhihu.shared.generated.resources.ic_discord_24dp
import zhihu.shared.generated.resources.ic_github_24dp
import zhihu.shared.generated.resources.ic_telegram_24dp
import kotlin.math.roundToInt

internal const val CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY = "continuousUsageReminderIntervalMinutes"
internal const val MACOS_QUIT_ON_WINDOW_CLOSE_PREFERENCE_KEY = "macosQuitOnWindowClose"
const val SYSTEM_SETTINGS_AIGC_MARKING_TAG = "system_settings_aigc_marking"

/**
 * 系统、更新和外部服务设置页。
 *
 * 页面展示更新横幅、下载/安装/跳过版本操作、GitHub Token、Nightly、遥测、防沉迷提醒和社区链接。
 * 更新相关状态与动作由细粒度平台能力提供，防沉迷间隔写入 [CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY]，
 * 改动时要同时考虑 Android 更新管理器和 Desktop 运行时。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemAndUpdateSettingsScreen(
    setting: String? = null,
) {
    val settings = rememberSettingsStore()
    val updateController = rememberSystemUpdateController()
    val openExternalUrl = rememberExternalUrlOpener()
    val navigator = LocalNavigator.current
    val highlightedSetting = setting.orEmpty()

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    AppScaffold(
        settingsAmbientBackground = true,
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            AppLargeTopAppBar(
                title = { Text("系统与更新") },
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
        val scrollState = rememberScrollState()
        val pageTurnTarget = rememberPageTurnTarget(scrollState, enabled = true)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .pageTurnViewportWithGuide(pageTurnTarget, innerPadding)
                .verticalScroll(scrollState)
                .padding(innerPadding)
                .padding(vertical = 16.dp),
        ) {
            val updateState by updateController.state.collectAsState()
            val coroutineScope = rememberCoroutineScope()
            val showUpdateBanner = updateState is SystemUpdateState.UpdateAvailable ||
                updateState is SystemUpdateState.Downloading ||
                updateState is SystemUpdateState.Downloaded

            var updateVersion: String by remember { mutableStateOf("") }
            var releaseNotes: String? by remember { mutableStateOf(null) }
            LaunchedEffect(updateState) {
                val state = updateState
                if (state is SystemUpdateState.UpdateAvailable) {
                    updateVersion = state.version
                    releaseNotes = state.releaseNotes
                }
            }

            AnimatedVisibility(visible = showUpdateBanner) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceBright,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp, 12.dp)) {
                        if (updateVersion.isNotEmpty()) {
                            Text(
                                text = "新版本：\n$updateVersion",
                                style = MaterialTheme.typography.titleLarge,
                            )
                        } else {
                            Text(
                                text = "检测到新版本",
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }

                        if (releaseNotes != null) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Surface(
                                color = if (com.github.zly2006.zhihu.theme.LocalUiStyle.current == com.github.zly2006.zhihu.theme.UiStyle.Miuix) {
                                    top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp, 8.dp)) {
                                    Text(
                                        "更新内容",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(bottom = 8.dp),
                                    )
                                    SelectionContainer {
                                        Text(
                                            buildAnnotatedString {
                                                val prRegex = Regex("https://github.com/zly2006/zhihu-plus-plus/pull/(\\d+)")
                                                var lastIndex = 0
                                                prRegex.findAll(releaseNotes!!).forEach { matchResult ->
                                                    append(releaseNotes!!.substring(lastIndex, matchResult.range.first))
                                                    val prNumber = matchResult.groupValues[1]
                                                    withLink(LinkAnnotation.Url("https://github.com/zly2006/zhihu-plus-plus/pull/$prNumber")) {
                                                        withStyle(
                                                            MaterialTheme.typography.bodyMedium
                                                                .copy(color = MaterialTheme.colorScheme.primary)
                                                                .toSpanStyle(),
                                                        ) {
                                                            append("#$prNumber")
                                                        }
                                                    }
                                                    lastIndex = matchResult.range.last + 1
                                                }
                                                append(releaseNotes!!.substring(lastIndex))
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    AppTextButton(
                                        onClick = { openExternalUrl("https://github.com/zly2006/zhihu-plus-plus/releases") },
                                        modifier = Modifier.align(Alignment.End),
                                    ) {
                                        Text("查看完整更新日志")
                                        Icon(
                                            Icons.Default.ArrowOutward,
                                            null,
                                            Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        val cnDownloadUrl = (updateState as? SystemUpdateState.UpdateAvailable)?.cnDownloadUrl
                        if (!cnDownloadUrl.isNullOrBlank()) {
                            AppButton(
                                onClick = {
                                    runCatching {
                                        openExternalUrl(cnDownloadUrl)
                                    }.onFailure {
                                        updateController.setError(it.message ?: "无法打开浏览器")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("使用国内网盘加速下载", Modifier.padding(0.dp, 4.dp))
                            }
                            Text(
                                "使用国内网盘下载，不需要梯，网络稳定。您也可以选择使用GitHub下载。",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            com.github.zly2006.zhihu.ui.components.AppOutlinedButton(
                                onClick = {
                                    val state = updateState
                                    if (state is SystemUpdateState.UpdateAvailable) {
                                        updateController.skipVersion(state.version)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                enabled = updateState !is SystemUpdateState.Downloading &&
                                    (updateState !is SystemUpdateState.Downloaded || updateController.isApkInstallSupported),
                            ) {
                                Text("跳过此版本", Modifier.padding(0.dp, 4.dp))
                            }

                            val downloadingState = updateState as? SystemUpdateState.Downloading
                            if (downloadingState != null) {
                                UpdateDownloadProgressButton(
                                    state = downloadingState,
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                AppButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            when (val state = updateState) {
                                                is SystemUpdateState.UpdateAvailable -> updateController.downloadUpdate(state.downloadUrl)
                                                is SystemUpdateState.Downloaded -> updateController.installDownloadedUpdate()
                                                else -> {}
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        when (updateState) {
                                            is SystemUpdateState.UpdateAvailable -> "下载更新"
                                            is SystemUpdateState.Downloaded -> if (updateController.isApkInstallSupported) {
                                                "安装更新"
                                            } else {
                                                "暂不支持安装 APK 更新"
                                            }
                                            else -> "下载更新"
                                        },
                                        Modifier.padding(0.dp, 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // GitHub Token。
            var githubToken by remember { mutableStateOf(settings.getString("githubToken", "")) }
            var showGithubToken by remember { mutableStateOf(false) }

            SettingItemGroup {
                SettingItem(
                    title = { Text("GitHub Token") },
                    description = {
                        Text(
                            "用于访问 GitHub API 时解除限速，提高更新检查的稳定性。留空则使用匿名访问，检查更新可能会失败。",
                        )
                    },
                    settingKey = "githubToken",
                    highlightedKey = highlightedSetting,
                    bottomAction = {
                        AppOutlinedTextField(
                            value = githubToken,
                            onValueChange = {
                                githubToken = it
                                settings.putString("githubToken", it)
                            },
                            visualTransformation = if (showGithubToken) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                AppIconButton(onClick = { showGithubToken = !showGithubToken }) {
                                    Icon(
                                        imageVector = if (showGithubToken) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = null,
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                            singleLine = true,
                        )
                    },
                )

                if (platformName == "macOS") {
                    var quitOnWindowClose by remember {
                        mutableStateOf(settings.getBoolean(MACOS_QUIT_ON_WINDOW_CLOSE_PREFERENCE_KEY, false))
                    }
                    SettingItemWithSwitch(
                        title = { Text("关闭窗口时退出应用") },
                        description = { Text("关闭最后一个窗口时同时退出 macOS 应用；默认关闭") },
                        checked = quitOnWindowClose,
                        onCheckedChange = {
                            quitOnWindowClose = it
                            settings.putBoolean(MACOS_QUIT_ON_WINDOW_CLOSE_PREFERENCE_KEY, it)
                        },
                        settingKey = MACOS_QUIT_ON_WINDOW_CLOSE_PREFERENCE_KEY,
                        highlightedKey = highlightedSetting,
                    )
                }

                var checkNightlyUpdates by remember { mutableStateOf(settings.getBoolean("checkNightlyUpdates", false)) }
                SettingItemWithSwitch(
                    title = { Text("检查 Nightly 版本更新") },
                    description = { Text("检查每日构建版本 (可能不稳定)") },
                    checked = checkNightlyUpdates,
                    onCheckedChange = {
                        checkNightlyUpdates = it
                        settings.putBoolean("checkNightlyUpdates", it)
                    },
                    settingKey = "checkNightlyUpdates",
                    highlightedKey = highlightedSetting,
                )

                var allowTelemetry by remember { mutableStateOf(settings.getBoolean("allowTelemetry", true)) }
                SettingItemWithSwitch(
                    title = { Text("允许发送遥测统计数据") },
                    description = { Text("仅用于统计使用人数，不包含个人隐私") },
                    checked = allowTelemetry,
                    onCheckedChange = {
                        allowTelemetry = it
                        settings.putBoolean("allowTelemetry", it)
                    },
                    settingKey = "allowTelemetry",
                    highlightedKey = highlightedSetting,
                )

                var aigcMarkingEnabled by remember {
                    mutableStateOf(settings.getBoolean(AIGC_MARKING_ENABLED_PREFERENCE_KEY, false))
                }
                SettingItemWithSwitch(
                    modifier = Modifier.testTag(SYSTEM_SETTINGS_AIGC_MARKING_TAG),
                    title = { Text("启用 AIGC 标记") },
                    description = {
                        Text(
                            "如果启用，会把你正在浏览的内容发送到我们的服务器，这样你可以知道其他用户是否认为其疑似 AIGC。默认关闭，不会发送隐私信息。",
                        )
                    },
                    checked = aigcMarkingEnabled,
                    onCheckedChange = {
                        aigcMarkingEnabled = it
                        settings.putBoolean(AIGC_MARKING_ENABLED_PREFERENCE_KEY, it)
                    },
                    settingKey = AIGC_MARKING_ENABLED_PREFERENCE_KEY,
                    highlightedKey = highlightedSetting,
                )
            }

            AnimatedVisibility(visible = !showUpdateBanner) {
                AppButton(
                    onClick = {
                        coroutineScope.launch {
                            when (updateState) {
                                is SystemUpdateState.NoUpdate, is SystemUpdateState.Error -> {
                                    updateController.checkForUpdate()
                                    if (updateController.state.value is SystemUpdateState.UpdateAvailable) {
                                        scrollState.animateScrollTo(0)
                                    }
                                }
                                SystemUpdateState.Latest -> {
                                    updateController.resetState()
                                }
                                else -> { /* NOOP */ }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 16.dp),
                ) {
                    Text(
                        when (updateState) {
                            is SystemUpdateState.NoUpdate -> "检查更新"
                            is SystemUpdateState.Checking -> "检查中..."
                            is SystemUpdateState.Latest -> "已经是最新版本"
                            is SystemUpdateState.Error -> "检查更新失败，点击重试"
                            else -> ""
                        },
                        Modifier.padding(0.dp, 4.dp),
                    )
                }
            }

            var reminderExpanded by remember { mutableStateOf(false) }
            var reminderIntervalMinutes by remember {
                mutableIntStateOf(
                    ContinuousUsageReminderPolicy.normalizeIntervalMinutes(
                        settings.getInt(
                            CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY,
                            0,
                        ),
                    ),
                )
            }
            val reminderOptions = listOf(
                0 to "关闭",
                15 to "每 15 分钟",
                30 to "每 30 分钟",
                60 to "每 1 小时",
            )

            SettingItemGroup(
                title = "防沉迷",
            ) {
                SettingItem(
                    title = { Text("防沉迷提醒") },
                    description = { Text("你已经连续浏览知乎 N 小时 M 分钟了，休息一下吧。退出后 5 分钟内重开仍视为连续使用。") },
                    settingKey = CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY,
                    highlightedKey = highlightedSetting,
                    endAction = {
                        ExposedDropdownMenuBox(
                            expanded = reminderExpanded,
                            onExpandedChange = { reminderExpanded = it },
                        ) {
                            AppOutlinedTextField(
                                value = reminderOptions
                                    .find { it.first == reminderIntervalMinutes }
                                    ?.second ?: "关闭",
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = reminderExpanded)
                                },
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    .width(160.dp),
                                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                            )
                            AppExposedDropdownMenu(
                                expanded = reminderExpanded,
                                onDismissRequest = { reminderExpanded = false },
                            ) {
                                reminderOptions.forEach { (minutes, label) ->
                                    AppDropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            reminderIntervalMinutes = minutes
                                            settings.putInt(CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY, minutes)
                                            reminderExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            }

            SettingItemGroup(
                title = "交流 & 闲聊",
                footer = { Text("代码和功能反馈请前往GitHub。上边的频道用于用户交流和闲聊，开发者不一定会在线回答问题。") },
            ) {
                SettingItem(
                    title = { Text("Discord 频道") },
                    description = { Text("请在 my-other-apps/zhihu-plus-plus 频道讨论") },
                    icon = { Icon(painterResource(Res.drawable.ic_discord_24dp), null) },
                    endAction = {
                        Icon(
                            Icons.Default.ArrowOutward,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = { openExternalUrl("https://discord.gg/YCPFZV5XSA") },
                )

                SettingItem(
                    title = { Text("Telegram 群组 (Hydrogen)") },
                    description = { Text("另一个知乎客户端 Hydrogen 的群组，也可以在里面讨论知乎++哦") },
                    icon = { Icon(painterResource(Res.drawable.ic_telegram_24dp), null) },
                    endAction = {
                        Icon(
                            Icons.Default.ArrowOutward,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = { openExternalUrl("https://t.me/+_A1Yto6EpyIyODA1") },
                )

                SettingItem(
                    title = { Text("Github issue") },
                    description = { Text("欢迎提交 issue 讨论功能和反馈问题") },
                    icon = { Icon(painterResource(Res.drawable.ic_github_24dp), null) },
                    endAction = {
                        Icon(
                            Icons.Default.ArrowOutward,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = { openExternalUrl("https://github.com/zly2006/zhihu-plus-plus/issues") },
                )
            }
        }
    }
}

const val UPDATE_DOWNLOAD_PROGRESS_BUTTON_TAG = "update_download_progress_button"

internal fun formatUpdateDownloadText(state: SystemUpdateState.Downloading): String {
    val progress = state.progress
    return when {
        progress != null -> "下载中 ${(progress * 100f).roundToInt().coerceIn(0, 100)}%"
        state.downloadedBytes > 0L -> {
            val tenths = ((state.downloadedBytes * 10L + 512L * 1024L) / (1024L * 1024L)).coerceAtLeast(1L)
            "下载中 ${tenths / 10}.${tenths % 10} MB"
        }
        else -> "下载中..."
    }
}

/**
 * 应用市场风格的按钮内进度条：轨道使用浅色态 `primaryContainer` / `onPrimaryContainer`，
 * 已完成区域使用饱和态 `primary` / `onPrimary`，通过双层 `clipRect` 保证文字跨交界线依然高对比清晰。
 */
@Composable
fun UpdateDownloadProgressButton(
    state: SystemUpdateState.Downloading,
    modifier: Modifier = Modifier,
) {
    val uiStyle = LocalUiStyle.current
    val shape = when (uiStyle) {
        UiStyle.Miuix -> RoundedCornerShape(16.dp)
        UiStyle.LiquidGlass,
        UiStyle.Material3,
        -> ButtonDefaults.shape
    }
    val text = formatUpdateDownloadText(state)
    val rawProgress = state.progress
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress ?: 0f,
        animationSpec = tween(durationMillis = 150, easing = LinearEasing),
        label = "updateDownloadProgress",
    )
    val infiniteTransition = rememberInfiniteTransition(label = "updateDownloadIndeterminate")
    val indeterminateOffset by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "updateDownloadIndeterminateOffset",
    )
    val trackColor = when (uiStyle) {
        UiStyle.Miuix -> MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
        UiStyle.LiquidGlass -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        UiStyle.Material3 -> MaterialTheme.colorScheme.primaryContainer
    }
    val trackContentColor = when (uiStyle) {
        UiStyle.Miuix -> MiuixTheme.colorScheme.primary
        UiStyle.LiquidGlass -> MaterialTheme.colorScheme.primary
        UiStyle.Material3 -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val fillColor = when (uiStyle) {
        UiStyle.Miuix -> MiuixTheme.colorScheme.primary
        UiStyle.LiquidGlass -> MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
        UiStyle.Material3 -> MaterialTheme.colorScheme.primary
    }
    val fillContentColor = when (uiStyle) {
        UiStyle.Miuix -> MiuixTheme.colorScheme.onPrimary
        UiStyle.LiquidGlass,
        UiStyle.Material3,
        -> MaterialTheme.colorScheme.onPrimary
    }

    val minHeight = 48.dp
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .clip(shape)
            .background(trackColor)
            .then(
                if (uiStyle == UiStyle.LiquidGlass) {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f), shape)
                } else {
                    Modifier
                },
            ).testTag(UPDATE_DOWNLOAD_PROGRESS_BUTTON_TAG)
            .semantics {
                progressBarRangeInfo = if (rawProgress != null) {
                    ProgressBarRangeInfo(current = rawProgress, range = 0f..1f)
                } else {
                    ProgressBarRangeInfo.Indeterminate
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge) {
            CompositionLocalProvider(LocalContentColor provides trackContentColor) {
                Text(
                    text = text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clearAndSetSemantics {}
                    .drawWithContent {
                        val left = if (rawProgress != null) 0f else size.width * indeterminateOffset
                        val right = if (rawProgress != null) {
                            size.width * animatedProgress.coerceIn(0f, 1f)
                        } else {
                            size.width * (indeterminateOffset + 0.35f)
                        }
                        clipRect(left = left.coerceIn(0f, size.width), right = right.coerceIn(0f, size.width)) {
                            this@drawWithContent.drawContent()
                        }
                    }.background(fillColor),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides fillContentColor) {
                    Text(
                        text = text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}
