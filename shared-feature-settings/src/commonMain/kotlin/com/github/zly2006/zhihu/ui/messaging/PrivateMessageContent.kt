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

package com.github.zly2006.zhihu.ui.messaging

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.data.MobileNotificationAuthor
import com.github.zly2006.zhihu.data.ZhihuPrivateMessage
import com.github.zly2006.zhihu.i18n.NotificationsStrings
import com.github.zly2006.zhihu.navigation.isWebPageUrl
import io.ktor.http.URLBuilder

internal fun ZhihuPrivateMessage.isFromPeer(peerId: String, peer: MobileNotificationAuthor?): Boolean = sender?.let { sender ->
    (!sender.id.isNullOrBlank() && (sender.id == peerId || sender.id == peer?.id)) ||
        (sender.urlToken.isNotBlank() && (sender.urlToken == peerId || sender.urlToken == peer?.urlToken))
} == true

/** 官方单条与批量入口分别使用 id 和 ids，仅打开表单，不代替用户提交。 */
internal fun privateMessageReportUrl(
    messages: List<ZhihuPrivateMessage>,
    peerId: String,
    peer: MobileNotificationAuthor?,
    selfId: String,
): String? {
    val ids = messages
        .asSequence()
        .filter { message ->
            message.canDelete &&
                message.sender?.id != selfId &&
                message.isFromPeer(peerId, peer) &&
                message.id.none { it == ',' || it.isWhitespace() || it.isISOControl() }
        }.map { it.id }
        .distinct()
        .toList()
    if (ids.isEmpty()) return null
    return URLBuilder("https://www.zhihu.com/report")
        .apply {
            parameters.append(if (ids.size == 1) "id" else "ids", ids.joinToString(","))
            parameters.append("type", "message")
            parameters.append("source", "android")
        }.buildString()
}

internal fun ZhihuPrivateMessage.displayContent(
    linkColor: Color,
    onLinkClick: (String) -> Unit,
): AnnotatedString {
    val source = plugin?.excerpt?.takeIf(String::isNotBlank)
        ?: content.takeIf(String::isNotBlank)
        ?: return AnnotatedString(NotificationsStrings.privateUnsupported)
    val body = Ksoup.parseBodyFragment(source).body()
    if (body.children().all { it.tagName() == "br" }) return AnnotatedString(body.wholeText())
    val text = body.text()

    return buildAnnotatedString {
        var cursor = 0
        var anchorSearchStart = 0
        body.select("a[href]").forEach { anchor ->
            val linkText = anchor.text()
            val start = text.indexOf(linkText, anchorSearchStart).takeIf { it >= 0 }
                ?: return@forEach
            val end = start + linkText.length
            anchorSearchStart = end
            val url = anchor.attr("href").trim().takeIf(::isWebPageUrl) ?: return@forEach
            if (linkText.isEmpty() || start < cursor) return@forEach
            append(text.substring(cursor, start))
            withLink(
                LinkAnnotation.Clickable(
                    tag = url,
                    styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                ) { onLinkClick(url) },
            ) {
                append(text.substring(start, end))
            }
            cursor = end
        }
        append(text.substring(cursor))
    }
}
