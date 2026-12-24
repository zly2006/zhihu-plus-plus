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

package com.github.zly2006.zhihu.viewmodel.filter

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.test.runTest
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals

class ContentFilterDatabaseTest {
    @Test
    fun createsJvmRoomDatabaseAndStoresKeyword() = runTest {
        val database = getContentFilterDatabase(
            createTempDirectory("content-filter-room").resolve("content-filter.db").toFile(),
        )

        val keywordId = database.blockedKeywordDao().insertKeyword(
            BlockedKeyword(keyword = "noise"),
        )

        val keywords = database.blockedKeywordDao().getAllKeywords()
        assertEquals(1L, keywordId)
        assertEquals(listOf("noise"), keywords.map { it.keyword })
        database.close()
    }

    @Test
    fun storesBlockedQuestionAuthor() = runTest {
        val database = getContentFilterDatabase(
            createTempDirectory("content-filter-room-question-author").resolve("content-filter.db").toFile(),
        )

        database.blockedQuestionAuthorDao().insertUser(
            BlockedQuestionAuthor(
                userId = "asker-id",
                userName = "提问者",
                urlToken = "asker-token",
            ),
        )

        val authors = database.blockedQuestionAuthorDao().getAllUsers()
        assertEquals(listOf("asker-id"), authors.map { it.userId })
        assertEquals(listOf("提问者"), authors.map { it.userName })
        database.close()
    }

