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

package com.github.zly2006.zhihu.viewmodel

import androidx.lifecycle.viewModelScope
import com.github.zly2006.zhihu.notification.NotificationSettingsStore
import com.github.zly2006.zhihu.notification.NotificationType
import com.github.zly2006.zhihu.platform.SettingValue
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.ui.subscreens.SELECTED_MATH_FONT_KEY
import com.github.zly2006.zhihu.viewmodel.filter.BlockedKeyword
import com.github.zly2006.zhihu.viewmodel.filter.ContentFilterDatabase
import com.github.zly2006.zhihu.viewmodel.filter.openContentFilterDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val DAV_URL = "https://dav.example.test/"
private const val BLOCKLIST_PATH = "/zhihu-plus-plus/blocklist.json"
private const val SETTINGS_PATH = "/zhihu-plus-plus/settings.json"

@OptIn(ExperimentalCoroutinesApi::class)
class BackupDataSafetyTest {
    @Test
    fun backupDoesNotSendOrReplaceDeviceOnlySettings() = runTest {
        val settings = BackupSettingsStore().apply {
            putString("webdav_url", DAV_URL)
            putString("webdav_username", "local-dav-user")
            putString("webdav_password", "local-dav-password")
            putString("githubToken", "local-github-token")
            putString(SELECTED_MATH_FONT_KEY, "local-font")
            putInt("contentFontSize", 100)
        }
        val before = settings.snapshot()
        val remoteSettings =
            """
            {
              "version": 1,
              "exportTime": 0,
              "entries": {
                "webdav_password": {"type":"string", "value":"remote-password"},
                "githubToken": {"type":"string", "value":"remote-token"},
                "$SELECTED_MATH_FONT_KEY": {"type":"string", "value":"remote-font"},
                "contentFontSize": {"type":"int", "value":120}
              }
            }
            """.trimIndent()
        var upload: String? = null
        val client = HttpClient(MockEngine) {
            engine {
                addHandler { request ->
                    when (request.method.value to request.url.encodedPath) {
                        "MKCOL" to "/zhihu-plus-plus/", "PUT" to BLOCKLIST_PATH -> {
                            respond("", HttpStatusCode.Created)
                        }

                        "PUT" to SETTINGS_PATH -> {
                            upload = request.body.toByteArray().decodeToString()
                            respond("", HttpStatusCode.Created)
                        }

                        "GET" to BLOCKLIST_PATH -> {
                            respond("", HttpStatusCode.NotFound)
                        }

                        "GET" to SETTINGS_PATH -> {
                            respond(remoteSettings)
                        }

                        else -> {
                            error("Unexpected backup request: ${request.method} ${request.url}")
                        }
                    }
                }
            }
        }

        withBackupModel(settings, client) { model, _ ->
            model.upload()
            model.awaitRequest()
            val body = assertNotNull(upload, "No settings backup was uploaded")
            val entries = Json
                .parseToJsonElement(body)
                .jsonObject
                .getValue("entries")
                .jsonObject
            assertEquals(setOf("contentFontSize"), entries.keys)
            assertFalse("local-dav-password" in body || "local-github-token" in body, "Backup payload contains credentials")

            model.restore()
            model.awaitRequest()
            assertEquals(before + ("contentFontSize" to SettingValue.IntValue(120)), settings.snapshot())
        }
    }

    @Test
    fun unsupportedBackupVersionDoesNotRestoreAnything() = runTest {
        val settings = BackupSettingsStore().apply {
            putString("webdav_url", DAV_URL)
            putInt("contentFontSize", 100)
        }
        var servedSettings = false
        val client = HttpClient(MockEngine) {
            engine {
                addHandler { request ->
                    when (request.method.value to request.url.encodedPath) {
                        "GET" to BLOCKLIST_PATH -> {
                            respond("""{"version":4,"keywords":[{"keyword":"remote rule"}]}""")
                        }

                        "GET" to SETTINGS_PATH -> {
                            servedSettings = true
                            respond("""{"version":99,"exportTime":0,"entries":{"contentFontSize":{"type":"int","value":120}}}""")
                        }

                        else -> {
                            error("Unexpected restore request: ${request.method} ${request.url}")
                        }
                    }
                }
            }
        }

        withBackupModel(settings, client) { model, database ->
            val keywords = database.blockedKeywordDao()
            keywords.insertKeyword(BlockedKeyword(keyword = "local rule"))

            model.restore()
            model.awaitRequest()

            assertTrue(servedSettings, "Restore did not receive the incompatible settings backup")
            assertTrue(model.isStatusError, "Restore must reject the incompatible version")
            assertEquals(listOf("local rule"), keywords.getAllKeywords().map { it.keyword })
            assertEquals(100, settings.getInt("contentFontSize", 0))
        }
    }

    private suspend fun WebDavSyncViewModel.awaitRequest() {
        viewModelScope.coroutineContext.job.children
            .toList()
            .joinAll()
    }

    private suspend fun TestScope.withBackupModel(
        settings: SettingsStore,
        client: HttpClient,
        block: suspend (WebDavSyncViewModel, ContentFilterDatabase) -> Unit,
    ) {
        val directory = createTempDirectory("backup-safety-").toFile()
        try {
            val database = openContentFilterDatabase(directory.resolve("content-filter.db"))
            try {
                Dispatchers.setMain(StandardTestDispatcher(testScheduler))
                val model = WebDavSyncViewModel(settings, database, UnusedNotificationSettings, client)
                try {
                    block(model, database)
                } finally {
                    withContext(NonCancellable) {
                        model.viewModelScope.coroutineContext.job
                            .cancelAndJoin()
                    }
                }
            } finally {
                Dispatchers.resetMain()
                database.closeDatabase()
            }
        } finally {
            client.close()
            directory.deleteRecursively()
        }
    }

    private class BackupSettingsStore : SettingsStore() {
        private val values = mutableMapOf<String, SettingValue>()

        override fun readValue(key: String) = values[key]

        override fun readEntries(): Map<String, SettingValue> = values.toMap()

        override fun commit(updates: Map<String, SettingValue?>) {
            updates.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
        }

        override fun observeKeyChanges(onChanged: (String) -> Unit) = AutoCloseable { }
    }

    private object UnusedNotificationSettings : NotificationSettingsStore {
        override fun getSystemNotificationEnabled(type: NotificationType) = false

        override fun setSystemNotificationEnabled(type: NotificationType, enabled: Boolean) = Unit

        override fun getDisplayInAppEnabled(type: NotificationType) = false

        override fun setDisplayInAppEnabled(type: NotificationType, enabled: Boolean) = Unit

        override fun getAutoMarkAsReadEnabled() = false

        override fun setAutoMarkAsReadEnabled(enabled: Boolean) = Unit

        override fun getUnreadBadgeEnabled() = false

        override fun setUnreadBadgeEnabled(enabled: Boolean) = Unit
    }
}
