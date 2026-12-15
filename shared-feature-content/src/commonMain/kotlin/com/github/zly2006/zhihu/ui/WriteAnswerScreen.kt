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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.fetchZhihuContentDetail
import com.github.zly2006.zhihu.editor.UnknownImageFormatException
import com.github.zly2006.zhihu.editor.ZhihuAnswerDraftApi
import com.github.zly2006.zhihu.editor.ZhihuImageUploadSource
import com.github.zly2006.zhihu.editor.compileMdToZhihuHtml
import com.github.zly2006.zhihu.editor.rememberImagePickerLauncher
import com.github.zly2006.zhihu.editor.uploadZhihuImage
import com.github.zly2006.zhihu.editor.zhihuHtmlToEditorMarkdown
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.WriteAnswer
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.WriteContentPreviewSheet
import com.github.zly2006.zhihu.ui.components.rememberAppBottomSheetState
import com.github.zly2006.zhihu.ui.platform.rememberPlainTextClipboard
import com.github.zly2006.zhihu.ui.state.AccountLaunchedEffect
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.HttpStatusException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

const val WRITE_ANSWER_BACK_BUTTON_TAG = "write_answer_back_button"

const val WRITE_ANSWER_CONTENT_TAG = "WriteAnswerContent"
const val WRITE_ANSWER_FAB_PREVIEW_TAG = "WriteAnswerFabPreview"
const val WRITE_ANSWER_FAB_IMAGE_TAG = "WriteAnswerFabImage"
const val WRITE_ANSWER_FAB_SAVE_TAG = "WriteAnswerFabSave"

private enum class AnswerSubmission { AutoSave, Save, Publish }

