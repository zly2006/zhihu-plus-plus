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

import com.github.zly2006.zhihu.account.InvalidRefreshTokenException
import com.github.zly2006.zhihu.account.ZhihuIdentityApiException
import com.github.zly2006.zhihu.account.ZhihuLoginRequiredException
import com.github.zly2006.zhihu.data.HttpFailureKind
import com.github.zly2006.zhihu.data.HttpFailureRecord
import com.github.zly2006.zhihu.data.classifyHttpFailure
import com.github.zly2006.zhihu.data.forbiddenDisplayMessage
import com.github.zly2006.zhihu.data.redactDiagnosticText
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.HttpStatusException
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.ContentConvertException
import kotlinx.serialization.SerializationException

fun zhihuFetchFailureMessage(error: Exception): String = zhihuFetchFailureText(error)()

internal class PageFormatException(
    val displayMessage: () -> String,
) : SerializationException() {
    override val message: String get() = displayMessage()
}

/** 保留随语言切换更新的显示文案，不把请求或响应正文留在页面状态里。 */
fun zhihuFetchFailureText(error: Exception): () -> String = when (error) {
    is PageFormatException -> {
        error.displayMessage
    }

    is DisplayFailure -> {
        error.displayMessage
    }

    is InvalidRefreshTokenException, is ZhihuIdentityApiException -> {
        ({ redactDiagnosticText(error.message.orEmpty()) })
    }

    is ZhihuLoginRequiredException -> {
        DomainStrings::loginRequired
    }

    is HttpStatusException -> {
        val status = error.status
        val failure = classifyHttpFailure(
            HttpFailureRecord(
                id = "display",
                timestampMillis = 0,
                method = error.requestMethod?.value ?: "GET",
                url = error.requestUrl.toString(),
                status = error.status.value,
                headers = emptyMap(),
                loggedIn = null,
                authenticatedRequest = false,
                kind = HttpFailureKind.FORBIDDEN,
            ),
            null,
            error.bodyText,
        )
        val kind = failure.kind
        val reason = failure.forbiddenDisplayMessage() ?: status.description
        val render = {
            when {
                status == HttpStatusCode.NotFound -> DomainStrings.httpNotFound
                kind == HttpFailureKind.SESSION_EXPIRED -> DomainStrings.sessionExpiredHttp(status.value)
                kind == HttpFailureKind.HUMAN_VERIFICATION -> DomainStrings.verificationHttp(status.value)
                kind == HttpFailureKind.LOGIN_REQUIRED -> DomainStrings.loginRequiredHttp(status.value)
                else -> DomainStrings.httpFailed(status.value, reason)
            }
        }
        render
    }

    // Ktor 的默认异常消息包含 URL、响应原文或解析失败处的内容。
    is ResponseException -> {
        val status = error.response.status
        ({ DomainStrings.httpFailed(status.value, status.description) })
    }

    is SerializationException, is ContentConvertException, is NoTransformationFoundException -> {
        DomainStrings::invalidResponse
    }

    else -> {
        error.message
            ?.takeIf(String::isNotBlank)
            ?.let(::redactDiagnosticText)
            ?.let { detail -> { detail } } ?: DomainStrings::networkFailed
    }
}
