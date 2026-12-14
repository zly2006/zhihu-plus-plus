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

package com.github.zly2006.zhihu.editor

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.safety.Cleaner
import com.fleeksoft.ksoup.safety.Safelist
import com.hrm.markdown.parser.MarkdownParser
import com.hrm.markdown.parser.ast.BlockQuote
import com.hrm.markdown.parser.ast.ContainerNode
import com.hrm.markdown.parser.ast.Document
import com.hrm.markdown.parser.ast.Emphasis
import com.hrm.markdown.parser.ast.EscapedChar
import com.hrm.markdown.parser.ast.FencedCodeBlock
import com.hrm.markdown.parser.ast.Figure
import com.hrm.markdown.parser.ast.HardLineBreak
import com.hrm.markdown.parser.ast.Heading
import com.hrm.markdown.parser.ast.Highlight
import com.hrm.markdown.parser.ast.HtmlBlock
import com.hrm.markdown.parser.ast.HtmlEntity
import com.hrm.markdown.parser.ast.Image
import com.hrm.markdown.parser.ast.InlineCode
import com.hrm.markdown.parser.ast.InlineHtml
import com.hrm.markdown.parser.ast.InlineMath
import com.hrm.markdown.parser.ast.KeyboardInput
import com.hrm.markdown.parser.ast.Link
import com.hrm.markdown.parser.ast.ListBlock
import com.hrm.markdown.parser.ast.ListItem
import com.hrm.markdown.parser.ast.MathBlock
import com.hrm.markdown.parser.ast.Paragraph
import com.hrm.markdown.parser.ast.Strikethrough
import com.hrm.markdown.parser.ast.StrongEmphasis
import com.hrm.markdown.parser.ast.Subscript
import com.hrm.markdown.parser.ast.Superscript
import com.hrm.markdown.parser.ast.Table
import com.hrm.markdown.parser.ast.TableBody
import com.hrm.markdown.parser.ast.TableCell
import com.hrm.markdown.parser.ast.TableHead
import com.hrm.markdown.parser.ast.TableRow
import com.hrm.markdown.parser.ast.Text
import com.hrm.markdown.parser.ast.ThematicBreak
import io.ktor.http.encodeURLParameter
import com.fleeksoft.ksoup.nodes.Document as HtmlDocument
import com.hrm.markdown.parser.ast.Node as MarkdownNode

private fun escapeHtmlAttribute(value: String): String =
    value
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

private fun escapeHtmlText(value: String): String =
    value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

private data class ZhimgImageMeta(
    val rawWidth: Int?,
    val rawHeight: Int?,
    val watermark: String?,
    val watermarkSrc: String?,
)

private fun parseZhimgImageMeta(title: String): ZhimgImageMeta? {
    val trimmed = title.trim()
    if (!trimmed.startsWith("zhimg:")) return null
    val payload = trimmed.removePrefix("zhimg:").trim()
    if (payload.isBlank()) return null

    var rawWidth: Int? = null
    var rawHeight: Int? = null
    var watermark: String? = null
    var watermarkSrc: String? = null

    for (segment in payload.split(';')) {
        val part = segment.trim()
        if (part.isEmpty()) continue
        val key = part.substringBefore('=').trim()
        val value = part.substringAfter('=', "").trim()
        if (value.isEmpty()) continue
        when (key) {
            "w" -> {
                rawWidth = value.toIntOrNull()
            }

            "h" -> {
                rawHeight = value.toIntOrNull()
            }

            "wm" -> {
                watermark =
                    when (value) {
                        "1" -> "original"
                        "0" -> "none"
                        else -> value
                    }
            }

            "wmsrc" -> {
                watermarkSrc = value
            }
        }
    }

    return ZhimgImageMeta(
        rawWidth = rawWidth,
        rawHeight = rawHeight,
        watermark = watermark,
        watermarkSrc = watermarkSrc,
    )
}

private class PinCompilation(
    markdown: String,
    document: Document,
) {
    val links = pinTopicLinks(markdown, document)
    val topics = mutableListOf<PinContentTopicItem>()

    /** 只让 AST 生成的 a 在原始 HTML 清洗时保留话题属性；HTML 属性名不会进行实体解码。 */
    val originAttribute = if (links.isNotEmpty() && '<' in markdown) {
        generateSequence("data-pin-origin") { "$it-x" }.first { !markdown.contains(it, ignoreCase = true) }
    } else {
        null
    }
}

