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

package com.github.zly2006.zhihu.ui

import com.github.zly2006.zhihu.util.HttpStatusException
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse

class WriteFeedbackSafetyTest {
    @Test
    fun copyableErrorOmitsUploadParametersAndEchoedDrafts() {
        val failure = HttpStatusException(
            status = HttpStatusCode.Forbidden,
            requestUrl = Url("https://api.zhihu.com/images?uploadId=private-upload"),
            bodyText = """{"data":{"content":"private-draft","access_key":"private-key"}}""",
            requestMethod = HttpMethod.Post,
        )

        val message = buildWriteOperationErrorMessage("Upload failed", failure)
        assertContains(message, "403")
        assertContains(message, "POST")
        assertContains(message, "api.zhihu.com/images")
        assertFalse("private-" in message)
    }
}
