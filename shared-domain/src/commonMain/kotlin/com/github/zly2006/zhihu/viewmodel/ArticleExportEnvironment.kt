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

import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.util.ArticleExportImageWidth

/** 用户关闭系统交付面板不是协程取消；完成文案由真正交付产物的平台提供。 */
sealed interface ArticleExportResult {
    data class Completed(
        val completionMessage: String,
    ) : ArticleExportResult {
        init {
            require(completionMessage.isNotBlank())
        }
    }

    data object Cancelled : ArticleExportResult
}

enum class ArticleExportPermission {
    Granted,
    RequestStarted,
    Denied,
}

interface ArticleExportContentEnvironment : ZhihuApiEnvironment {
    fun requiresHtmlExportPermission(): Boolean = false

    /** Android 请求后由既有宿主接收结果；原生平台可以挂起等待系统授权。 */
    suspend fun ensureImageExportPermission(): ArticleExportPermission

    /** 使用平台的文本 PDF 渲染和文件交付，不将整页截图包装为 PDF。 */
    suspend fun exportPdf(content: DataHolder.Content, includeAppAttribution: Boolean): ArticleExportResult

    /** 平台负责资源读取与交付；浏览器只能确认下载已请求，不能确认文件已保存。 */
    suspend fun exportHtml(content: DataHolder.Content, includeAppAttribution: Boolean): ArticleExportResult

    /** 平台负责图片渲染与交付，遵循各自的编码、内存及系统交付约束；[width] 同时决定版心与渲染视口。 */
    suspend fun exportImage(
        content: DataHolder.Content,
        includeAppAttribution: Boolean,
        extraSectionsHtml: String,
        includeComments: Boolean,
        width: ArticleExportImageWidth,
    ): ArticleExportResult
}