    @Test
    fun opensExistingRoom2V7DatabaseWithoutDataLoss() = runTest {
        val dbFile = createTempDirectory("content-filter-room2-v7").resolve("content-filter.db").toFile()
        BundledSQLiteDriver().open(dbFile.absolutePath).use { connection ->
            connection.execSQL("PRAGMA user_version = 7")
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `content_view_records` (`id` TEXT NOT NULL, `targetType` TEXT NOT NULL, `targetId` TEXT NOT NULL, `viewCount` INTEGER NOT NULL, `hasInteraction` INTEGER NOT NULL, `firstViewTime` INTEGER NOT NULL, `lastViewTime` INTEGER NOT NULL, `lastInteractionTime` INTEGER, PRIMARY KEY(`id`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `blocked_keywords` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `keyword` TEXT NOT NULL, `keywordType` TEXT NOT NULL, `caseSensitive` INTEGER NOT NULL, `isRegex` INTEGER NOT NULL, `createdTime` INTEGER NOT NULL)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `blocked_users` (`userId` TEXT NOT NULL, `userName` TEXT NOT NULL, `urlToken` TEXT, `avatarUrl` TEXT, `createdTime` INTEGER NOT NULL, PRIMARY KEY(`userId`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `blocked_question_authors` (`userId` TEXT NOT NULL, `userName` TEXT NOT NULL, `urlToken` TEXT, `avatarUrl` TEXT, `createdTime` INTEGER NOT NULL, PRIMARY KEY(`userId`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `blocked_content_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `contentId` TEXT NOT NULL, `contentType` TEXT NOT NULL, `title` TEXT NOT NULL, `excerpt` TEXT, `authorName` TEXT, `authorId` TEXT, `blockedTime` INTEGER NOT NULL, `blockReason` TEXT NOT NULL, `matchedKeywords` TEXT NOT NULL)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `blocked_topics` (`topicId` TEXT NOT NULL, `topicName` TEXT NOT NULL, `addedTime` INTEGER NOT NULL, PRIMARY KEY(`topicId`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `blocked_feed_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `questionId` INTEGER, `authorName` TEXT, `authorId` TEXT, `url` TEXT, `content` TEXT, `blockedReason` TEXT NOT NULL, `navDestinationJson` TEXT, `feedJson` TEXT, `blockedTime` INTEGER NOT NULL)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `content_open_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `contentType` TEXT NOT NULL, `contentId` TEXT NOT NULL, `questionId` INTEGER, `openFrom` TEXT NOT NULL, `openedAt` INTEGER NOT NULL)",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_content_open_events_contentType_contentId` ON `content_open_events` (`contentType`, `contentId`)",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_content_open_events_openedAt` ON `content_open_events` (`openedAt`)",
            )
            connection.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            connection.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '4b1338bfb2a46778c8f73b702d44b54a')",
            )
            connection.execSQL(
                "INSERT INTO `blocked_keywords` (`keyword`, `keywordType`, `caseSensitive`, `isRegex`, `createdTime`) VALUES ('legacy-v7-keyword', 'EXACT_MATCH', 0, 0, 1700000000000)",
            )
            connection.execSQL(
                "INSERT INTO `blocked_question_authors` (`userId`, `userName`, `urlToken`, `avatarUrl`, `createdTime`) VALUES ('u1', '旧库作者', 'old-author', NULL, 1700000000000)",
            )
        }

        val database = getContentFilterDatabase(dbFile)
        assertEquals(listOf("legacy-v7-keyword"), database.blockedKeywordDao().getAllKeywords().map { it.keyword })
        assertEquals(listOf("u1"), database.blockedQuestionAuthorDao().getAllUsers().map { it.userId })
        database.close()
    }

    @Test
    fun migratesExistingRoom2V6DatabaseToV7() = runTest {
        val dbFile = createTempDirectory("content-filter-room2-v6").resolve("content-filter.db").toFile()
        BundledSQLiteDriver().open(dbFile.absolutePath).use { connection ->
            connection.execSQL("PRAGMA user_version = 6")
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `content_view_records` (`id` TEXT NOT NULL, `targetType` TEXT NOT NULL, `targetId` TEXT NOT NULL, `viewCount` INTEGER NOT NULL, `hasInteraction` INTEGER NOT NULL, `firstViewTime` INTEGER NOT NULL, `lastViewTime` INTEGER NOT NULL, `lastInteractionTime` INTEGER, PRIMARY KEY(`id`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `blocked_keywords` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `keyword` TEXT NOT NULL, `keywordType` TEXT NOT NULL, `caseSensitive` INTEGER NOT NULL, `isRegex` INTEGER NOT NULL, `createdTime` INTEGER NOT NULL)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `blocked_users` (`userId` TEXT NOT NULL, `userName` TEXT NOT NULL, `urlToken` TEXT, `avatarUrl` TEXT, `createdTime` INTEGER NOT NULL, PRIMARY KEY(`userId`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `blocked_content_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `contentId` TEXT NOT NULL, `contentType` TEXT NOT NULL, `title` TEXT NOT NULL, `excerpt` TEXT, `authorName` TEXT, `authorId` TEXT, `blockedTime` INTEGER NOT NULL, `blockReason` TEXT NOT NULL, `matchedKeywords` TEXT NOT NULL)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `blocked_topics` (`topicId` TEXT NOT NULL, `topicName` TEXT NOT NULL, `addedTime` INTEGER NOT NULL, PRIMARY KEY(`topicId`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `blocked_feed_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `questionId` INTEGER, `authorName` TEXT, `authorId` TEXT, `url` TEXT, `content` TEXT, `blockedReason` TEXT NOT NULL, `navDestinationJson` TEXT, `feedJson` TEXT, `blockedTime` INTEGER NOT NULL)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `content_open_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `contentType` TEXT NOT NULL, `contentId` TEXT NOT NULL, `questionId` INTEGER, `openFrom` TEXT NOT NULL, `openedAt` INTEGER NOT NULL)",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_content_open_events_contentType_contentId` ON `content_open_events` (`contentType`, `contentId`)",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_content_open_events_openedAt` ON `content_open_events` (`openedAt`)",
            )
            connection.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            connection.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'legacy-v6-hash')",
            )
            connection.execSQL(
                "INSERT INTO `blocked_keywords` (`keyword`, `keywordType`, `caseSensitive`, `isRegex`, `createdTime`) VALUES ('legacy-v6-keyword', 'EXACT_MATCH', 0, 0, 1700000000000)",
            )
        }

        val database = getContentFilterDatabase(dbFile)
        assertEquals(listOf("legacy-v6-keyword"), database.blockedKeywordDao().getAllKeywords().map { it.keyword })
        database.blockedQuestionAuthorDao().insertUser(
            BlockedQuestionAuthor(userId = "after-mig", userName = "迁移后作者"),
        )
        assertEquals(listOf("after-mig"), database.blockedQuestionAuthorDao().getAllUsers().map { it.userId })
        database.close()
    }
}
