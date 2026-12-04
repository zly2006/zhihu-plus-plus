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

import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.editor.UploadedZhihuImage

internal fun writeArticleScreenHasBody(html: String): Boolean {
    val documentBody = Ksoup.parseBodyFragment(html).body()
    return documentBody.text().isNotBlank() || documentBody.select("img,video,iframe").isNotEmpty()
}

internal fun writeArticleScreenImageSnippet(image: UploadedZhihuImage): String {
    val imageMetadata = buildString {
        append("zhimg:w=${image.rawWidth};h=${image.rawHeight}")
        image.watermark?.let { append(";wm=${if (it) 1 else 0}") }
        if (image.watermark == true) image.watermarkUrl?.let { append(";wmsrc=$it") }
    }
    return "![](${image.url} \"$imageMetadata\")"
}
