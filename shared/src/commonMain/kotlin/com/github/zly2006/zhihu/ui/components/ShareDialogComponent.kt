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

package com.github.zly2006.zhihu.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInCubic
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.Topic
import com.github.zly2006.zhihu.platform.PlainTextClipboard
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.theme.LocalLiquidGlassOverlay
import com.github.zly2006.zhihu.theme.LocalUiStyle
import com.github.zly2006.zhihu.theme.SuppressModalOverlayEffect
import com.github.zly2006.zhihu.theme.UiStyle
import com.github.zly2006.zhihu.theme.liquidGlassSemanticTokens
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 通用分享弹窗内容。
 *
 * 弹窗采用底部滑入的操作面板，提供系统分享、复制链接和跳转分享设置三个动作。它只负责视觉和点击分发，
 * 具体分享、复制和设置导航由调用方注入，方便文章、问题、想法等内容复用同一套交互。
 */
@Composable
fun ShareDialogContent(
    showDialog: Boolean,
    onDismissRequest: () -> Unit,
    onShareClick: () -> Unit,
    onCopyClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = showDialog,
        enter = fadeIn(animationSpec = tween(300)),
        exit = fadeOut(animationSpec = tween(300)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable { onDismissRequest() },
        ) {
            AnimatedVisibility(
                visible = showDialog,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(300, easing = EaseOutCubic),
                ),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(300, easing = EaseInCubic),
                ),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                val uiStyle = LocalUiStyle.current
                val glassTokens = liquidGlassSemanticTokens()
                SuppressModalOverlayEffect()
                CompositionLocalProvider(LocalLiquidGlassOverlay provides (uiStyle == UiStyle.LiquidGlass)) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = false) { /* 阻止点击穿透 */ },
                        shape = when (uiStyle) {
                            UiStyle.LiquidGlass -> RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                            UiStyle.Miuix -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                            UiStyle.Material3 -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                        },
                        color = when (uiStyle) {
                            UiStyle.LiquidGlass -> glassTokens.modalCanvas
                            UiStyle.Miuix -> MiuixTheme.colorScheme.surface
                            UiStyle.Material3 -> MaterialTheme.colorScheme.surface
                        },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(16.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(if (uiStyle == UiStyle.LiquidGlass) 36.dp else 40.dp)
                                        .height(if (uiStyle == UiStyle.LiquidGlass) 5.dp else 4.dp)
                                        .background(
                                            if (uiStyle == UiStyle.LiquidGlass) Color(0x558E8E93) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                            CircleShape,
                                        ),
                                )
                            }

                            if (uiStyle == UiStyle.LiquidGlass) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(22.dp),
                                    color = glassTokens.contentSurface,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ) {
                                    Column {
                                        MenuActionButton(
                                            icon = Icons.Filled.Share,
                                            text = "分享",
                                            iconTileColor = glassTokens.settingIconBlue,
                                            groupedInLiquidGlass = true,
                                            onClick = onShareClick,
                                        )
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                                            thickness = 0.5.dp,
                                            color = glassTokens.separator,
                                        )
                                        MenuActionButton(
                                            icon = Icons.Filled.ContentCopy,
                                            text = "复制链接",
                                            iconTileColor = glassTokens.settingIconTeal,
                                            groupedInLiquidGlass = true,
                                            onClick = onCopyClick,
                                        )
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 60.dp, end = 16.dp),
                                            thickness = 0.5.dp,
                                            color = glassTokens.separator,
                                        )
                                        MenuActionButton(
                                            icon = Icons.Filled.Settings,
                                            text = "分享设置",
                                            iconTileColor = glassTokens.settingIconNeutral,
                                            groupedInLiquidGlass = true,
                                            onClick = onSettingsClick,
                                        )
                                    }
                                }
                            } else {
                                MenuActionButton(
                                    icon = Icons.Filled.Share,
                                    text = "分享",
                                    onClick = onShareClick,
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                MenuActionButton(
                                    icon = Icons.Filled.ContentCopy,
                                    text = "复制链接",
                                    onClick = onCopyClick,
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                MenuActionButton(
                                    icon = Icons.Filled.Settings,
                                    text = "分享设置",
                                    onClick = onSettingsClick,
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuActionButton(
    icon: ImageVector,
    text: String,
    enabled: Boolean = true,
    iconTileColor: Color = liquidGlassSemanticTokens().settingIconBlue,
    groupedInLiquidGlass: Boolean = false,
    backgroundColor: Color = if (LocalUiStyle.current == UiStyle.LiquidGlass) {
        liquidGlassSemanticTokens().contentSurface
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    },
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit,
) {
    if (groupedInLiquidGlass) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { onClick() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconTileColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        return
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) backgroundColor else backgroundColor.copy(alpha = 0.5f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) contentColor else contentColor.copy(alpha = 0.5f),
            )
        }
    }
}

enum class ShareAction {
    Share,
    DirectShare,
    CopyLink,
}

interface ShareActionExecutor {
    operator fun invoke(
        action: ShareAction,
        content: NavDestination,
        shareText: String,
    )
}

@Composable
expect fun rememberShareActionExecutor(): ShareActionExecutor

internal fun clipboardShareActionExecutor(
    copyPlainText: PlainTextClipboard,
    userMessages: UserMessageSink,
): ShareActionExecutor = object : ShareActionExecutor {
    override fun invoke(action: ShareAction, content: NavDestination, shareText: String) {
        if (action == ShareAction.CopyLink) {
            copyPlainText("Link", shareText)
            userMessages.showMessage("已复制链接")
        } else {
            copyPlainText("Share", shareText)
            userMessages.showMessage("已复制分享文本")
        }
    }
}

@Composable
fun ShareDialog(
    content: NavDestination,
    shareText: String,
    showDialog: Boolean,
    onDismissRequest: () -> Unit,
) {
    val navigator = LocalNavigator.current
    val executeShareAction = rememberShareActionExecutor()

    ShareDialogContent(
        showDialog = showDialog,
        onDismissRequest = onDismissRequest,
        onShareClick = {
            onDismissRequest()
            executeShareAction(ShareAction.Share, content, shareText)
        },
        onCopyClick = {
            onDismissRequest()
            executeShareAction(ShareAction.CopyLink, content, shareText)
        },
        onSettingsClick = {
            onDismissRequest()
            navigator.onNavigate(Account.AppearanceSettings(setting = "shareAction"))
        },
    )
}

/**
 * 根据用户的分享偏好执行默认分享动作。
 *
 * `shareActionMode=ask` 时打开弹窗，`copy` 时直接复制，`share` 时直接调用系统分享。新增分享入口时优先走这里，
 * 避免不同页面对同一个设置项解释不一致。
 */
fun handleShareAction(
    content: NavDestination,
    settings: SettingsStore,
    executeShareAction: ShareActionExecutor,
    onShowDialog: () -> Unit,
) {
    val shareText = getShareText(content) ?: return
    when (settings.getString("shareActionMode", "ask")) {
        "copy" -> executeShareAction(ShareAction.CopyLink, content, shareText)
        "share" -> executeShareAction(ShareAction.DirectShare, content, shareText)
        else -> onShowDialog()
    }
}

fun getShareText(content: NavDestination, title: String = "", authorName: String = ""): String? = when (content) {
    is Article -> {
        when (content.type) {
            ArticleType.Answer -> {
                "https://www.zhihu.com/answer/${content.id}\n【$title - $authorName 的回答】"
            }
            ArticleType.Article -> {
                "https://zhuanlan.zhihu.com/p/${content.id}\n【$title - $authorName 的文章】"
            }
        }
    }
    is Question -> {
        "https://www.zhihu.com/question/${content.questionId}\n【${content.title}】"
    }
    is Pin -> {
        "https://www.zhihu.com/pin/${content.id}"
    }
    is Topic -> {
        "https://www.zhihu.com/topic/${content.id}\n【${content.name.ifBlank { title.ifBlank { "知乎话题" } }}】"
    }
    else -> null
}

fun getShareTitle(content: NavDestination): String = when (content) {
    is Article -> content.title + when (content.type) {
        ArticleType.Answer -> " - ${content.authorName} 的回答"
        ArticleType.Article -> " - ${content.authorName} 的文章"
    }
    is Question -> content.title
    is Topic -> content.name.ifBlank { "知乎话题" }
    else -> "分享内容"
}
