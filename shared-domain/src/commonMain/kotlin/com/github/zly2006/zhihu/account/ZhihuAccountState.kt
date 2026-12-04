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

import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** 唯一持久账号状态；先提交存储再发布，只通过同一账号事务修改。 */
internal class ZhihuAccountState(
    private val repository: ZhihuAccountRepository?,
    private val sessionLock: AccountSessionLock,
    private val onStorageChanged: () -> Unit,
) {
    private val mutableState = MutableStateFlow(repository?.loadAccounts() ?: ZhihuAccounts())
    val state: StateFlow<ZhihuAccounts> = mutableState.asStateFlow()
    val value: ZhihuAccounts
        get() = state.value

    fun reload() = sessionLock.withLock {
        mutableState.value = repository?.loadAccounts() ?: ZhihuAccounts()
    }

    fun saveCurrent(session: ZhihuAccountSession, reauthenticated: Boolean = false) = sessionLock.withLock {
        val current = value
        val activeId = current.activeAccountId
        val updated = if (activeId == null) {
            if (!session.login) {
                current.copy(guestCookies = session.cookies.toMap())
            } else {
                val id = session.accountSlotId()
                ZhihuAccounts(id, listOf(ZhihuSavedAccount(id, session)))
            }
        } else {
            current.copy(
                accounts = current.accounts.map { account ->
                    if (account.id != activeId) {
                        account
                    } else {
                        account.copy(session = session, pendingCommentIdentity = account.pendingCommentIdentity.takeUnless { reauthenticated })
                    }
                },
            )
        }
        persist(updated)
    }

    fun saveAccount(id: String, session: ZhihuAccountSession) = sessionLock.withLock {
        val current = value
        persist(current.copy(accounts = current.accounts.map { if (it.id == id) it.copy(session = session) else it }))
    }

    fun updateAccount(account: ZhihuSavedAccount) = sessionLock.withLock {
        val current = value
        if (current.accounts.none { it.id == account.id }) throw DisplayFailure { DomainStrings.accountSignedOut }
        persist(current.copy(accounts = current.accounts.map { if (it.id == account.id) account else it }))
    }

    fun saveGuestVerificationCookies(cookies: Map<String, String>) = sessionLock.withLock {
        persist(value.copy(guestCookies = value.guestCookies + cookies.filterKeys { it != "z_c0" }))
    }

    fun selectOrAdd(session: ZhihuAccountSession) = sessionLock.withLock {
        val existing = value.accounts.firstOrNull { it.session.hasSameIdentityAs(session) }
        if (existing != null) {
            persist(
                value.copy(
                    activeAccountId = existing.id,
                    accounts = value.accounts.map { if (it.id == existing.id) it.copy(session = session, pendingCommentIdentity = null) else it },
                ),
            )
        } else {
            val id = session.accountSlotId()
            persist(ZhihuAccounts(id, value.accounts + ZhihuSavedAccount(id, session)))
        }
    }

    fun select(id: String, session: ZhihuAccountSession) = sessionLock.withLock {
        require(value.accounts.any { it.id == id }) { DomainStrings.switchAccountMissing }
        persist(
            value.copy(
                activeAccountId = id,
                accounts = value.accounts.map { if (it.id == id) it.copy(session = session) else it },
            ),
        )
    }

    fun remove(id: String) = sessionLock.withLock {
        val remaining = value.accounts.filterNot { it.id == id }
        val activeId = if (value.activeAccountId == id) remaining.firstOrNull()?.id else value.activeAccountId
        persist(ZhihuAccounts(activeId, remaining))
    }

    fun removeCurrent() = sessionLock.withLock {
        value.activeAccountId?.let(::remove) ?: persist(ZhihuAccounts())
    }

    private fun persist(accounts: ZhihuAccounts) {
        val current = value
        val previous = current.accounts.associateBy(ZhihuSavedAccount::id)
        val snapshot = accounts.copy(
            accounts = accounts.accounts.map { account ->
                val stored = previous[account.id]
                if (account === stored) {
                    account
                } else {
                    account.copy(
                        session = account.session.ownedSnapshot(stored?.session),
                        pendingCommentIdentity = account.pendingCommentIdentity?.ownedSnapshot(stored?.pendingCommentIdentity),
                    )
                }
            },
            guestCookies = if (accounts.guestCookies === current.guestCookies) current.guestCookies else accounts.guestCookies.toMap(),
        )
        try {
            if (repository != null) {
                if (snapshot.accounts.isEmpty() && snapshot.guestCookies.isEmpty()) {
                    repository.clear()
                } else {
                    repository.saveAccounts(snapshot)
                }
            }
        } catch (error: ZhihuAccountStorageChangedException) {
            onStorageChanged()
            throw error
        }
        mutableState.value = snapshot
    }
}

/** 只复制新接收的数据；评论恢复使用会话引用判断来源是否已被替换。 */
private fun ZhihuAccountSession.ownedSnapshot(previous: ZhihuAccountSession?): ZhihuAccountSession = if (this === previous) {
    this
} else {
    copy(
        cookies = if (cookies === previous?.cookies) cookies else cookies.toMap(),
        self = if (self === previous?.self) self else self?.ownedSnapshot(),
    )
}

private fun JsonElement.ownedSnapshot(): JsonElement = when (this) {
    is JsonObject -> JsonObject(mapValues { (_, value) -> value.ownedSnapshot() })
    is JsonArray -> JsonArray(map { it.ownedSnapshot() })
    else -> this
}

internal val ZhihuAccountSession.canRenewCredentials: Boolean
    get() = login && !profile?.id.isNullOrBlank() && !mobileRefreshToken.isNullOrBlank()

internal fun ZhihuAccountSession.hasSameIdentityAs(other: ZhihuAccountSession): Boolean {
    if (login != other.login) return false
    if (!login) return true
    val identity = accountIdentityKey()
    val otherIdentity = other.accountIdentityKey()
    return identity != null && identity == otherIdentity
}
