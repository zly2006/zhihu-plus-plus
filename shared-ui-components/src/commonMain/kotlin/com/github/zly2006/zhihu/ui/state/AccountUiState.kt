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

package com.github.zly2006.zhihu.ui.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore

data class AccountUiState(
    val login: Boolean = false,
    val hasRequiredCookie: Boolean = true,
    val username: String = "",
    val avatarUrl: String? = null,
    val id: String = "",
    val urlToken: String? = null,
)

@Composable
fun rememberAccountUiState(): State<AccountUiState> {
    val accountStore = rememberZhihuAccountStore()
    val accounts = accountStore.accountsState.collectAsState()
    return remember(accounts) {
        derivedStateOf {
            val session = accounts.value.session
            AccountUiState(
                login = session.login,
                hasRequiredCookie = session.cookies["d_c0"]
                    .isNullOrBlank()
                    .not(),
                username = session.username,
                avatarUrl = session.profile?.avatarUrl,
                id = session.profile
                    ?.id
                    .orEmpty(),
                urlToken = session.profile?.urlToken,
            )
        }
    }
}
