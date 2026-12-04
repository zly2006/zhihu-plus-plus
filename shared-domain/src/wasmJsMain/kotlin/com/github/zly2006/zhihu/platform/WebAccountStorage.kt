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

@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.github.zly2006.zhihu.platform

import com.github.zly2006.zhihu.account.ZhihuAccountStorage
import com.github.zly2006.zhihu.account.ZhihuAccountStorageChangedException
import kotlin.js.JsAny

private const val ACCOUNT_KEY = "zhihu++:accounts:v1"

/** 仅保存本 origin 的应用账号，不写普通偏好、请求桥存储或官网 Cookie。 */
internal class WebAccountStorage : ZhihuAccountStorage {
    override fun read(): String? {
        var text: String? = null
        readWebAccounts(ACCOUNT_KEY) { success, value ->
            check(success) { "无法读取本地账号存储；原始数据未更改" }
            text = value
        }
        return text
    }

    override fun write(text: String, expectedText: String?) = commit(text, expectedText)

    override fun clear(expectedText: String?) = commit(null, expectedText)

    private fun commit(text: String?, expectedText: String?) {
        check(webAppWritesAllowed()) { "应用本地写入已停用；账号更改未保存" }
        when (writeWebAccounts(ACCOUNT_KEY, text, expectedText)) {
            0 -> Unit
            1 -> throw ZhihuAccountStorageChangedException()
            else -> error("无法更新本地账号存储；本次操作未完成")
        }
    }

    override fun observeChanges(onChanged: () -> Unit): AutoCloseable {
        val observation = checkNotNull(observeWebAccounts(ACCOUNT_KEY, onChanged)) { "无法监听本地账号存储更改" }
        return AutoCloseable { check(observation.close()) { "无法停止监听本地账号存储更改" } }
    }
}

@JsFun("(key, done) => { let value; try { value = localStorage.getItem(key); } catch { done(false, null); return; } done(true, value); }")
private external fun readWebAccounts(key: String, done: (Boolean, String?) -> Unit)

/** 同步核对覆盖 storage 事件尚未送达的窗口；localStorage 本身不提供跨进程事务。 */
@JsFun(
    """(key, text, expected) => {
        try {
            const storage = localStorage;
            if (storage.getItem(key) !== expected) return 1;
            if (text === null) storage.removeItem(key); else storage.setItem(key, text);
            return 0;
        } catch { return 2; }
    }""",
)
private external fun writeWebAccounts(key: String, text: String?, expected: String?): Int

private external interface WebAccountObservation : JsAny {
    fun close(): Boolean
}

@JsFun(
    """(key, changed) => {
        const listener = event => {
            if (event.key !== key && event.key !== null) return;
            let matches;
            try { matches = event.storageArea === localStorage; } catch { matches = true; }
            if (matches) changed();
        };
        try {
            window.addEventListener('storage', listener);
            return { close() {
                try { window.removeEventListener('storage', listener); return true; } catch { return false; }
            } };
        } catch { return null; }
    }""",
)
private external fun observeWebAccounts(key: String, changed: () -> Unit): WebAccountObservation?
