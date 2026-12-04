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

import kotlinx.io.files.Path
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AccountDataSafetyTest {
    @Test
    fun rejectsInvalidAccountDataWithoutOverwritingIt() = withAccountFile { file ->
        val original = """{"activeAccountId":"fixture-missing","accounts":[]}"""
        file.writeText(original)

        assertFailsWith<IllegalStateException> {
            ZhihuAccountRepository(Path(file.path)).loadAccounts()
        }

        assertEquals(original, file.readText())
    }

    @Test
    fun failedSaveKeepsTheLastCommittedAccountFile() = withAccountFile { file ->
        val repository = ZhihuAccountRepository(Path(file.path))
        val account = ZhihuSavedAccount("fixture-a", ZhihuAccountSession(login = true, username = "Fixture A"))
        repository.saveAccounts(ZhihuAccounts(account.id, listOf(account)))
        val committed = file.readText()

        // Force the temporary write to fail without disabling access to the committed file.
        check(file.resolveSibling("${file.name}.tmp").mkdir())
        assertFailsWith<IOException> { repository.saveAccounts(ZhihuAccounts()) }

        assertEquals(committed, file.readText())
    }

    private fun withAccountFile(test: (File) -> Unit) {
        val directory = Files.createTempDirectory("account-data-safety-").toFile()
        try {
            test(directory.resolve("accounts.json"))
        } finally {
            directory.deleteRecursively()
        }
    }
}