private class ZhihuHtmlWriter(
    private val headingTopLevel: Int?,
    private val headingSecondLevel: Int?,
    private val pin: PinCompilation? = null,
) {
    private val out = StringBuilder()
    private var hasRawHtml = false

    fun write(document: Document): String {
        renderChildrenAsBlocks(document)
        if (!hasRawHtml && pin?.originAttribute == null) return out.toString()
        val safelist = Safelist
            .relaxed()
            .addTags("u", "s", "span", "sub", "sup", "kbd", "figure", "figcaption")
            .addAttributes(":all", "class")
            .addAttributes("img", "data-rawwidth", "data-rawheight", "data-watermark", "data-watermark-src", "data-original", "data-original-src", "data-caption", "eeimg")
            .addAttributes("pre", "lang", "data-language")
            .addAttributes("code", "data-language")
            .addAttributes("ol", "start")
            .addAttributes("li", "value", "data-list")
            .addAttributes("table", "data-draft-node", "data-draft-type", "data-size")
            .preserveRelativeLinks(true)
        val settings = HtmlDocument.OutputSettings().prettyPrint(false)
        val base = "https://www.zhihu.com"
        if (pin == null) return Ksoup.clean(out.toString(), safelist, base, settings)
        val origin = pin.originAttribute
        if (origin != null) safelist.addAttributes("a", origin)
        val clean = Cleaner(safelist).clean(Ksoup.parseBodyFragment(out.toString(), base)).apply { outputSettings(settings) }
        val emitted = pin.topics.toList()
        pin.topics.clear()
        for (a in clean.select("a")) {
            val topic = origin?.let { a.attr(it).toIntOrNull() }?.let(emitted::getOrNull)
            if (origin != null) a.removeAttr(origin)
            if (topic == null) {
                a.removeClass("hash_tag")
            } else {
                a.attr("data-topic-name", "#${topic.topicName}#").attr("data-topic-id", topic.topicId)
                pin.topics += topic
            }
        }
        return clean.body().html()
    }

    private fun renderChildrenAsBlocks(container: ContainerNode) {
        for (child in container.children) {
            renderBlock(child)
        }
    }

    private fun renderBlock(node: MarkdownNode) {
        when (node) {
            is Paragraph -> {
                out.append("<p>")
                renderChildrenAsInlines(node)
                out.append("</p>")
            }

            is HtmlBlock -> {
                hasRawHtml = true
                out.append(node.literal)
            }

            is Heading -> {
                renderHeading(node)
            }

            is BlockQuote -> {
                out.append("<blockquote>")
                renderChildrenAsBlocks(node)
                out.append("</blockquote>")
            }

            is FencedCodeBlock -> {
                /** 知乎编辑器从 pre.lang 读取代码语言。 */
                val lang = node.language.takeIf { it.isNotBlank() } ?: node.info.takeIf { it.isNotBlank() }
                if (lang != null) {
                    out.append("<pre lang=\"").append(escapeHtmlAttribute(lang)).append("\">")
                } else {
                    out.append("<pre>")
                }
                out.append(escapeHtmlText(node.literal))
                out.append("</pre>")
            }

            is ListBlock -> {
                if (node.ordered) {
                    if (node.startNumber != 1) {
                        out.append("<ol start=\"").append(node.startNumber).append("\">")
                    } else {
                        out.append("<ol>")
                    }
                } else {
                    out.append("<ul>")
                }
                for (child in node.children) {
                    if (child is ListItem) renderListItem(child) else renderBlock(child)
                }
                out.append(if (node.ordered) "</ol>" else "</ul>")
            }

            is ThematicBreak -> {
                out.append("<hr>")
            }

            is MathBlock -> {
                /** eeimg=2 表示块级公式，eeimg=1 表示行内公式。 */
                val tex = node.literal.trim()
                val alt = escapeHtmlAttribute(tex.replace(Regex("[\n\r]+"), " "))
                val encoded = tex.encodeURLParameter(spaceToPlus = false)
                out.append("<p>")
                out
                    .append("<img eeimg=\"2\" src=\"//www.zhihu.com/equation?tex=")
                    .append(encoded)
                    .append("\" alt=\"")
                    .append(alt)
                    .append("\" />")
                out.append("</p>")
            }

            is Figure -> {
                out.append("<img src=\"").append(escapeHtmlAttribute(node.imageUrl)).append("\"")
                node.imageWidth?.let { out.append(" width=\"").append(it).append("\"") }
                node.imageHeight?.let { out.append(" height=\"").append(it).append("\"") }
                val meta = node.caption.takeIf { it.isNotBlank() }?.let(::parseZhimgImageMeta)
                if (meta != null) {
                    meta.rawWidth?.let { out.append(" data-rawwidth=\"").append(it).append("\"") }
                    meta.rawHeight?.let { out.append(" data-rawheight=\"").append(it).append("\"") }
                    meta.watermark?.let { out.append(" data-watermark=\"").append(escapeHtmlAttribute(it)).append("\"") }
                    meta.watermarkSrc?.let { out.append(" data-watermark-src=\"").append(escapeHtmlAttribute(it)).append("\"") }
                } else {
                    val caption = node.caption.takeIf { it.isNotBlank() }
                    if (caption != null) {
                        val escapedCaption = escapeHtmlAttribute(caption)
                        out.append(" data-caption=\"").append(escapedCaption).append("\"")
                    }
                }
                out.append(">")
            }

            is Table -> {
                renderTable(node)
            }

            is ContainerNode -> {
                renderChildrenAsBlocks(node)
            }

            else -> {}
        }
    }

    private fun renderHeading(heading: Heading) {
        val level = heading.level
        when {
            headingTopLevel != null && level == headingTopLevel -> {
                out.append("<h2>")
                renderChildrenAsInlines(heading)
                out.append("</h2>")
            }

            headingSecondLevel != null && level == headingSecondLevel -> {
                out.append("<h3>")
                renderChildrenAsInlines(heading)
                out.append("</h3>")
            }

            else -> {
                out.append("<p><strong>")
                renderChildrenAsInlines(heading)
                out.append("</strong></p>")
            }
        }
    }

    private fun renderListItem(item: ListItem) {
        out.append("<li>")
        val child = item.children.singleOrNull()
        if (child is Paragraph) {
            renderChildrenAsInlines(child)
        } else {
            renderChildrenAsBlocks(item)
        }
        out.append("</li>")
    }

    private fun renderTable(table: Table) {
        // 知乎编辑器要求 draft 属性，表头和普通行共用 tbody。
        out.append("<table data-draft-node=\"block\" data-draft-type=\"table\" data-size=\"normal\">")
        out.append("<tbody>")
        val head = table.children.filterIsInstance<TableHead>().singleOrNull()
        val body = table.children.filterIsInstance<TableBody>().singleOrNull()
        head
            ?.children
            ?.filterIsInstance<TableRow>()
            ?.forEach { renderTableRow(it, forceHeader = true) }
        body
            ?.children
            ?.filterIsInstance<TableRow>()
            ?.forEach { renderTableRow(it, forceHeader = false) }
        if (head == null && body == null) {
            table.children.filterIsInstance<TableRow>().forEach { renderTableRow(it, forceHeader = false) }
        }
        out.append("</tbody>")
        out.append("</table>")
    }

    private fun renderTableRow(row: TableRow, forceHeader: Boolean) {
        out.append("<tr>")
        for (cell in row.children.filterIsInstance<TableCell>()) {
            val tag = if (forceHeader || cell.isHeader) "th" else "td"
            out.append("<").append(tag).append(">")
            renderChildrenAsInlines(cell)
            out.append("</").append(tag).append(">")
        }
        out.append("</tr>")
    }

    private fun renderChildrenAsInlines(container: ContainerNode) {
        for (child in container.children) {
            renderInline(child)
        }
    }

    private fun renderInline(node: MarkdownNode) {
        when (node) {
            is Text -> {
                out.append(escapeHtmlText(node.literal))
            }

            is EscapedChar -> {
                if (pin != null) out.append(escapeHtmlText(node.literal))
            }

            is HtmlEntity -> {
                if (pin != null && node.literal == PIN_TOPIC_SEPARATOR) out.append(' ')
            }

            is InlineHtml -> {
                hasRawHtml = true
                out.append(node.literal)
            }

            is StrongEmphasis -> {
                wrapTag("b") { renderChildrenAsInlines(node) }
            }

            is Emphasis -> {
                wrapTag("i") { renderChildrenAsInlines(node) }
            }

            is Strikethrough -> {
                wrapTag("del") { renderChildrenAsInlines(node) }
            }

            is Highlight -> {
                wrapTag("mark") { renderChildrenAsInlines(node) }
            }

            is Subscript -> {
                wrapTag("sub") { renderChildrenAsInlines(node) }
            }

            is Superscript -> {
                wrapTag("sup") { renderChildrenAsInlines(node) }
            }

            is InlineCode -> {
                wrapTag("code") { out.append(escapeHtmlText(node.literal)) }
            }

            is KeyboardInput -> {
                wrapTag("kbd") { out.append(escapeHtmlText(node.literal)) }
            }

            is HardLineBreak -> {
                out.append("<br>")
            }

            is Link -> {
                val topic = pin?.links?.get(node)?.topic
                if (pin != null && topic != null) {
                    val label = "#${topic.topicName}#"
                    out
                        .append("<a class=\"hash_tag\" data-topic-name=\"")
                        .append(escapeHtmlAttribute(label))
                        .append("\" data-topic-id=\"")
                        .append(topic.topicId)
                        .append('"')
                    pin.originAttribute?.let {
                        out
                            .append(' ')
                            .append(it)
                            .append("=\"")
                            .append(pin.topics.size)
                            .append('"')
                    }
                    out.append('>').append(escapeHtmlText(label)).append("</a>")
                    pin.topics += topic
                    return
                }
                val href = escapeHtmlAttribute(node.destination)
                out.append("<a href=\"").append(href).append("\">")
                if (node.children.isEmpty()) {
                    out.append(escapeHtmlText(node.destination))
                } else {
                    renderChildrenAsInlines(node)
                }
                out.append("</a>")
            }

            is Image -> {
                out.append("<img src=\"").append(escapeHtmlAttribute(node.destination)).append("\"")
                val alt = node.children
                    .filterIsInstance<Text>()
                    .joinToString(separator = "") { it.literal }
                    .ifBlank { null }
                if (alt != null) out.append(" alt=\"").append(escapeHtmlAttribute(alt)).append("\"")
                node.title
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::parseZhimgImageMeta)
                    ?.let { meta ->
                        meta.rawWidth?.let { out.append(" data-rawwidth=\"").append(it).append("\"") }
                        meta.rawHeight?.let { out.append(" data-rawheight=\"").append(it).append("\"") }
                        meta.watermark?.let { out.append(" data-watermark=\"").append(escapeHtmlAttribute(it)).append("\"") }
                        meta.watermarkSrc?.let { out.append(" data-watermark-src=\"").append(escapeHtmlAttribute(it)).append("\"") }
                    }
                node.imageWidth?.let { out.append(" width=\"").append(it).append("\"") }
                node.imageHeight?.let { out.append(" height=\"").append(it).append("\"") }
                out.append(" />")
            }

            is InlineMath -> {
                val tex = node.literal.trim()
                val alt = escapeHtmlAttribute(tex.replace(Regex("[\n\r]+"), " "))
                val encoded = tex.encodeURLParameter(spaceToPlus = false)
                out
                    .append("<img eeimg=\"1\" src=\"//www.zhihu.com/equation?tex=")
                    .append(encoded)
                    .append("\" alt=\"")
                    .append(alt)
                    .append("\" />")
            }

            is ContainerNode -> {
                renderChildrenAsInlines(node)
            }

            else -> {}
        }
    }

    private inline fun wrapTag(tag: String, block: () -> Unit) {
        out.append("<").append(tag).append(">")
        block()
        out.append("</").append(tag).append(">")
    }
}

