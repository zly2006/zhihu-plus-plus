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

import com.github.zly2006.zhihu.i18n.AccountStrings
import io.ktor.client.request.get
import kotlinx.coroutines.flow.drop
import kotlinx.serialization.Serializable

@Serializable
internal data class PhoneLoginCountry(
    val code: String,
    val name: String,
    val abbr: String,
)

internal val DEFAULT_COUNTRY = PhoneLoginCountry(code = "+86", name = "中国", abbr = "CN")

internal val PhoneLoginCountry.displayName: String
    get() = if (this == DEFAULT_COUNTRY) AccountStrings.china else name

internal const val MAINLAND_PHONE_NUMBER_LENGTH = 11
internal const val MAX_PHONE_NUMBER_DIGITS = 15
internal val INVALID_PHONE_NUMBER_MESSAGE: String get() = AccountStrings.invalidMainlandPhone
internal val INVALID_INTERNATIONAL_PHONE_NUMBER_MESSAGE: String get() = AccountStrings.invalidInternationalPhone

/** 表单和请求共用归一化规则，非大陆号码只限制 E.164 的总长度与字符。 */
internal fun normalizePhoneNumber(phoneNumber: String, countryCode: String): String? {
    val prefix = countryCode.trim().replace(" ", "").replace("-", "")
    if (!prefix.startsWith('+') ||
        prefix.length < 2 ||
        prefix[1] !in '1'..'9' ||
        !prefix.drop(1).all { it in '0'..'9' }
    ) {
        return null
    }
    val compact = phoneNumber.trim().replace(" ", "").replace("-", "")
    val local = if (prefix == "+86") {
        when {
            compact.startsWith("+86") -> compact.removePrefix("+86")
            compact.startsWith("86") && compact.length == MAINLAND_PHONE_NUMBER_LENGTH + 2 -> compact.removePrefix("86")
            else -> compact
        }.takeIf { it.length == MAINLAND_PHONE_NUMBER_LENGTH && it.startsWith('1') }
    } else {
        compact
    } ?: return null
    if (local.isEmpty() || !local.all { it in '0'..'9' } || prefix.length - 1 + local.length > MAX_PHONE_NUMBER_DIGITS) {
        return null
    }
    return prefix + local
}
