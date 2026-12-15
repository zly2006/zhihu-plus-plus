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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.github.zly2006.zhihu.account.accountIdentityKey
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.WriteQuestion
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.AppTextField
import com.github.zly2006.zhihu.ui.platform.rememberPlainTextClipboard
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.util.confirmedZhihuJson
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.Parameters
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.formUrlEncode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

const val WRITE_QUESTION_BACK_BUTTON_TAG = "write_question_back_button"
const val WRITE_QUESTION_TITLE_TAG = "write_question_title"
const val WRITE_QUESTION_DETAIL_TAG = "write_question_detail"
const val WRITE_QUESTION_PUBLISH_TAG = "write_question_publish"

@Serializable
private data class CreatedQuestionResponse(
    val id: Long,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WriteQuestionScreen(destination: WriteQuestion) {
    val navigator = LocalNavigator.current
    val userMessages = rememberUserMessageSink()
    val clipboard = rememberPlainTextClipboard()
    val coroutineScope = rememberAccountCoroutineScope()
    val environment = rememberPageEnvironment(false)
    val settings = rememberSettingsStore()
    val account = rememberZhihuAccountStore()
    val accountClient = account.client
    val accounts by account.accountsState.collectAsState()
    val accountId = accounts.session.accountIdentityKey() ?: accounts.activeAccountId ?: "guest"
    val draftKey = "creation.question.${accountId.encodeURLParameter()}.draft"
    val localDraft = remember(settings, draftKey) {
        LocalEditorDraft(settings, draftKey, LocalQuestionDraft.serializer(), LocalQuestionDraft())
    }
    val initialDraft = localDraft.initial

    val title = key(draftKey) { rememberTextFieldState(initialDraft.title) }
    val detail = key(draftKey) { rememberTextFieldState(initialDraft.detail) }
    var isSubmitting by remember(accountClient) { mutableStateOf(false) }
    var errorMessage by remember(accountClient) { mutableStateOf<String?>(null) }
    val skin = LocalAppSkinTokens.current

    fun currentDraft() = LocalQuestionDraft(title.text.toString(), detail.text.toString())

    // 退出或换号时，仍按原草稿键补写状态流尚未看到的最后一次编辑。
    DisposableEffect(draftKey, settings, coroutineScope) {
        var lastWritten = initialDraft

        fun saveChanges(draft: LocalQuestionDraft) {
            if (draft != lastWritten) {
                localDraft.save(draft)
                lastWritten = draft
            }
        }
        val writer = coroutineScope.launch { snapshotFlow { currentDraft() }.collect { saveChanges(it) } }
        onDispose {
            writer.cancel()
            saveChanges(currentDraft())
        }
    }

    fun submit() {
        if (account.client !== accountClient || isSubmitting) return
        val draft = currentDraft()
        localDraft.save(draft)
        val trimmedTitle = draft.title.trim()
        if (trimmedTitle.length < 5) {
            userMessages.showShortMessage(ContentStrings.questionTitleMinLength)
            return
        }
        val submittedTitle = trimmedTitle.let {
            if (it.endsWith('?') || it.endsWith('？')) it else "$it？"
        }
        val submittedDetail = draft.detail.trim()
        isSubmitting = true
        coroutineScope.launch {
            val questionId = try {
                val url = "https://api.zhihu.com/questions"
                val json = environment
                    .post(url) {
                        // 11.12.0 QuestionEditorService / p0 要求表单 detail 而非 JSON content，空话题省略。
                        contentType(ContentType.Application.FormUrlEncoded)
                        setBody(
                            Parameters
                                .build {
                                    append("title", submittedTitle)
                                    append("detail", submittedDetail)
                                    append("is_anonymous", "false")
                                }.formUrlEncode(),
                        )
                    }.confirmedZhihuJson(url, HttpMethod.Post, ContentStrings::questionPublishFailed)
                    ?: error(ContentStrings.publishResultMissing)
                ZhihuJson.decodeJson<CreatedQuestionResponse>(json).id.takeIf { it > 0 }
                    ?: error(ContentStrings.publishIdMissing)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (account.client !== accountClient) return@launch
                errorMessage = buildWriteOperationErrorMessage(ContentStrings.questionPublishFailed, error)
                return@launch
            } finally {
                isSubmitting = false
            }
            currentCoroutineContext().ensureActive()
            if (account.client !== accountClient) return@launch
            localDraft.published()
            userMessages.showShortMessage(ContentStrings.questionPublished)
            navigator.onNavigateBack()
            navigator.onNavigate(Question(questionId, submittedTitle))
        }
    }

    AppScaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            CreationTopBar(
                title = ContentStrings.askQuestion,
                actionLabel = ContentStrings.publish,
                onBack = navigator.onNavigateBack,
                backTag = WRITE_QUESTION_BACK_BUTTON_TAG,
            ) {
                AppButton(
                    text = if (isSubmitting) ContentStrings.publishingEllipsis else ContentStrings.publish,
                    onClick = { submit() },
                    enabled = !isSubmitting,
                    modifier = Modifier.testTag(WRITE_QUESTION_PUBLISH_TAG),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space12),
            verticalArrangement = Arrangement.spacedBy(AppDimens.Space12),
        ) {
            AppTextField(
                state = title,
                enabled = !isSubmitting,
                labelText = ContentStrings.questionTitleHint,
                modifier = Modifier.fillMaxWidth().testTag(WRITE_QUESTION_TITLE_TAG),
            )
            if (localDraft.unreadable) {
                Text(ContentStrings.localDraftReadOnly, style = skin.footnote2, color = skin.onSurfaceVariantSummary)
            } else if (localDraft.saved) {
                Text(ContentStrings.draftSavedLocally, style = skin.footnote2, color = skin.onSurfaceVariantSummary)
            }
            Text(
                ContentStrings.optionalDetails,
                style = skin.body2,
                color = skin.onSurfaceVariantSummary,
            )
            AppTextField(
                state = detail,
                enabled = !isSubmitting,
                placeholder = ContentStrings.questionDetailsHint,
                lineLimits = TextFieldLineLimits.MultiLine(),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .testTag(WRITE_QUESTION_DETAIL_TAG)
                    .semantics { contentDescription = ContentStrings.optionalDetails },
            )
        }
    }
    WriteOperationErrorDialog(
        message = errorMessage,
        onDismissRequest = { errorMessage = null },
        onCopy = { clipboard("write-question-error", it) },
    )
}
