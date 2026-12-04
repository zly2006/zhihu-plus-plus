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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import io.ktor.http.Url

/** 登录模块在应用根提供当前账号的官方扫码确认页；解码层不持有凭据。 */
val LocalAccountQrConfirmationOpener = staticCompositionLocalOf<((String) -> Unit)?> { null }

/** 解码内容是外部输入；限制官方 HTTPS 确认路径，不允许 URL 凭据或其他端口。 */
internal fun isOfficialAccountQrUrl(value: String): Boolean {
    if (value.length > 8192 || value.any { it.isWhitespace() || it.isISOControl() || it == '?' || it == '#' }) return false
    val url = runCatching { Url(value) }.getOrNull() ?: return false
    return url.protocol.name == "https" &&
        url.host == "www.zhihu.com" &&
        url.port == 443 &&
        url.user == null &&
        url.password == null &&
        url.encodedQuery.isEmpty() &&
        url.fragment.isEmpty() &&
        Regex("/account/scan/login/[A-Za-z0-9_-]{1,256}/?").matches(url.encodedPath)
}

expect val isAccountQrScanSupported: Boolean

@Composable
expect fun rememberAccountQrScanAction(): () -> Unit
