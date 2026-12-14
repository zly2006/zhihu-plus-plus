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

package com.github.zly2006.zhihu.markdown

import com.fleeksoft.ksoup.nodes.Element
import com.github.zly2006.zhihu.util.extractImageUrl
import com.hrm.markdown.parser.ast.InlineMath
import com.hrm.markdown.parser.ast.MathBlock
import io.ktor.http.URLDecodeException
import io.ktor.http.Url
import com.hrm.markdown.parser.ast.Node as MarkdownNode

private const val ZHIHU_EQUATION_URL_PREFIX = "https://www.zhihu.com/equation?tex="

internal fun extractEquationTex(imgElement: Element): String? {
    val url = extractImageUrl { attribute ->
        // 先筛公式地址，普通图片的 data-original-token 不能遮住它。
        imgElement.attr(attribute).takeIf { it.startsWith(ZHIHU_EQUATION_URL_PREFIX) }.orEmpty()
    } ?: return null
    return try {
        Url(url).parameters["tex"]?.takeIf { it.isNotBlank() }
    } catch (_: URLDecodeException) {
        // 损坏的公式地址继续走普通图片路径，不中断正文转换。
        null
    }
}

/** 超长公式超出原图 URL 与行内阅读预算，须作为可滚动的块级公式。 */
private const val OVERLONG_FORMULA_SOURCE_LIMIT = 4096

internal fun Element.extractEquationNode(): MarkdownNode? = extractEquationTex(this)?.let { formula ->
    if (
        formula.length > OVERLONG_FORMULA_SOURCE_LIMIT ||
        attr("eeimg") == "2" ||
        formula.zhihuEquationSemantics().isDisplay
    ) {
        MathBlock(formula)
    } else {
        InlineMath(formula)
    }
}

internal data class ZhihuEquationSemantics(
    val isDisplay: Boolean,
    val hasEquationTag: Boolean,
)

/** 知乎 MathJax 将顶层行分隔、tag 命令和 align 环境视为块级公式；矩阵内部换行仍为行内，原 TeX 不改写。 */
internal fun String.zhihuEquationSemantics(): ZhihuEquationSemantics {
    var index = 0
    var groupDepth = 0
    var isDisplay = false
    var hasEquationTag = false
    val environments = mutableListOf<String>()

    fun skipIgnorable(start: Int): Int {
        var cursor = start
        while (cursor < length) {
            when {
                this[cursor].isWhitespace() -> {
                    cursor++
                }

                this[cursor] == '%' -> {
                    cursor++
                    while (cursor < length && this[cursor] != '\n' && this[cursor] != '\r') cursor++
                }

                else -> {
                    return cursor
                }
            }
        }
        return cursor
    }

    fun readEnvironmentName(start: Int): Pair<String, Int>? {
        var cursor = skipIgnorable(start)
        if (cursor >= length || this[cursor] != '{') return null
        val nameStart = ++cursor
        while (cursor < length && this[cursor] != '}') {
            if (this[cursor] == '{') return null
            cursor++
        }
        if (cursor >= length || cursor == nameStart) return null
        return substring(nameStart, cursor) to cursor + 1
    }

    while (index < length) {
        when (this[index]) {
            '%' -> {
                index = skipIgnorable(index)
            }

            '{' -> {
                groupDepth++
                index++
            }

            '}' -> {
                if (groupDepth > 0) groupDepth--
                index++
            }

            '\\' -> {
                if (index + 1 < length && this[index + 1] == '\\') {
                    val afterSeparator = index + 2
                    if (groupDepth == 0 && environments.isEmpty()) {
                        isDisplay = true
                    }
                    index = afterSeparator
                    continue
                }

                var commandEnd = index + 1
                if (commandEnd < length && this[commandEnd].isLetter()) {
                    while (commandEnd < length && this[commandEnd].isLetter()) commandEnd++
                } else if (commandEnd < length) {
                    commandEnd++
                }
                val command = substring(index + 1, commandEnd)
                if (command == "tag") {
                    isDisplay = true
                    hasEquationTag = true
                }
                if (command == "begin" || command == "end") {
                    readEnvironmentName(commandEnd)?.let { (environment, afterEnvironment) ->
                        if (
                            command == "begin" &&
                            groupDepth == 0 &&
                            environments.isEmpty() &&
                            (environment == "align" || environment == "align*")
                        ) {
                            isDisplay = true
                        }
                        if (command == "begin") {
                            environments.add(environment)
                        } else if (environments.lastOrNull() == environment) {
                            environments.removeAt(environments.lastIndex)
                        }
                        index = afterEnvironment
                        continue
                    }
                }
                index = commandEnd
            }

            else -> {
                index++
            }
        }
    }
    return ZhihuEquationSemantics(isDisplay, hasEquationTag)
}
