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

import com.github.zly2006.zhihu.platform.deleteNativeFile
import com.github.zly2006.zhihu.platform.nativeAccountFilePath
import com.github.zly2006.zhihu.platform.readNativeTextFile
import com.github.zly2006.zhihu.platform.writeNativeFileBytes

internal val defaultNativeAccountStore by lazy {
    ZhihuAccountStore(
        repository = ZhihuAccountRepository(NativeFileAccountSessionStore()),
    )
}

private class NativeFileAccountSessionStore : ZhihuAccountSessionStore {
    private val filePath: String by lazy(::nativeAccountFilePath)

    override fun readText(): String? = readNativeTextFile(filePath)

    override fun writeText(text: String) {
        writeNativeFileBytes(filePath, text.encodeToByteArray())
    }

    override fun delete() {
        deleteNativeFile(filePath)
    }
}
