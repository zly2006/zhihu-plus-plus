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

import com.github.zly2006.zhihu.data.Http403Log
import com.github.zly2006.zhihu.data.HttpFailureKind
import com.github.zly2006.zhihu.data.HttpFailureRecord
import com.github.zly2006.zhihu.data.ZHIHU_ME_URL
import com.github.zly2006.zhihu.data.feedbackText
import com.github.zly2006.zhihu.util.downloadImageForDelivery
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import java.io.File
import java.nio.file.Files
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class AccountRequestSafetyTest {
    @Test
    fun failedOrAmbiguousLoginCannotReplaceSavedCredentials() = runTest {
        withScratchDirectory { directory ->
            val saved = signedInAccount("fixture-a")
            val repository = directory.seedAccounts(saved)
            val expected = repository.loadAccounts()
            for (body in listOf("""{"id":"fixture-a","success":false}""", """{"name":"fixture-a"}""")) {
                val engine = MockEngine { request ->
                    assertEquals(ZHIHU_ME_URL, request.url.toString())
                    respond(body, headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
                }
                ZhihuAccountStore(repository, engine).use { store ->
                    assertFalse(store.login(store.client, mutableMapOf("z_c0" to "candidate-cookie")))
                    assertEquals(expected, store.accountsState.value)
                    assertEquals(expected, repository.loadAccounts())
                }
            }
        }
    }

    @Test
    fun lateLoginCannotOverwriteTheSelectedAccountOrRestoreTheRemovedAccount() = runTest {
        withScratchDirectory { directory ->
            val first = signedInAccount("fixture-a")
            val next = signedInAccount("fixture-b")
            val repository = directory.seedAccounts(first, next)
            val verificationStarted = CompletableDeferred<Unit>()
            val releaseProfile = CompletableDeferred<Unit>()
            val engine = MockEngine { request ->
                assertEquals(ZHIHU_ME_URL, request.url.toString())
                verificationStarted.complete(Unit)
                releaseProfile.await()
                respond(
                    """{"id":"fixture-a","name":"Fixture A"}""",
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }

            ZhihuAccountStore(repository, engine).use { store ->
                val owner = store.client
                val login = async { store.login(owner, mutableMapOf("z_c0" to "fixture-late-cookie")) }
                verificationStarted.await()
                store.removeAccount(first.id)
                releaseProfile.complete(Unit)

                assertFalse(login.await())
                val expected = ZhihuAccounts(next.id, listOf(next))
                assertEquals(expected, store.accountsState.value)
                assertEquals(expected, repository.loadAccounts())
            }
        }
    }

    @Test
    fun replacedAccountCancelsAnInFlightWriteAndItsClientCannotSendAgain() = runTest {
        withScratchDirectory { directory ->
            val repository = directory.seedAccounts(signedInAccount("fixture-a"))
            val entered = CompletableDeferred<Unit>()
            var requests = 0
            val engine = MockEngine {
                requests++
                entered.complete(Unit)
                awaitCancellation()
            }

            ZhihuAccountStore(repository, engine).use { store ->
                val owner = store.client
                val write = async { owner.post("https://api.zhihu.com/fixture-mutation") { setBody("fixture-change") } }
                entered.await()
                store.replaceSession(signedInAccount("fixture-b").session)

                assertFailsWith<CancellationException> { write.await() }
                assertFailsWith<CancellationException> { owner.post("https://api.zhihu.com/fixture-mutation") }
                assertEquals(1, requests, "The replaced client must not send another write")
            }
        }
    }

    @Test
    fun expiredTicketDoesNotReplayAPostEvenWithARefreshToken() = runTest {
        withScratchDirectory { directory ->
            val repository = directory.seedAccounts(signedInAccount("fixture-a"))
            val url = "https://api.zhihu.com/fixture-mutation"
            val engine = MockEngine {
                respond(
                    """{"error":{"code":100,"message":"ERR_LOGIN_TICKET_EXPIRED"}}""",
                    status = HttpStatusCode.Unauthorized,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }

            ZhihuAccountStore(repository, engine).use { store ->
                val response = store.client.post(url) { setBody("fixture-change") }

                assertEquals(HttpStatusCode.Unauthorized, response.status)
                val sent = engine.requestHistory.single()
                assertEquals(HttpMethod.Post, sent.method)
                assertEquals(url, sent.url.toString())
            }
        }
    }

    @Test
    fun untrustedDestinationReceivesNeitherCookieNorBearer() = runTest {
        withScratchDirectory { directory ->
            val account = signedInAccount("fixture-a")
            val repository = directory.seedAccounts(account)
            val host = "api.zhihu.com.example.invalid"
            val engine = MockEngine { respondOk() }

            ZhihuAccountStore(repository, engine).use { store ->
                store.client.get("https://$host/fixture") {
                    header(HttpHeaders.Cookie, "z_c0=${account.session.cookies.getValue("z_c0")}")
                    header(HttpHeaders.Authorization, "Bearer ${account.session.mobileAccessToken}")
                }

                val sent = engine.requestHistory.single()
                assertEquals(host, sent.url.host)
                assertNull(sent.headers[HttpHeaders.Cookie])
                assertNull(sent.headers[HttpHeaders.Authorization])
            }
        }
    }

    @Test
    fun imageDeliveryNeverBorrowsCredentialsEvenOnAccountHosts() = runBlocking {
        withScratchDirectory { directory ->
            val repository = directory.seedAccounts(signedInAccount("fixture-a"))
            val engine = MockEngine { request ->
                if (request.url.host == "api.zhihu.com") {
                    respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://www.zhihu.com/fixture.gif"))
                } else {
                    respond(Base64.decode("R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw=="))
                }
            }

            ZhihuAccountStore(repository, engine).use { store ->
                downloadImageForDelivery(store.client.httpClient(), "https://api.zhihu.com/fixture")

                assertEquals(listOf("api.zhihu.com", "www.zhihu.com"), engine.requestHistory.map { it.url.host })
                for (sent in engine.requestHistory) {
                    assertNull(sent.headers[HttpHeaders.Cookie])
                    assertNull(sent.headers[HttpHeaders.Authorization])
                }
            }
        }
    }

    @Test
    fun diagnosticsDoNotExposeCredentialsInStorageOrFeedback() = runTest {
        withScratchDirectory { directory ->
            val file = directory.resolve("diagnostics.json")
            val credential = "synthetic-diagnostic-credential"
            val record = HttpFailureRecord(
                id = "fixture-failure",
                timestampMillis = 0L,
                method = "GET",
                url = "https://api.zhihu.com/fixture?ticket=$credential",
                status = 403,
                headers = mapOf(
                    HttpHeaders.Cookie to listOf("z_c0=$credential"),
                    HttpHeaders.Authorization to listOf("Bearer $credential"),
                ),
                loggedIn = true,
                authenticatedRequest = true,
                kind = HttpFailureKind.FORBIDDEN,
                errorMessage = "Fixture server echoed $credential",
            )

            Http403Log(Path(file.path)).record(record)

            val saved = file.readText()
            val feedback = record.feedbackText()
            assertContains(saved, record.id)
            assertContains(feedback, "/fixture")
            assertFalse(credential in saved, "A credential was written to the diagnostics file")
            assertFalse(credential in feedback, "A credential was included in feedback")
        }
    }

    private fun signedInAccount(id: String) = ZhihuSavedAccount(
        id = id,
        session = ZhihuAccountSession(
            login = true,
            username = id,
            cookies = mapOf("z_c0" to "fixture-cookie-$id"),
            profile = ZhihuAccountProfileSnapshot(id = id),
            mobileAccessToken = "fixture-access-$id",
            mobileRefreshToken = "fixture-refresh-$id",
        ),
    )

    private fun File.seedAccounts(first: ZhihuSavedAccount, vararg others: ZhihuSavedAccount) =
        ZhihuAccountRepository(Path(resolve("accounts.json").path)).apply {
            saveAccounts(ZhihuAccounts(first.id, listOf(first, *others)))
        }

    private inline fun withScratchDirectory(test: (File) -> Unit) {
        val directory = Files.createTempDirectory("account-request-safety-").toFile()
        try {
            test(directory)
        } finally {
            directory.deleteRecursively()
        }
    }
}
