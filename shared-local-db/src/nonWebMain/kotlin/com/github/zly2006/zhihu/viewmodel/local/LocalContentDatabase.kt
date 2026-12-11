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

import androidx.room3.ColumnTypeConverters
import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabase.Builder
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.async.executeSQL
import com.github.zly2006.zhihu.data.applyPlatformDriver
import kotlinx.coroutines.Dispatchers

@Database(
    entities = [TaskRow::class, ResultRow::class, FeedRow::class, BehaviorRow::class],
    version = 6,
    exportSchema = false,
)
@ColumnTypeConverters(LocalDatabaseConverters::class)
@ConstructedBy(LocalContentDatabaseConstructor::class)
internal abstract class RoomLocalContentDatabase :
    RoomDatabase(),
    LocalContentDatabase {
    final override fun closeDatabase() = super.close()

    abstract override fun contentDao(): RoomLocalContentDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT")
internal expect object LocalContentDatabaseConstructor : RoomDatabaseConstructor<RoomLocalContentDatabase> {
    override fun initialize(): RoomLocalContentDatabase
}

internal fun buildLocalContentDatabase(
    builder: Builder<RoomLocalContentDatabase>,
): RoomLocalContentDatabase = builder
    .addMigrations(object : Migration(5, 6) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.executeSQL("ALTER TABLE crawling_results ADD COLUMN filterFactsJson TEXT")
        }
    })
    .applyPlatformDriver()
    .setQueryCoroutineContext(Dispatchers.Default)
    .build()
