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

import com.github.zly2006.zhihu.util.AppLog
import kotlinx.atomicfu.locks.reentrantLock
import kotlinx.atomicfu.locks.withLock

/** Cookie 保存与账号切换共用状态事务，资源释放延后到最外层事务解锁之后。 */
class AccountSessionLock {
    private class Release(
        val action: () -> Unit,
        val propagateFailure: Boolean,
    )

    private val lock = reentrantLock()
    private var depth = 0
    private var releases = mutableListOf<Release>()

    fun <T> withLock(block: () -> T): T {
        var pending: List<Release> = emptyList()
        var operationFailure: Throwable? = null
        try {
            return lock.withLock {
                depth++
                try {
                    block()
                } finally {
                    depth--
                    if (depth == 0 && releases.isNotEmpty()) {
                        pending = releases
                        releases = mutableListOf()
                    }
                }
            }
        } catch (error: Throwable) {
            operationFailure = error
            throw error
        } finally {
            releaseAll(pending, operationFailure)
        }
    }

    /** 只登记释放，不延迟状态变更；独立调用会在返回前执行。重入释放使用自己的新批次。 */
    fun releaseAfterUnlock(propagateFailure: Boolean = false, release: () -> Unit) {
        withLock {
            releases += Release(release, propagateFailure)
        }
    }

    private fun releaseAll(pending: List<Release>, operationFailure: Throwable?) {
        if (pending.isEmpty()) return
        val failures = mutableListOf<Throwable>()
        var propagation: Throwable? = null
        for (release in pending) {
            try {
                release.action()
            } catch (error: Throwable) {
                failures += error
                if (release.propagateFailure && propagation == null) propagation = error
            }
        }
        if (failures.isEmpty()) return
        val primary = operationFailure ?: failures.firstOrNull { it !is Exception } ?: propagation
        if (primary != null) {
            failures.forEach { if (it !== primary) primary.addSuppressed(it) }
            if (primary !== operationFailure) throw primary
        } else {
            // 失败正文可能携带请求信息；普通释放异常只输出数量，不中断其它资源释放。
            AppLog.w("AccountSession", "账号资源释放失败：${failures.size} 项")
        }
    }
}
