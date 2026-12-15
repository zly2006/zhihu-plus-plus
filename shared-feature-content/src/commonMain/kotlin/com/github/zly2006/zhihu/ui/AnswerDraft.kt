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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.platform.SettingValue
import com.github.zly2006.zhihu.platform.SettingsReader
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.ui.components.RichEditorState
import com.github.zly2006.zhihu.util.DisplayFailure

/** 两个编辑器与模式从同一版本的本机草稿初始化，不持有设置表。 */
internal class AnswerEditorState(
    settings: SettingsReader,
    key: String,
) {
    val content = TextFieldState(settings.getString(key, ""), TextRange.Zero)
    val richEditor = RichEditorState(settings.getString("$key.html", ""))
    var tocEnabled by mutableStateOf(settings.getBoolean("$key.toc", false))
    var richMode by mutableStateOf(settings.getBoolean("$key.rich", true) && (richEditor.html.isNotBlank() || content.text.isBlank()))

    fun draft() = AnswerDraft(if (richMode) richEditor.html else content.text.toString(), tocEnabled)
}

/** 可编辑字段有时只有空段落，此时仍要用正文参与本机稿的冲突判断。 */
internal fun answerEditorHtml(editable: String?, content: String?): String {
    val html = when {
        editable.isNullOrBlank() -> content.orEmpty()
        content.isNullOrBlank() || editable == content || hasEditorBody(editable) -> editable
        else -> content
    }
    // Quill 快照会把 iframe 转成链接、丢弃 video，Markdown 回写也不保留这两类节点。
    if ((html.contains("<iframe", ignoreCase = true) || html.contains("<video", ignoreCase = true)) &&
        Ksoup.parseBodyFragment(html).selectFirst("iframe,video") != null
    ) {
        throw DisplayFailure { ContentStrings.answerEmbeddedMediaUnsupported }
    }
    return html
}

internal data class AnswerDraft(
    val body: String,
    val tocEnabled: Boolean,
)

/** 只有用户确认写入或初始内容无冲突时才允许自动同步。 */
internal sealed interface AnswerDraftSync {
    data object Loading : AnswerDraftSync

    data object Unavailable : AnswerDraftSync

    data object Conflict : AnswerDraftSync

    data class Ready(
        val baseline: AnswerDraft,
        // 失败或取消后，同一版本只接受用户手动重试，不由防抖任务再次提交。
        val lastAttempt: AnswerDraft? = null,
    ) : AnswerDraftSync

    val canSubmit: Boolean get() = this is Ready || this == Conflict

    fun shouldAutoSave(draft: AnswerDraft): Boolean = this is Ready && draft != baseline && draft != lastAttempt && draft.body.isNotBlank()

    companion object {
        fun loaded(current: AnswerDraft, remote: AnswerDraft): AnswerDraftSync =
            if (remote.body.isNotBlank() && current != remote) Conflict else Ready(current)
    }
}

/** 正文、目录和模式必须一并落盘，避免切换编辑器后恢复出不同版本的内容。 */
internal fun SettingsStore.saveAnswerDraft(key: String, markdown: String, html: String, richMode: Boolean, tocEnabled: Boolean) {
    putAll(
        buildMap {
            put(key, SettingValue.StringValue(markdown))
            put("$key.toc", SettingValue.BooleanValue(tocEnabled))
            put("$key.rich", SettingValue.BooleanValue(richMode))
            if (richMode) put("$key.html", SettingValue.StringValue(html))
        },
    )
}

internal fun SettingsStore.clearAnswerDraft(key: String) = putAll(mapOf(key to null, "$key.toc" to null, "$key.rich" to null, "$key.html" to null))
