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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.account.ZhihuAccounts
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.platform.SettingsStore
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 回答和文章保留原用户 id 键。旧的空键无法区分账号和游客，不能自动认领或覆盖。 */
internal val ZhihuAccounts.editorDraftOwner: String
    get() = session.profile?.id?.takeIf(String::isNotBlank)
        ?: activeAccountId?.let { "slot.${it.encodeURLParameter()}" }
        ?: "guest"

@Serializable
internal data class LocalArticleDraft(
    val title: String = "",
    val markdown: String = "",
    val articleId: Long? = null,
    val html: String = "",
    val richMode: Boolean = true,
    // 所有平台共用此状态，沿用原有字段名以兼容已保存的浏览器草稿。
    val browserCreateUncertain: Boolean = false,
)

@Serializable
internal data class LocalQuestionDraft(
    val title: String = "",
    val detail: String = "",
)

/** 本机草稿不接受未知字段，避免把新版本的数据当空稿写回。读取失败时连发布后的删除也要跳过。 */
internal class LocalEditorDraft<T : Any>(
    private val settings: SettingsStore,
    private val key: String,
    private val serializer: KSerializer<T>,
    empty: T,
) {
    private enum class State { New, Restored, Saved, Unreadable, Published }

    private var state by mutableStateOf(State.New)
    val initial: T = try {
        settings.getStringOrNull(key)?.let { raw ->
            Json.decodeFromString(serializer, raw).also { state = State.Restored }
        } ?: empty
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        state = State.Unreadable
        empty
    }

    val unreadable: Boolean get() = state == State.Unreadable
    val saved: Boolean get() = state == State.Restored || state == State.Saved

    fun save(value: T) {
        if (unreadable || state == State.Published) return
        if (state != State.Saved && value == initial) return
        settings.putString(key, ZhihuJson.json.encodeToString(serializer, value))
        state = State.Saved
    }

    fun published() {
        if (unreadable) return
        state = State.Published
        settings.remove(key)
    }
}
