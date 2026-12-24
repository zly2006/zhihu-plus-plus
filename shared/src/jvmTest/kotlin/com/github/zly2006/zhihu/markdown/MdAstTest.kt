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

import com.fleeksoft.ksoup.Ksoup
import me.zly2006.markdown.parser.ast.ContainerNode
import me.zly2006.markdown.parser.ast.Emphasis
import me.zly2006.markdown.parser.ast.Figure
import me.zly2006.markdown.parser.ast.FootnoteDefinition
import me.zly2006.markdown.parser.ast.FootnoteReference
import me.zly2006.markdown.parser.ast.InlineMath
import me.zly2006.markdown.parser.ast.Link
import me.zly2006.markdown.parser.ast.ListBlock
import me.zly2006.markdown.parser.ast.ListItem
import me.zly2006.markdown.parser.ast.MathBlock
import me.zly2006.markdown.parser.ast.NativeBlock
import me.zly2006.markdown.parser.ast.Node
import me.zly2006.markdown.parser.ast.Paragraph
import me.zly2006.markdown.parser.ast.SegmentHighlight
import me.zly2006.markdown.parser.ast.StrongEmphasis
import me.zly2006.markdown.parser.ast.Text
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MdAstTest {
    @Test
    fun video_box_anchor_should_convert_to_native_block() {
        val document = htmlToMdAst(
            """
            <a class="video-box" href="https://link.zhihu.com/?target=https%3A//www.zhihu.com/video/2029631316597973958" data-lens-id="2029631316597973958">
              <img src="https://example.com/cover.jpg" />
            </a>
            """.trimIndent(),
        )

        assertEquals(1, document.children.size)
        assertTrue(document.children.single() is NativeBlock)
    }

    @Test
    fun video_box_anchor_should_convert_to_link_when_native_blocks_disabled() {
        val document = htmlToMdAst(
            """
            <a class="video-box" href="https://link.zhihu.com/?target=https%3A//www.zhihu.com/video/2029631316597973958" data-lens-id="2029631316597973958">
              <img src="https://example.com/cover.jpg" />
            </a>
            """.trimIndent(),
            noNativeBlock = true,
        )

        assertFalse(document.allNodes().any { it is NativeBlock })
        assertEquals("[视频](https://www.zhihu.com/video/2029631316597973958)", document.toMarkdown())
    }

    @Test
    fun highlighted_paragraph_should_remain_inline_when_native_blocks_disabled() {
        val document = htmlToMdAst(
            """
            <p data-pid="seg-1"><span class="highlight-wrap other has-comments"
                data-highlight-id="abc"
                data-highlight-like-count="5"
                data-highlight-comment-count="1"
                data-highlight-my-comment-count="0"
                data-highlight-is-like="true"
                data-highlight-is-span="false"
                data-highlight-content-id="42"
                data-highlight-content-type="answer"
                data-highlight-pid="seg-1"
                data-highlight-start-offset="0"
                data-highlight-end-offset="7">第一句需要划线</span>，第二句保持原样。</p>
            """.trimIndent(),
            noNativeBlock = true,
        )

        assertFalse(document.allNodes().any { it is NativeBlock })
        assertEquals(1, document.allNodes().count { it is SegmentHighlight })
        assertEquals("第一句需要划线，第二句保持原样。", document.toMarkdown())
    }

    @Test
    fun highlighted_paragraph_should_use_segment_highlight_inside_paragraph() {
        val document = htmlToMdAst(
            """
            <p data-pid="seg-1"><span class="highlight-wrap other has-comments"
                data-highlight-id="abc"
                data-highlight-like-count="5"
                data-highlight-comment-count="1"
                data-highlight-my-comment-count="0"
                data-highlight-is-like="true"
                data-highlight-is-span="false"
                data-highlight-display-text="第一句需要划线&#10;&#10;跨段续句"
                data-highlight-content-id="42"
                data-highlight-content-type="answer"
                data-highlight-pid="seg-1"
                data-highlight-start-offset="0"
                data-highlight-end-offset="7">第一句需要划线</span>，第二句保持原样。</p>
            """.trimIndent(),
        )

        val paragraph = document.children.single() as Paragraph
        val highlight = paragraph.children.first() as SegmentHighlight
        assertEquals("第一句需要划线", highlight.text)
        assertEquals("abc", highlight.attributes["data-highlight-id"])
        assertEquals("第一句需要划线\n\n跨段续句", highlight.attributes["data-highlight-display-text"])
        assertEquals("第一句需要划线，第二句保持原样。", document.toMarkdown())
    }

    @Test
    fun segment_highlight_should_preserve_supported_inline_format() {
        val document = htmlToMdAst(
            """
            <p data-pid="seg-1"><span class="highlight-wrap"
                data-highlight-id="abc"><strong>加粗</strong><em>斜体</em></span>保持原样。</p>
            """.trimIndent(),
        )

        val highlight = document.allNodes().filterIsInstance<SegmentHighlight>().single()
        assertTrue(highlight.children[0] is StrongEmphasis)
        assertTrue(highlight.children[1] is Emphasis)
        assertEquals("**加粗***斜体*保持原样。", document.toMarkdown())
    }

    @Test
    fun segment_highlight_should_yield_to_unsupported_inline_format() {
        val document = htmlToMdAst(
            """
            <p><span class="highlight-wrap" data-highlight-id="abc">划线文字</span><a href="https://example.com">原链接</a></p>
            """.trimIndent(),
        )

        assertFalse(document.allNodes().any { it is SegmentHighlight })
        assertEquals(1, document.allNodes().count { it is Link })
        assertEquals("划线文字[原链接](https://example.com)", document.toMarkdown())
    }

    @Test
    fun inline_equation_in_list_item_should_stay_in_single_paragraph() {
        val document = htmlToMdAst(
            """
            <ul>
              <li>直角边是静止能量 <img eeimg="1" src="https://www.zhihu.com/equation?tex=m_0+c%5E2" alt="m_0 c^2"/>。</li>
            </ul>
            """.trimIndent(),
        )
        val nodes = document.allNodes()

        assertEquals(1, nodes.count { it is Paragraph })
        assertEquals(1, nodes.count { it is InlineMath && it.literal == "m_0 c^2" })
        assertFalse(nodes.any { it is Figure && it.imageUrl.contains("/equation?tex=") })
    }

    @Test
    fun paragraph_with_only_inline_equation_with_space_should_stay_inline() {
        val document = htmlToMdAst(
            """
            <p>  <img eeimg="1" src="https://www.zhihu.com/equation?tex=E%3Dmc%5E2" alt="E=mc^2"/>  </p>
            """.trimIndent(),
        )

        assertEquals(1, document.children.size)
        assertTrue(document.children.single() is Paragraph)
        assertEquals(
            "E=mc^2",
            document
                .allNodes()
                .filterIsInstance<InlineMath>()
                .single()
                .literal,
        )
        assertFalse(document.allNodes().any { it is MathBlock })
    }

    @Test
    fun songby_terminal_row_separator_should_promote_eeimg1_and_preserve_tex() {
        // Songby answer captured 2026-08-20: https://www.zhihu.com/question/7177834636/answer/1924167314070278930
        val formula = "\\frac{1}{\\text D}e^t\\frac{1}{\\text D}e^tt\\\\"
        val document = htmlToMdAst("<p>解为 ${equationImage(formula)} 由引理可知。</p>")

        assertEquals(listOf(Paragraph::class, MathBlock::class, Paragraph::class), document.children.map { it::class })
        assertEquals("解为 ", (document.children[0] as Paragraph).plainText())
        assertEquals(formula, (document.children[1] as MathBlock).literal)
        assertEquals(" 由引理可知。", (document.children[2] as Paragraph).plainText())
    }

    @Test
    fun top_level_align_should_promote_eeimg1_to_math_block() {
        val formula = "% leading comment\n  \\begin{align}a&=b\\\\c&=d\\end{align}\\\\"
        val document = htmlToMdAst("<p>${equationImage(formula)}</p>")

        assertEquals(
            formula,
            document.children
                .filterIsInstance<MathBlock>()
                .single()
                .literal,
        )
        assertFalse(document.allNodes().any { it is InlineMath })
    }

    @Test
    fun tag_command_should_promote_eeimg1_and_preserve_tex() {
        val formulas = listOf(
            "x^2+y^2=1\\tag{2}",
            "\\tan\\theta=\\mu\\tag1",
            "\\vec{DE'}\\cdot\\vec{AC'}=0\\tag 3",
            "x=1\\tag*{named}",
            "\\boxed{x=1\\tag{4}}",
        )

        formulas.forEach { formula ->
            val document = htmlToMdAst("<p>before ${equationImage(formula)} after</p>")

            assertTrue(formula.zhihuEquationSemantics().hasEquationTag)
            assertEquals(listOf(Paragraph::class, MathBlock::class, Paragraph::class), document.children.map { it::class })
            assertEquals(formula, (document.children[1] as MathBlock).literal)
        }
    }

    @Test
    fun tag_inside_comment_should_not_promote_eeimg1() {
        val formula = "% \\tag{1}\nx=1"
        val document = htmlToMdAst("<p>before ${equationImage(formula)} after</p>")

        assertFalse(formula.zhihuEquationSemantics().hasEquationTag)
        assertEquals(
            formula,
            document
                .allNodes()
                .filterIsInstance<InlineMath>()
                .single()
                .literal,
        )
        assertFalse(document.allNodes().any { it is MathBlock })
    }

    @Test
    fun nested_row_separators_should_not_promote_eeimg1() {
        val formulas = listOf(
            "\\begin{matrix}a\\\\b\\end{matrix}",
            "\\begin{cases}a&x>0\\\\b&x\\leq0\\end{cases}",
            "\\begin{aligned}a&=b\\\\c&=d\\end{aligned}",
        )

        formulas.forEach { formula ->
            val document = htmlToMdAst("<p>before ${equationImage(formula)} after</p>")

            assertEquals(
                formula,
                document
                    .allNodes()
                    .filterIsInstance<InlineMath>()
                    .single()
                    .literal,
            )
            assertFalse(document.allNodes().any { it is MathBlock }, formula)
        }
    }

    @Test
    fun nonterminal_top_level_row_separator_should_promote_eeimg1_and_preserve_tex() {
        val formula = "a\\\\b"
        val document = htmlToMdAst("<p>before ${equationImage(formula)} after</p>")

        assertEquals(listOf(Paragraph::class, MathBlock::class, Paragraph::class), document.children.map { it::class })
        assertEquals(formula, (document.children[1] as MathBlock).literal)
    }

    @Test
    fun terminal_row_separator_should_allow_trailing_whitespace_and_comments() {
        val formula = "\\frac12x^2\\ln x-\\frac34x^2\\\\   % Zhihu source comment\n\t"

        listOf("1", "0").forEach { eeimg ->
            val document = htmlToMdAst("<p>${equationImage(formula, eeimg)}</p>")

            assertEquals(
                formula,
                document.children
                    .filterIsInstance<MathBlock>()
                    .single()
                    .literal,
            )
        }
    }

    @Test
    fun displaystyle_alone_should_not_promote_eeimg1() {
        val formula = "\\displaystyle\\int_0^t te^t\\text dt"
        val document = htmlToMdAst("<p>before ${equationImage(formula)} after</p>")

        assertEquals(
            formula,
            document
                .allNodes()
                .filterIsInstance<InlineMath>()
                .single()
                .literal,
        )
        assertFalse(document.allNodes().any { it is MathBlock })
    }

    @Test
    fun eeimg2_should_always_be_math_block() {
        val formula = "x"
        val document = htmlToMdAst("<p>before ${equationImage(formula, eeimg = "2")} after</p>")

        assertEquals(listOf(Paragraph::class, MathBlock::class, Paragraph::class), document.children.map { it::class })
        assertEquals(formula, (document.children[1] as MathBlock).literal)
    }

    @Test
    fun paragraph_inline_strong_text_should_keep_space_between_english_words() {
        val document = htmlToMdAst(
            """
            <p>The <strong>quick</strong> <strong>brown</strong> fox jumps.</p>
            """.trimIndent(),
        )

        assertEquals("The quick brown fox jumps.", document.plainText())
        assertEquals(2, document.allNodes().count { it is StrongEmphasis })
    }

    @Test
    fun blockquote_inline_strong_text_should_keep_space_between_english_words() {
        val document = htmlToMdAst(
            """
            <blockquote data-pid="P3CclW4S">你看<b>过</b>某样东西，不代表你真的<b>看见</b>它了。<br>Just because you have <b>looked</b> at something doesn’t mean that you have <b>seen</b> it.</blockquote>
            """.trimIndent(),
        )

        assertEquals(
            "你看过某样东西，不代表你真的看见它了。Just because you have looked at something doesn’t mean that you have seen it.",
            document.plainText(),
        )
        assertEquals(4, document.allNodes().count { it is StrongEmphasis })
    }

    @Test
    fun sibling_ordered_lists_should_nest_under_the_preceding_list_item() {
        val document = htmlToMdAst(
            """
            <ol>
              <li>继续跳票。</li>
              <li>在较短时间内推出，但是</li>
              <ol>
                <li>分词器和灰测表现不一致</li>
                <ol>
                  <li>正式版性能约等于 Fable。</li>
                  <li>正式版性能远不及 Fable。</li>
                </ol>
                <li>分词器和灰测表现一致</li>
                <ol>
                  <li>正式版的性能接近 Fable。</li>
                  <li>正式版的表现远不及 Fable。</li>
                </ol>
              </ol>
            </ol>
            """.trimIndent(),
        )

        val outerList = document.children.single() as ListBlock
        val outerItems = outerList.children.filterIsInstance<ListItem>()
        val secondLevelList = outerItems[1].children.filterIsInstance<ListBlock>().single()
        val secondLevelItems = secondLevelList.children.filterIsInstance<ListItem>()

        assertEquals(2, outerItems.size)
        assertEquals(2, secondLevelItems.size)
        assertEquals(
            2,
            secondLevelItems[0]
                .children
                .filterIsInstance<ListBlock>()
                .single()
                .children.size,
        )
        assertEquals(
            2,
            secondLevelItems[1]
                .children
                .filterIsInstance<ListBlock>()
                .single()
                .children.size,
        )
    }

    @Test
    fun nested_list_without_preceding_item_should_keep_its_items() {
        val document = htmlToMdAst(
            """
            <h3>1.2 国际带宽分配</h3>
            <ul><ul>
              <li>电信的国际带宽总量最大，约为7.7T</li>
              <li>带宽分配较为均衡，各省都有一定的国际带宽</li>
            </ul></ul>
            """.trimIndent(),
        )
        val list = document.children.filterIsInstance<ListBlock>().single()
        val items = list.children.filterIsInstance<ListItem>()

        assertEquals(2, items.size)
        assertEquals(
            listOf(
                "电信的国际带宽总量最大，约为7.7T",
                "带宽分配较为均衡，各省都有一定的国际带宽",
            ),
            items.map { it.plainText() },
        )
    }

    @Test
    fun preview_image_urls_should_keep_document_order_and_drop_duplicates() {
        val document = htmlToMdAst(
            """
            <p>第一张</p>
            <figure><img src="https://pic1.zhimg.com/v2-a.jpg" /></figure>
            <p>第二张 <img src="https://pic1.zhimg.com/v2-b.jpg" /></p>
            <figure><img src="https://pic1.zhimg.com/v2-a.jpg" /></figure>
            <img src="data:image/png;base64,abc" />
            """.trimIndent(),
        )

        assertEquals(
            listOf(
                "https://pic1.zhimg.com/v2-a.jpg",
                "https://pic1.zhimg.com/v2-b.jpg",
            ),
            document.previewImageUrls(),
        )
    }

    @Test
    fun issue_495_fixture_should_build_complete_ast_before_viewport_layout() {
        val html = File("../app/src/androidTest/assets/issue-495-answer.html").readText()
        val document = htmlToMdAst(html)
        val nodes = document.allNodes()
        val mathBlocks = nodes.filterIsInstance<MathBlock>()

        assertTrue(document.children.size > 100)
        assertEquals(
            // Two formula-only paragraphs use nonterminal top-level rows, so promoting them removes
            // their former Paragraph wrappers while preserving the formula count and source.
            listOf(407, 148, 67, 81, 53, 62),
            listOf(
                nodes.size,
                nodes.count { it is MathBlock || it is InlineMath },
                mathBlocks.size,
                nodes.count { it is InlineMath },
                mathBlocks.count { it.literal.endsWith("\\\\") },
                mathBlocks.count { it.literal.zhihuEquationSemantics().hasEquationTag },
            ),
        )
        // A numbered equation has display intent independently of a terminal row separator.
        assertFalse(nodes.filterIsInstance<InlineMath>().any { it.literal.zhihuEquationSemantics().hasEquationTag })
    }

    @Test
    fun markdown_footnote_definition_should_keep_its_content_as_blocks() {
        val document = markdownToMdAst(
            """
            [^note]: Footnote content.

            Text with [^note].
            """.trimIndent(),
        )
        val footnote = document.children.filterIsInstance<FootnoteDefinition>().single()
        val paragraph = footnote.children.single() as Paragraph

        assertEquals("Footnote content.", (paragraph.children.single() as Text).literal)
        assertEquals(1, document.allNodes().count { it is FootnoteReference })
    }

    @Test
    fun extracted_answer_content_should_keep_equation_as_math_not_figure() {
        val htmlFile = File(
            requireNotNull(javaClass.classLoader?.getResource("zhihu_answer_2035661632110585441_content.html")).toURI(),
        )
        val parsedHtml = Ksoup.parse(htmlFile.readText(Charsets.UTF_8))
        val contentElement = parsedHtml.selectFirst("article.RichContent-inner")!!
        val blockEquationCount = contentElement.select("""img[eeimg="2"][src*="/equation?tex="]""").size
        val content = contentElement.html()
        val nodes = htmlToMdAst(content).allNodes()

        assertTrue(contentElement.selectFirst("""p[data-pid="_WhLYpom"]""") != null)
        assertEquals(11, blockEquationCount)
        assertTrue(nodes.any { it is InlineMath && it.literal == "1/2" })
        assertEquals(blockEquationCount, nodes.count { it is MathBlock })
        assertFalse(nodes.any { it is Figure && it.imageUrl.contains("/equation?tex=") })
    }

    private fun Node.plainText(): String = when (this) {
        is Text -> literal
        is ContainerNode -> children.joinToString(separator = "") { it.plainText() }
        else -> ""
    }

    private fun equationImage(
        formula: String,
        eeimg: String = "1",
    ): String =
        """<img class="ztext-math" eeimg="$eeimg" src="https://www.zhihu.com/equation?tex=${
            URLEncoder.encode(formula, StandardCharsets.UTF_8.name())
        }" alt="formula"/>"""
}

internal fun Node.allNodes(): List<Node> =
    listOf(this) + if (this is ContainerNode) children.flatMap { it.allNodes() } else emptyList()
