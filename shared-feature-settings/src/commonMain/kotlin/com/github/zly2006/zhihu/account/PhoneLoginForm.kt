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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore

@Composable
fun rememberPhoneLoginState(): PhoneLoginState {
    val owner = rememberZhihuAccountStore()
    val client = owner.client
    val saver = remember(owner, client) {
        listSaver<PhoneLoginState, Any>(
            save = { listOf(it.phoneNumber.text.toString(), it.agreementAccepted, it.country.code, it.country.name, it.country.abbr) },
            restore = {
                PhoneLoginState(
                    engine = owner.engine,
                    initialCookies = owner.accountsState.value.guestCookies,
                    onFailure = { record, cookies -> client.reportHttpFailure(record, ZhihuRequestIdentity.LoginCandidate(cookies)) },
                    phoneNumber = it[0] as String,
                    agreementAccepted = it[1] as Boolean,
                    country = if (it.size >= 5) {
                        PhoneLoginCountry(code = it[2] as String, name = it[3] as String, abbr = it[4] as String)
                    } else {
                        DEFAULT_COUNTRY
                    },
                )
            },
        )
    }
    val state = rememberSaveable(owner, client, saver = saver) {
        PhoneLoginState(
            owner.engine,
            initialCookies = owner.accountsState.value.guestCookies,
            onFailure = { record, cookies -> client.reportHttpFailure(record, ZhihuRequestIdentity.LoginCandidate(cookies)) },
        )
    }
    LaunchedEffect(state) { state.runResendCooldown() }
    LaunchedEffect(state) { state.clearVerificationOnPhoneChanges() }
    DisposableEffect(state) {
        onDispose(state::close)
    }
    return state
}