@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
fun WriteAnswerScreen(
    destination: WriteAnswer,
) {
    val navigator = LocalNavigator.current
    val userMessages = rememberUserMessageSink()
    val environment = rememberPageEnvironment(false)
    val coroutineScope = rememberAccountCoroutineScope()
    val copyToClipboard = rememberPlainTextClipboard()
    val settings = rememberSettingsStore()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val account = rememberZhihuAccountStore()
    val accountClient = account.client
    val answerDraftApi = remember(accountClient) { ZhihuAnswerDraftApi(accountClient) }
    val draftOwner = remember(accountClient) { account.accountsState.value.editorDraftOwner }
    val draftKey = "creation.answer.$draftOwner.${destination.questionId}"
    val editor = remember(draftKey) { settings.readBatch { AnswerEditorState(this, draftKey) } }
    val content = editor.content
    val richEditor = editor.richEditor
    var isEditorConverting by remember(accountClient) { mutableStateOf(false) }
    val hasContent by remember(draftKey) { derivedStateOf { if (editor.richMode) richEditor.hasContent else content.text.toString().isNotBlank() } }
    val editorAvailable by remember(draftKey) { derivedStateOf { !isEditorConverting && (!editor.richMode || richEditor.isReady) } }
    var draftSync by remember(draftKey, accountClient) { mutableStateOf<AnswerDraftSync>(AnswerDraftSync.Loading) }
    var pendingOverwrite by remember(draftKey, accountClient) { mutableStateOf<AnswerSubmission?>(null) }
    var draftLoadAttempt by remember(draftKey, accountClient) { mutableStateOf(0) }
    var remoteSettings by remember(draftKey, accountClient) { mutableStateOf<JsonObject?>(null) }
    var draftSaveStatus by remember(draftKey, accountClient) { mutableStateOf<() -> String>({ "" }) }
    var submission by remember(draftKey, accountClient) { mutableStateOf<AnswerSubmission?>(null) }
    var existingAnswerId by remember(draftKey, accountClient) { mutableStateOf<Long?>(null) }
    var isUploadingImage by remember(accountClient) { mutableStateOf(false) }
    var errorDialogMessage by remember(accountClient) { mutableStateOf<String?>(null) }
    var showSettingsSheet by remember(accountClient) { mutableStateOf(false) }
    var showPreviewSheet by remember(accountClient) { mutableStateOf(false) }
    val settingsSheetState = rememberAppBottomSheetState(skipPartiallyExpanded = true)
    val previewSheetState = rememberAppBottomSheetState(skipPartiallyExpanded = true)
    var isPreviewLoading by remember(accountClient) { mutableStateOf(false) }
    var previewHtml by remember(accountClient) { mutableStateOf<String?>(null) }
    var previewMarkdown by remember(accountClient) { mutableStateOf<String?>(null) }
    var previewUseWebView by remember(accountClient) { mutableStateOf(false) }
    var draftPublished by remember(draftKey) { mutableStateOf(false) }

    fun persistDraft() {
        if (draftPublished) return
        if (content.text.isEmpty() && !richEditor.hasContent && settings.getStringOrNull(draftKey) == null) return
        settings.saveAnswerDraft(draftKey, content.text.toString(), richEditor.html, editor.richMode, editor.tocEnabled)
    }

    // 退出或切换账号时仍写入原草稿键，不依赖下一次状态流调度。
    DisposableEffect(draftKey, accountClient) {
        onDispose { persistDraft() }
    }

    suspend fun queryExistingAnswerId(): Long? {
        if (account.client !== accountClient) throw kotlinx.coroutines.CancellationException("账号已切换")
        val answerId = answerDraftApi.existingAnswerId(destination.questionId)
        currentCoroutineContext().ensureActive()
        if (account.client !== accountClient) throw kotlinx.coroutines.CancellationException("账号已切换")
        return answerId
    }

    fun showPreview() {
        if (submission != null || !hasContent) return
        if (editor.richMode) {
            coroutineScope.launch {
                try {
                    val html = richEditor.snapshotHtml()
                    if (account.client !== accountClient) return@launch
                    previewHtml = html
                    previewMarkdown = null
                    previewUseWebView = false
                    showPreviewSheet = true
                } catch (error: kotlin.coroutines.cancellation.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (account.client !== accountClient) return@launch
                    errorDialogMessage = buildWriteOperationErrorMessage(ContentStrings.previewFailed, error)
                }
            }
            return
        }
        val useWebView = settings.getBoolean(ARTICLE_USE_WEBVIEW_PREFERENCE_KEY, false)
        val markdownSnapshot = content.text.toString()
        coroutineScope.launch {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            yield()
            previewUseWebView = useWebView
            previewMarkdown = markdownSnapshot
            previewHtml = null
            showPreviewSheet = true
            if (!useWebView) {
                isPreviewLoading = false
                return@launch
            }
            isPreviewLoading = true
            runCatching {
                compileMdToZhihuHtml(markdown = markdownSnapshot)
            }.onSuccess { html ->
                previewHtml = html
            }.onFailure { e ->
                errorDialogMessage = buildWriteOperationErrorMessage(ContentStrings.previewFailed, e)
                showPreviewSheet = false
            }
            isPreviewLoading = false
        }
    }

    fun submitAnswer(action: AnswerSubmission, overwriteConfirmed: Boolean = false) {
        if (account.client !== accountClient || draftPublished || submission != null || isUploadingImage || !editorAvailable || !draftSync.canSubmit) return
        val publish = action == AnswerSubmission.Publish
        val silent = action == AnswerSubmission.AutoSave
        if (!hasContent) {
            if (!silent) userMessages.showShortMessage(ContentStrings.contentEmpty)
            return
        }
        val snapshot = editor.draft()
        if (silent && !draftSync.shouldAutoSave(snapshot)) return
        if (draftSync == AnswerDraftSync.Conflict && !overwriteConfirmed) {
            pendingOverwrite = action
            return
        }
        persistDraft()
        (draftSync as? AnswerDraftSync.Ready)?.let { draftSync = it.copy(lastAttempt = snapshot) }
        submission = action
        coroutineScope.launch {
            val submitted: AnswerDraft
            val publishedId = try {
                val html = if (editor.richMode) richEditor.snapshotHtml() else compileMdToZhihuHtml(markdown = snapshot.body)
                submitted = if (editor.richMode) snapshot.copy(body = html) else snapshot
                currentCoroutineContext().ensureActive()
                if (account.client !== accountClient) throw kotlinx.coroutines.CancellationException("账号已切换")
                require(html.isNotBlank() && (!editor.richMode || hasEditorBody(html))) { ContentStrings.contentEmpty }
                val answerId = existingAnswerId
                // 草稿按问题写入。其他窗口可能已经发布、删除或替换了原回答。
                if (queryExistingAnswerId() != answerId) {
                    draftSync = AnswerDraftSync.Unavailable
                    throw DisplayFailure { if (answerId == null) ContentStrings.answerAppearedReload else ContentStrings.answerChangedReload }
                }
                answerDraftApi.save(destination.questionId, answerId, html, snapshot.tocEnabled, remoteSettings)
                currentCoroutineContext().ensureActive()
                if (account.client !== accountClient) throw kotlinx.coroutines.CancellationException("账号已切换")
                if (publish) {
                    answerDraftApi.publish(destination.questionId, answerId, html, snapshot.tocEnabled)
                } else {
                    null
                }
            } catch (error: kotlin.coroutines.cancellation.CancellationException) {
                throw error
            } catch (e: Exception) {
                if (account.client !== accountClient) return@launch
                draftSaveStatus = if (draftSync == AnswerDraftSync.Unavailable && e is DisplayFailure) {
                    e.displayMessage
                } else {
                    ContentStrings::cloudSaveFailedLocalKept
                }
                if (!silent) {
                    errorDialogMessage = buildWriteOperationErrorMessage(
                        title = if (publish) ContentStrings.publishFailed else ContentStrings.draftSaveFailed,
                        throwable = e,
                    )
                }
                return@launch
            } finally {
                submission = null
            }
            currentCoroutineContext().ensureActive()
            if (account.client !== accountClient) return@launch
            draftSync = AnswerDraftSync.Ready(submitted)
            draftSaveStatus = if (editor.draft() == submitted) ContentStrings::draftSaved else ContentStrings::draftSavedLocally
            if (publish) {
                draftPublished = true
                settings.clearAnswerDraft(draftKey)
                userMessages.showShortMessage(ContentStrings.published)
                navigator.onNavigateBack()
                navigator.onNavigate(Article(type = ArticleType.Answer, id = publishedId ?: return@launch))
            } else if (!silent) {
                userMessages.showShortMessage(ContentStrings.draftSavedConfirmation)
            }
        }
    }

    val launchImagePicker = key(draftKey, accountClient) {
        rememberImagePickerLauncher { selection ->
            if (account.client !== accountClient || submission != null || isUploadingImage) return@rememberImagePickerLauncher
            isUploadingImage = true
            coroutineScope.launch {
                try {
                    val picked = selection.read()
                    val uploaded = uploadZhihuImage(
                        environment,
                        picked.bytes,
                        picked.mimeType,
                        picked.fileName,
                        ZhihuImageUploadSource.Answer,
                    )
                    currentCoroutineContext().ensureActive()
                    if (account.client !== accountClient) return@launch
                    if (editor.richMode) {
                        richEditor.insertImage(uploaded.url, uploaded.rawWidth, uploaded.rawHeight)
                    } else {
                        val alt = picked.fileName
                            ?.substringBeforeLast('.')
                            ?.takeIf(String::isNotBlank)
                            .orEmpty()
                        content.insertUploadedImage(uploaded, alt)
                    }
                    persistDraft()
                    userMessages.showShortMessage(ContentStrings.imageInserted)
                } catch (error: kotlin.coroutines.cancellation.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (account.client !== accountClient) return@launch
                    if (error is UnknownImageFormatException) {
                        userMessages.showShortMessage(error.message ?: ContentStrings.unsupportedImageFormat)
                    } else {
                        errorDialogMessage = buildWriteOperationErrorMessage(ContentStrings.insertImageFailed, error)
                    }
                } finally {
                    isUploadingImage = false
                }
            }
        }
    }

    AccountLaunchedEffect(draftKey, accountClient, draftLoadAttempt) {
        if (account.client !== accountClient) return@AccountLaunchedEffect
        draftSync = AnswerDraftSync.Loading
        draftSaveStatus = { "" }
        var failureMessage: () -> String = ContentStrings::existingAnswerCheckFailed
        try {
            existingAnswerId = queryExistingAnswerId()
            failureMessage = ContentStrings::cloudDraftUnavailableLocalEditable
            val draft = answerDraftApi.load(destination.questionId)
            currentCoroutineContext().ensureActive()
            if (account.client !== accountClient) return@AccountLaunchedEffect
            val remoteHtml = answerEditorHtml(
                draft["editable_content"]?.jsonPrimitive?.contentOrNull,
                draft["content"]?.jsonPrimitive?.contentOrNull,
            )
            remoteSettings = draft["settings"] as? JsonObject
            val remote = AnswerDraft(
                body = if (editor.richMode) remoteHtml else zhihuHtmlToEditorMarkdown(remoteHtml),
                tocEnabled = remoteSettings?.get("table_of_contents_enabled")?.jsonPrimitive?.booleanOrNull ?: false,
            )
            if (!hasContent) {
                editor.tocEnabled = remote.tocEnabled
                if (remoteHtml.isNotBlank()) {
                    if (editor.richMode) {
                        richEditor.loadHtml(remoteHtml)
                    } else {
                        content.edit {
                            replace(0, length, remote.body)
                            selection = TextRange.Zero
                        }
                    }
                    draftSaveStatus = { ContentStrings.cloudDraftRestored }
                } else {
                    draftSaveStatus = { ContentStrings.cloudDraftLoaded }
                }
            }
            if (!hasContent) {
                existingAnswerId?.let { answerId ->
                    failureMessage = ContentStrings::existingAnswerLoadFailedRetry
                    val answer = fetchZhihuContentDetail(Article(type = ArticleType.Answer, id = answerId)) { url, include ->
                        environment.fetchJson(url, include)
                    } as? DataHolder.Answer
                    if (answer == null || answer.id != answerId || answer.question.id != destination.questionId) {
                        throw DisplayFailure { DomainStrings.invalidResponse }
                    }
                    currentCoroutineContext().ensureActive()
                    if (account.client !== accountClient) return@AccountLaunchedEffect
                    if (!hasContent) {
                        val answerHtml = answerEditorHtml(answer.editableContent, answer.content)
                        editor.tocEnabled = answer.settings?.tableOfContents?.enabled ?: false
                        if (editor.richMode) {
                            richEditor.loadHtml(answerHtml)
                        } else {
                            content.edit {
                                replace(0, length, zhihuHtmlToEditorMarkdown(answerHtml))
                                selection = TextRange.Zero
                            }
                        }
                    }
                }
            }
            draftSync = AnswerDraftSync.loaded(editor.draft(), remote)
            if (draftSync == AnswerDraftSync.Conflict) draftSaveStatus = { ContentStrings.answerDraftConflict }
        } catch (error: kotlin.coroutines.cancellation.CancellationException) {
            throw error
        } catch (error: Exception) {
            if (account.client !== accountClient) return@AccountLaunchedEffect
            draftSync = AnswerDraftSync.Unavailable
            // 只保留可安全展示的原因，避免在页面状态里保存草稿正文或请求信息。
            val status = (error as? HttpStatusException)?.status?.value
            val detail = (error as? DisplayFailure)?.displayMessage
            draftSaveStatus = {
                val message = failureMessage()
                when {
                    status != null -> "$message (HTTP $status)"
                    detail != null -> "$message\n${detail()}"
                    else -> message
                }
            }
        }
    }

    LaunchedEffect(draftKey, accountClient) {
        snapshotFlow {
            if (draftSync is AnswerDraftSync.Ready && editorAvailable && !isUploadingImage && hasContent) editor.draft() else null
        }.debounce(8_000).collect { draft ->
            if (draft == null) return@collect
            // 慢请求期间允许继续输入。等上次写入结束，仍是当前版本才接着保存。
            snapshotFlow { submission }.first { it == null }
            if (draft == editor.draft()) submitAnswer(AnswerSubmission.AutoSave)
        }
    }

    LaunchedEffect(draftKey, accountClient) {
        snapshotFlow { Triple(content.text.toString(), richEditor.html, editor.richMode to editor.tocEnabled) }
            .collect { if (account.client === accountClient) persistDraft() }
    }

    val isSubmitting = submission != null
    val blockEditing = isSubmitting && submission != AnswerSubmission.AutoSave
    AppScaffold(
        sampleContent = !editor.richMode,
        topBar = {
            WriteAnswerTopBar(
                isDetecting = draftSync == AnswerDraftSync.Loading,
                existingAnswerId = existingAnswerId,
                isSubmitting = blockEditing,
                publishEnabled = draftSync.canSubmit && !isSubmitting && !isUploadingImage && editorAvailable && hasContent,
                onBack = {
                    persistDraft()
                    navigator.onNavigateBack()
                },
                onShowSettings = { showSettingsSheet = true },
                onPublish = { submitAnswer(AnswerSubmission.Publish) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .imePadding()
                .testTag("write_answer_page")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space12),
        ) {
            destination.questionTitle.takeIf(String::isNotBlank)?.let { questionTitle ->
                WriteAnswerQuestionSection(questionTitle = questionTitle)
            }
            WriteAnswerModeSelector(
                richMode = editor.richMode,
                onModeChange = { index ->
                    val nextRich = index == 0
                    if (nextRich != editor.richMode && !isEditorConverting) {
                        coroutineScope.launch {
                            isEditorConverting = true
                            try {
                                if (!convertEditorContent(content, richEditor, nextRich) { account.client === accountClient }) return@launch
                                editor.richMode = nextRich
                                persistDraft()
                            } catch (error: kotlin.coroutines.cancellation.CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                if (account.client !== accountClient) return@launch
                                errorDialogMessage = buildWriteOperationErrorMessage(ContentStrings.editorModeSwitchFailed, error)
                            } finally {
                                isEditorConverting = false
                            }
                        }
                    }
                },
                enabled = !isSubmitting && !isUploadingImage && editorAvailable,
            )
            WriteAnswerEditorSection(
                draftSaveStatus = if (submission == AnswerSubmission.AutoSave) ContentStrings.savingDraft else draftSaveStatus(),
                initialContentLoaded = draftSync.canSubmit,
                isDetecting = draftSync == AnswerDraftSync.Loading,
                richMode = editor.richMode,
                richEditor = richEditor,
                content = content,
                isSubmitting = blockEditing,
                isEditorConverting = isEditorConverting,
                onRetryDraftLoad = { draftLoadAttempt++ },
            )
            WriteAnswerActionToolbar(
                isSubmitting = isSubmitting,
                hasContent = hasContent,
                editorAvailable = editorAvailable,
                isUploadingImage = isUploadingImage,
                initialContentLoaded = draftSync.canSubmit,
                onShowPreview = ::showPreview,
                onInsertImage = { launchImagePicker.launch() },
                onSaveDraft = { submitAnswer(AnswerSubmission.Save) },
            )
        }
    }

    pendingOverwrite?.let { action ->
        AppDialog(
            title = ContentStrings.replaceCloudDraft,
            summary = ContentStrings.replaceCloudDraftDescription,
            confirmText = if (action == AnswerSubmission.Publish) ContentStrings.replaceAndPublish else ContentStrings.replaceAndSave,
            dismissText = ContentStrings.cancel,
            destructive = true,
            onDismissRequest = { pendingOverwrite = null },
            onConfirm = {
                pendingOverwrite = null
                submitAnswer(action, overwriteConfirmed = true)
            },
        )
    }

    if (showSettingsSheet) {
        WriteAnswerSettingsSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = settingsSheetState,
            tocEnabled = editor.tocEnabled,
            onTocEnabledChange = { editor.tocEnabled = it },
        )
    }

    if (showPreviewSheet) {
        WriteContentPreviewSheet(
            sheetState = previewSheetState,
            useWebView = previewUseWebView,
            isLoading = isPreviewLoading,
            html = previewHtml,
            markdown = previewMarkdown,
            onDismissRequest = {
                showPreviewSheet = false
                isPreviewLoading = false
            },
        )
    }

    WriteOperationErrorDialog(
        message = errorDialogMessage,
        onDismissRequest = { errorDialogMessage = null },
        onCopy = { message ->
            copyToClipboard("write-answer-error", message) { userMessages.showShortMessage(ContentStrings.errorCopied) }
        },
    )
}
