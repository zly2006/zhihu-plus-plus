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

package com.github.zly2006.zhihu.export

import kotlinx.coroutines.runBlocking
import java.util.zip.ZipFile
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals

class CollectionArchiveSafetyTest {
    @Test
    fun secondExportKeepsBothArchivesWhenNamesCoincide() = runBlocking {
        val directory = createTempDirectory("collection-export-").toFile()
        try {
            suspend fun export(body: String): String {
                val result = exportCollectionItemsToZip(
                    collectionTitle = "Reading",
                    items = listOf(body),
                    outputDir = directory,
                    timestampMillis = 1_780_076_201_000L,
                    displayTitle = { "Answer" },
                    resolveItem = { ResolvedCollectionHtmlExportItem("answer.html", it) },
                    onProgress = {},
                )
                return checkNotNull(result.zipFilePath)
            }

            fun readAnswer(path: String): String = ZipFile(path).use { zip ->
                zip.getInputStream(zip.getEntry("answer.html")).bufferedReader().use { it.readText() }
            }

            val first = export("first")
            val second = export("second")

            assertEquals("first", readAnswer(first))
            assertEquals("second", readAnswer(second))
        } finally {
            directory.deleteRecursively()
        }
    }
}
