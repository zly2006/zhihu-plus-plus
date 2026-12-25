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

package com.github.zly2006.zhihu.viewmodel.local

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.test.runTest
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalContentDatabaseTest {
    @Test
    fun createsJvmRoomDatabaseAndStoresTask() = runTest {
        val database = getLocalContentDatabase(
            createTempDirectory("local-content-room").resolve("local-content.db").toFile(),
        )

        database.contentDao().insertTasks(
            listOf(
                CrawlingTask(
                    url = "https://www.zhihu.com/question/1",
                    reason = CrawlingReason.Trending,
                ),
            ),
        )

        val tasks = database.contentDao().getTasksByStatus(CrawlingStatus.NotStarted)
        assertEquals(listOf("https://www.zhihu.com/question/1"), tasks.map { it.url })
        database.close()
    }

    @Test
    fun opensExistingRoom2V5DatabaseWithoutDataLoss() = runTest {
        val dbFile = createTempDirectory("local-content-room2-v5").resolve("local-content.db").toFile()
        BundledSQLiteDriver().open(dbFile.absolutePath).use { connection ->
            connection.execSQL("PRAGMA user_version = 5")
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `crawling_tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `url` TEXT NOT NULL, `reason` TEXT NOT NULL, `status` TEXT NOT NULL, `priority` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `executedAt` INTEGER, `errorMessage` TEXT)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `crawling_results` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `taskId` INTEGER NOT NULL, `contentId` TEXT NOT NULL, `title` TEXT NOT NULL, `summary` TEXT NOT NULL, `url` TEXT NOT NULL, `reason` TEXT NOT NULL, `score` REAL NOT NULL, `createdAt` INTEGER NOT NULL)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `local_feeds` (`id` TEXT NOT NULL, `resultId` INTEGER NOT NULL, `title` TEXT NOT NULL, `summary` TEXT NOT NULL, `reasonDisplay` TEXT NOT NULL, `navDestination` TEXT, `userFeedback` REAL NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `user_behaviors` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `contentId` TEXT NOT NULL, `action` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `duration` INTEGER)",
            )
            connection.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            connection.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '4df838cd2a331925d3deffbe833abba0')",
            )
            connection.execSQL(
                "INSERT INTO `crawling_tasks` (`url`, `reason`, `status`, `priority`, `createdAt`, `executedAt`, `errorMessage`) VALUES ('https://www.zhihu.com/question/42', 'Trending', 'NotStarted', 0, 1700000000000, NULL, NULL)",
            )
        }

        val database = getLocalContentDatabase(dbFile)
        val tasks = database.contentDao().getTasksByStatus(CrawlingStatus.NotStarted)
        assertEquals(listOf("https://www.zhihu.com/question/42"), tasks.map { it.url })
        database.close()
    }
}
