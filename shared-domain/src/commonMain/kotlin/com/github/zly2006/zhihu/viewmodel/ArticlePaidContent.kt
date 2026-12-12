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

import com.fleeksoft.ksoup.Ksoup

internal data class AnswerBody(
    val html: String,
    val anchor: String?,
)

/** 原始正文只解析一次，续接锚点和段评使用同一份去提示后的内容。已处理的正文不再删除末段。 */
internal fun prepareAnswerBody(
    html: String,
    needsAnchor: Boolean,
    stripPrompt: Boolean = true,
): AnswerBody {
    val body = Ksoup.parseBodyFragment(html).body()
    val last = body.children().lastOrNull() ?: return AnswerBody(html, null)
    val text = last.text()
    val removePrompt = stripPrompt && text.contains("App", ignoreCase = true) && text.contains("查看")
    if (removePrompt) last.remove()
    val anchor = when {
        !needsAnchor -> null
        !removePrompt && text.isNotBlank() -> text.trim()
        else -> body.children().asReversed().firstNotNullOfOrNull { it.text().trim().ifBlank { null } }
    }
    return AnswerBody(if (removePrompt) body.html() else html, anchor)
}

/**
 * 全文里锚点段落之后的内容，锚点文字多次出现时取最后一次。
 * 没有 `.RichText` 容器、找不到锚点、锚点已是最后一段时返回 null。
 */
internal fun paidContentAfterAnchor(html: String, anchor: String): String? {
    val richText = Ksoup.parse(html).selectFirst(".RichText") ?: return null
    val nodes = richText.children()
    val anchorIndex = nodes.indexOfLast { it.text().trim() == anchor }
    if (anchorIndex < 0 || anchorIndex == nodes.lastIndex) return null
    return buildString {
        for (index in anchorIndex + 1..nodes.lastIndex) append(nodes[index].outerHtml())
    }.ifBlank { null }
}
