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

import com.hrm.markdown.parser.ast.BlockQuote
import com.hrm.markdown.parser.ast.ContainerNode
import com.hrm.markdown.parser.ast.Document
import com.hrm.markdown.parser.ast.Emphasis
import com.hrm.markdown.parser.ast.FencedCodeBlock
import com.hrm.markdown.parser.ast.Figure
import com.hrm.markdown.parser.ast.FootnoteDefinition
import com.hrm.markdown.parser.ast.FootnoteReference
import com.hrm.markdown.parser.ast.HardLineBreak
import com.hrm.markdown.parser.ast.Heading
import com.hrm.markdown.parser.ast.Highlight
import com.hrm.markdown.parser.ast.Image
import com.hrm.markdown.parser.ast.InlineCode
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
import com.hrm.markdown.parser.ast.Node as MarkdownNode

fun zhihuHtmlToMarkdown(html: String): String = htmlToMdAst(html).toMarkdown().trim()

fun Document.toMarkdown(): String {
    val out = StringBuilder()
    for (child in children) {
        child.appendMarkdownBlock(out, orderedIndex = null)
    }
    return out.toString().trimEnd()
}

private fun MarkdownNode.appendMarkdownBlock(
    out: StringBuilder,
    orderedIndex: Int?,
) {
    when (this) {
        is Heading -> {
            val level = level.coerceIn(1, 6)
            out.append("#".repeat(level)).append(" ")
            appendMarkdownInline(out)
            out.append("\n\n")
        }

        is Paragraph -> {
            appendMarkdownInline(out)
            out.append("\n\n")
        }

        is BlockQuote -> {
            val content = buildString {
                for (child in children) {
                    child.appendMarkdownBlock(this, orderedIndex = null)
                }
            }.trimEnd()
            val lines = content.lines()
            for (line in lines) {
                if (line.isBlank()) {
                    out.append(">\n")
                } else {
                    out.append("> ").append(line).append("\n")
                }
            }
            out.append("\n")
        }

        is FencedCodeBlock -> {
            val lang = language.takeIf { it.isNotBlank() }
            out.append("```")
            if (lang != null) out.append(lang)
            out.append("\n")
            out.append(literal.trimEnd())
            out.append("\n```\n\n")
        }

        is ListBlock -> {
            for ((i, item) in children.filterIsInstance<ListItem>().withIndex()) {
                val prefix =
                    if (ordered) {
                        "${startNumber + i}. "
                    } else {
                        "- "
                    }
                val itemContent = buildString {
                    item.appendMarkdownListItem(this)
                }.trimEnd()
                val lines = itemContent.lines()
                if (lines.isEmpty() || lines.all { it.isBlank() }) {
                    out.append(prefix.trimEnd()).append("\n")
                    continue
                }
                out.append(prefix).append(lines.first()).append("\n")
                for (line in lines.drop(1)) {
                    if (line.isBlank()) {
                        out.append("\n")
                    } else {
                        out.append("  ").append(line).append("\n")
                    }
                }
            }
            out.append("\n")
        }

        is ThematicBreak -> {
            out.append("---\n\n")
        }

        is MathBlock -> {
            val tex = literal.trim()
            out.append("$$").append(tex).append("$$\n\n")
        }

        is Figure -> {
            val alt = caption.takeIf { it.isNotBlank() }.orEmpty()
            out
                .append("![")
                .append(alt)
                .append("](")
                .append(imageUrl)
                .append(")\n\n")
        }

        is Table -> {
            appendMarkdownTable(out)
            out.append("\n")
        }

        is FootnoteDefinition -> {
            out.append("[^").append(index).append("]: ")
            val content =
                buildString {
                    this@appendMarkdownBlock.appendMarkdownInline(this)
                }.trim()
            out.append(content).append("\n\n")
        }

        else -> {
            if (this is ContainerNode) {
                for (child in children) {
                    child.appendMarkdownBlock(out, orderedIndex = orderedIndex)
                }
            }
        }
    }
}

private fun ListItem.appendMarkdownListItem(out: StringBuilder) {
    val childBlocks = children
    val child = childBlocks.singleOrNull()
    if (child is Paragraph) {
        child.appendMarkdownInline(out)
        return
    }
    for (child in childBlocks) {
        child.appendMarkdownBlock(out, orderedIndex = null)
    }
}

private fun MarkdownNode.appendMarkdownInline(out: StringBuilder) {
    when (this) {
        is Text -> {
            out.append(literal)
        }

        is StrongEmphasis -> {
            out.append("**").also { children.forEach { it.appendMarkdownInline(out) } }.append("**")
        }

        is Emphasis -> {
            out.append("*").also { children.forEach { it.appendMarkdownInline(out) } }.append("*")
        }

        is Strikethrough -> {
            out.append("~~").also { children.forEach { it.appendMarkdownInline(out) } }.append("~~")
        }

        is Highlight -> {
            children.forEach { it.appendMarkdownInline(out) }
        }

        is Subscript -> {
            out.append("<sub>").also { children.forEach { it.appendMarkdownInline(out) } }.append("</sub>")
        }

        is Superscript -> {
            out.append("<sup>").also { children.forEach { it.appendMarkdownInline(out) } }.append("</sup>")
        }

        is InlineCode -> {
            out.append("`").append(literal).append("`")
        }

        is KeyboardInput -> {
            out.append("<kbd>").append(literal).append("</kbd>")
        }

        is HardLineBreak -> {
            out.append("\n")
        }

        is InlineMath -> {
            out.append("$").append(literal.trim()).append("$")
        }

        is FootnoteReference -> {
            out.append("[^").append(index).append("]")
        }

        is Link -> {
            val text = buildString { children.forEach { it.appendMarkdownInline(this) } }.ifBlank { destination }
            out
                .append("[")
                .append(text)
                .append("](")
                .append(destination)
                .append(")")
        }

        is Image -> {
            val alt = children.filterIsInstance<Text>().joinToString(separator = "") { it.literal }.ifBlank { "" }
            out
                .append("![")
                .append(alt)
                .append("](")
                .append(destination)
                .append(")")
        }

        else -> {
            if (this is ContainerNode) children.forEach { it.appendMarkdownInline(out) }
        }
    }
}

private fun Table.appendMarkdownTable(out: StringBuilder) {
    val head = children.filterIsInstance<TableHead>().singleOrNull()
    val body = children.filterIsInstance<TableBody>().singleOrNull()
    val allRows =
        buildList {
            head?.children?.filterIsInstance<TableRow>()?.let(::addAll)
            body?.children?.filterIsInstance<TableRow>()?.let(::addAll)
            if (head == null && body == null) addAll(children.filterIsInstance<TableRow>())
        }
    if (allRows.isEmpty()) return
    val headerRow = allRows.first()
    val headerCells = headerRow.children.filterIsInstance<TableCell>()
    if (headerCells.isEmpty()) return
    out.append("| ")
    headerCells.forEach { cell ->
        out.append(cell.inlineTextForTable()).append(" | ")
    }
    out.append("\n| ")
    headerCells.forEach { _ ->
        out.append("--- | ")
    }
    out.append("\n")
    for (row in allRows.drop(1)) {
        val cells = row.children.filterIsInstance<TableCell>()
        if (cells.isEmpty()) continue
        out.append("| ")
        cells.forEach { cell ->
            out.append(cell.inlineTextForTable()).append(" | ")
        }
        out.append("\n")
    }
}

private fun TableCell.inlineTextForTable(): String =
    buildString { this@inlineTextForTable.appendMarkdownInline(this) }
        .replace(Regex("[\n\r]+"), " ")
        .trim()
