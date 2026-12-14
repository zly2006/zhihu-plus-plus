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

package com.github.zly2006.zhihu.util

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.safety.Cleaner
import com.fleeksoft.ksoup.safety.Safelist
import io.ktor.http.URLProtocol
import io.ktor.http.Url

private const val ARTICLE_EXPORT_CONTENT_BASE_URL = "https://www.zhihu.com/"

/** 只用于不可信正文；模板及本地脚注脚本不经过清洗。 */
private fun articleExportSafelist(): Safelist = Safelist
    .relaxed()
    .addTags("div", "span", "u", "s", "del", "sub", "sup", "kbd", "figure", "figcaption")
    .addAttributes(":all", "id", "class", "title", "lang", "dir", "style", "data-pid")
    .addAttributes("sup", "data-draft-type", "data-numero", "data-text", "data-url")
    .addAttributes("img", "eeimg", "data-rawwidth", "data-rawheight", "loading")
    .addAttributes("pre", "lang", "data-language")
    .addAttributes("code", "data-language")
    .addAttributes("ol", "start")
    .addAttributes("li", "value")
    .addProtocols("a", "href", "#")
    .addProtocols("img", "src", "data")
    .preserveRelativeLinks(true)

fun prepareArticleExportContentHtml(content: String): String {
    val document = Ksoup.parseBodyFragment(content, ARTICLE_EXPORT_CONTENT_BASE_URL)
    document.select("script, style, noscript, template, form, input, button, textarea, select, link, meta, base, svg").remove()
    // 交互嵌入不能进入离线文档，保留可读的原链接与静态封面。
    document.select("iframe, video, audio, embed, object").forEach { embedded ->
        val source = embedded
            .attr("src")
            .ifBlank { embedded.attr("data") }
            .ifBlank { embedded.selectFirst("source[src]")?.attr("src").orEmpty() }
        val link = safeArticleExportUrl(source)
        val poster = safeArticleExportUrl(embedded.attr("poster"), image = true)
        if (poster != null) embedded.before("<img src=\"${escapeArticleExportHtml(poster)}\">")
        if (link != null) {
            val label = embedded.attr("title").ifBlank { link }
            embedded.before("<p><a href=\"${escapeArticleExportHtml(link)}\">${escapeArticleExportHtml(label)}</a></p>")
        } else if (embedded.text().isNotBlank()) {
            embedded.before("<p>${escapeArticleExportHtml(embedded.text())}</p>")
        }
        embedded.remove()
    }
    document.select("img").forEach { image ->
        val src = extractImageUrl(image::attr)?.let { safeArticleExportUrl(it, image = true) }
        if (src == null) {
            image.remove()
        } else {
            image.attr("src", src)
            image.removeClass("lazy")
            image.attr("loading", "eager")
        }
    }
    for (element in document.select("[href], [cite], [data-url]")) {
        for (attribute in listOf("href", "cite", "data-url")) {
            if (!element.hasAttr(attribute)) continue
            val url = safeArticleExportUrl(element.attr(attribute))
            if (url == null) element.removeAttr(attribute) else element.attr(attribute, url)
        }
    }
    document.select("[style]").forEach { element ->
        val style = safeArticleExportStyle(element.attr("style"))
        if (style.isEmpty()) element.removeAttr("style") else element.attr("style", style)
    }
    return Cleaner(articleExportSafelist())
        .clean(document)
        .apply {
            outputSettings().prettyPrint(false)
        }.body()
        .html()
}

/** 相对地址沿用原来的知乎根基准；离线文档和 WebView 都不再借用知乎 origin。 */
internal fun safeArticleExportUrl(raw: String, image: Boolean = false, baseUrl: String = ARTICLE_EXPORT_CONTENT_BASE_URL): String? {
    val value = raw.trim()
    if (value.isEmpty() || value.any { it.isISOControl() || it == '\\' }) return null
    if (!image && value.startsWith('#')) return value
    if (image && Regex("data:image/(?:png|jpeg|gif|webp|avif|bmp);base64,[A-Za-z0-9+/]+={0,2}", RegexOption.IGNORE_CASE).matches(value)) {
        return value
    }
    val absolute = Ksoup
        .parseBodyFragment("", baseUrl)
        .body()
        .appendElement("a")
        .attr("href", value)
        .absUrl("href")
    if (absolute.isEmpty()) return null
    val url = runCatching { Url(absolute) }.getOrNull() ?: return null
    if (url.host.isBlank() ||
        url.user != null ||
        url.password != null ||
        (url.protocol != URLProtocol.HTTPS && (image || url.protocol != URLProtocol.HTTP))
    ) {
        return null
    }
    return url.toString()
}

/** 仅保留无 URL、无函数求值的排版和颜色，不能用 CSS 绕过资源校验。 */
private fun safeArticleExportStyle(style: String): String = style
    .split(';')
    .mapNotNull { declaration ->
        val property = declaration.substringBefore(':').trim().lowercase()
        val value = declaration.substringAfter(':', "").trim().lowercase()
        val allowed = when (property) {
            "color", "background-color" -> {
                Regex("(?:#[0-9a-f]{3}|#[0-9a-f]{4}|#[0-9a-f]{6}|#[0-9a-f]{8}|[a-z]+|rgba?\\([0-9.,% ]+\\))").matches(value)
            }

            "text-align" -> {
                value in setOf("left", "right", "center", "justify", "start", "end")
            }

            "font-weight" -> {
                value in setOf("normal", "bold", "bolder", "lighter") || Regex("[1-9]00").matches(value)
            }

            "font-style" -> {
                value in setOf("normal", "italic", "oblique")
            }

            "text-decoration" -> {
                value in setOf("none", "underline", "overline", "line-through")
            }

            "white-space" -> {
                value in setOf("normal", "pre", "pre-wrap", "pre-line", "break-spaces")
            }

            "vertical-align" -> {
                value in setOf("baseline", "sub", "super", "middle", "top", "bottom", "text-top", "text-bottom") ||
                    Regex("-?[0-9]+(?:\\.[0-9]+)?(?:px|em|ex|rem|%)?").matches(value)
            }

            "font-size", "line-height", "width", "height", "max-width" -> {
                value in setOf("auto", "normal") ||
                    Regex("[0-9]+(?:\\.[0-9]+)?(?:px|em|ex|rem|%)?").matches(value)
            }

            else -> {
                false
            }
        }
        if (allowed) "$property:$value" else null
    }.joinToString(";")