private fun collectHeadingLevels(document: Document): List<Int> {
    val set = LinkedHashSet<Int>()
    val stack = ArrayDeque<MarkdownNode>()
    stack.add(document)
    while (stack.isNotEmpty()) {
        val node = stack.removeLast()
        if (node is Heading) set.add(node.level)
        if (node is ContainerNode) {
            for (i in node.children.size - 1 downTo 0) stack.add(node.children[i])
        }
    }
    return set.sorted()
}

/** 返回知乎草稿与发布接口可接受的 HTML 内容片段。 */
fun compileMdToZhihuHtml(markdown: String): String = MarkdownParser().parse(markdown).toZhihuHtml()

private fun Document.toZhihuHtml(pin: PinCompilation? = null): String {
    val levels = collectHeadingLevels(this)
    return ZhihuHtmlWriter(levels.firstOrNull(), levels.getOrNull(1), pin).write(this).trimEnd()
}

data class CompiledPinMarkdown(
    val html: String,
    val topics: List<PinContentTopicItem>,
)

fun compilePinMarkdown(markdown: String): CompiledPinMarkdown {
    val document = MarkdownParser().parse(markdown)
    val pin = PinCompilation(markdown, document)
    val html = document.toZhihuHtml(pin)
    return CompiledPinMarkdown(html, pin.topics.distinctBy(PinContentTopicItem::topicId))
}
