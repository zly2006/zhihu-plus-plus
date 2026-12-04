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

private val PLAIN_URL_REGEX =
    Regex("""https?://[A-Za-z0-9\-._~:/?#\[\]@!$&'()*+,;=%]+""")

private val TRAILING_URL_PUNCTUATION = charArrayOf(
    '。',
    '，',
    '、',
    '；',
    '：',
    '！',
    '？',
    ')',
    '）',
    ']',
    '】',
    ',',
    '.',
    ';',
    ':',
    '!',
    '?',
)

/** 原文中的裸链接及包含尾随标点的匹配范围，供富文本与输入替换共同使用。 */
data class PlainUrlMatch(
    val url: String,
    val range: IntRange,
)

/** 裸链接末尾的标点不是 URL，须保留在原文但不参与跳转。 */
fun findPlainUrls(text: String): List<PlainUrlMatch> =
    PLAIN_URL_REGEX
        .findAll(text)
        .mapNotNull { match ->
            val url = match.value.trimEnd(*TRAILING_URL_PUNCTUATION)
            url.takeIf(String::isNotEmpty)?.let { PlainUrlMatch(it, match.range) }
        }.toList()
