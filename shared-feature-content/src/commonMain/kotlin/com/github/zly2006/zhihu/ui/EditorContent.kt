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

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.editor.UploadedZhihuImage
import com.github.zly2006.zhihu.editor.compileMdToZhihuHtml
import com.github.zly2006.zhihu.editor.zhihuHtmlToEditorMarkdown
import com.github.zly2006.zhihu.ui.components.RichEditorState
import com.github.zly2006.zhihu.ui.components.replaceSelection

internal fun hasEditorBody(html: String): Boolean {
    val documentBody = Ksoup.parseBodyFragment(html).body()
    return documentBody.text().isNotBlank() || documentBody.select("img,video,iframe").isNotEmpty()
}

internal fun TextFieldState.insertUploadedImage(image: UploadedZhihuImage, alt: String = "") {
    val imageMetadata = buildString {
        append("zhimg:w=${image.rawWidth};h=${image.rawHeight}")
        image.watermark?.let { append(";wm=${if (it) 1 else 0}") }
        if (image.watermark == true) image.watermarkUrl?.let { append(";wmsrc=$it") }
    }
    val snippet = "![$alt](${image.url} \"$imageMetadata\")"
    edit { replaceSelection(snippet, cursorOffsetInInsert = snippet.length) }
}

/** 富文本快照会挂起；返回时原编辑账号仍有效才允许修改另一份正文。 */
internal suspend fun convertEditorContent(
    markdown: TextFieldState,
    richEditor: RichEditorState,
    toRich: Boolean,
    isCurrent: () -> Boolean,
): Boolean {
    if (toRich) {
        val html = compileMdToZhihuHtml(markdown.text.toString())
        if (!isCurrent()) return false
        richEditor.loadHtml(html)
    } else {
        val text = zhihuHtmlToEditorMarkdown(richEditor.snapshotHtml())
        if (!isCurrent()) return false
        markdown.edit {
            replace(0, length, text)
            selection = TextRange.Zero
        }
    }
    return isCurrent()
}
