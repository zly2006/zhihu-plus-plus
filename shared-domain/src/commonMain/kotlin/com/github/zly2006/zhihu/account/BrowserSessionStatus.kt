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

import com.github.zly2006.zhihu.data.redactDiagnosticText
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure

internal enum class BrowserSessionStatus { Unchecked, MissingBridge, Guest, Authenticated, Expired, Denied, Unavailable }

private fun browserFailureMessage(message: String, detail: String?): String {
    val safeDetail = detail
        ?.takeIf { it.length <= 200 }
        ?.let(::redactDiagnosticText)
        ?.filterNot(Char::isISOControl)
        ?.trim()
        ?.take(200)
    return if (safeDetail.isNullOrEmpty()) message else "$message\n$safeDetail"
}

internal class BrowserBridgeException(
    val status: BrowserSessionStatus,
    detail: String? = null,
) : DisplayFailure({
        browserFailureMessage(
            when (status) {
                BrowserSessionStatus.MissingBridge -> DomainStrings.bridgeMissing
                BrowserSessionStatus.Guest -> DomainStrings.bridgeGuest
                BrowserSessionStatus.Expired -> DomainStrings.bridgeExpired
                BrowserSessionStatus.Denied -> DomainStrings.bridgeDenied
                else -> DomainStrings.bridgeUnavailable
            },
            detail,
        )
    })

/** 请求已交给浏览器网络层，但没有可确认的业务结果；调用方必须先核对，不能自动重发。 */
internal class BrowserMutationUncertain(
    detail: String? = null,
) : IllegalStateException(
        browserFailureMessage("请求可能已生效，但未收到可确认的结果。请先在知乎核对；不会自动重发。", detail),
    )

/** 请求桥在提交写入之前拒绝请求；区别于可能已生效的未知结果。 */
class BrowserBusinessRequestRejected(
    message: String,
) : IllegalStateException(message)
