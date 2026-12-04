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
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import com.github.zly2006.zhihu.editor.UnknownImageFormatException
import com.github.zly2006.zhihu.editor.ZhihuAnswerDraftApi
import com.github.zly2006.zhihu.editor.ZhihuImageUploadSource
import com.github.zly2006.zhihu.editor.compileMdToZhihuHtml
import com.github.zly2006.zhihu.editor.isImagePickerSupported
import com.github.zly2006.zhihu.editor.rememberImagePickerLauncher
import com.github.zly2006.zhihu.editor.uploadZhihuImage
import com.github.zly2006.zhihu.editor.zhihuHtmlToEditorMarkdown
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.WriteAnswer
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.RichEditorState
import com.github.zly2006.zhihu.ui.components.WriteContentPreviewSheet
import com.github.zly2006.zhihu.ui.components.isRichEditorSupported
import com.github.zly2006.zhihu.ui.components.rememberAppBottomSheetState
import com.github.zly2006.zhihu.ui.components.replaceSelection
import com.github.zly2006.zhihu.ui.platform.rememberPlainTextClipboard
import com.github.zly2006.zhihu.ui.state.AccountLaunchedEffect
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.viewmodel.fetchContentDetail
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.debounce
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
    val draftKey = "creation.answer.${account.session.profile?.id.orEmpty()}.${destination.questionId}"
    val content = remember(draftKey) {
        val savedHtml = settings.getString("$draftKey.html", "")
        TextFieldState(
            initialText = if (!isRichEditorSupported && savedHtml.isNotBlank() && settings.getBoolean("$draftKey.rich", true)) {
                zhihuHtmlToEditorMarkdown(savedHtml)
            } else {
                settings.getString(draftKey, "")
            },
            initialSelection = TextRange.Zero,
        )
    }
    var tocEnabled by remember(draftKey) { mutableStateOf(settings.getBoolean("$draftKey.toc", false)) }
    var richMode by remember(draftKey) {
        mutableStateOf(
            isRichEditorSupported &&
                settings.getBoolean("$draftKey.rich", true) &&
                (settings.getString("$draftKey.html", "").isNotBlank() || content.text.toString().isBlank()),
        )
    }
    val richEditor = remember(draftKey) { RichEditorState(settings.getString("$draftKey.html", "")) }
    var isEditorConverting by remember(accountClient) { mutableStateOf(false) }
    val hasContent by remember(draftKey) { derivedStateOf { if (richMode) richEditor.hasContent else content.text.toString().isNotBlank() } }
    val editorAvailable by remember(draftKey) { derivedStateOf { !isEditorConverting && (!richMode || richEditor.isReady) } }
    var initialContentLoaded by remember(draftKey, accountClient) { mutableStateOf(false) }
    var draftLoadAttempt by remember(draftKey, accountClient) { mutableStateOf(0) }
    var lastAutoSavedText by remember(draftKey, accountClient) { mutableStateOf<Pair<String, Boolean>?>(null) }
    var remoteSettings by remember(draftKey, accountClient) { mutableStateOf<kotlinx.serialization.json.JsonObject?>(null) }
    var draftSaveStatus by remember(draftKey, accountClient) { mutableStateOf<() -> String>({ "" }) }
    var isSubmitting by remember(accountClient) { mutableStateOf(false) }
    var existingAnswerId by remember(accountClient) { mutableStateOf<Long?>(null) }
    var isDetecting by remember(accountClient) { mutableStateOf(false) }
    var isLoadingExistingAnswer by remember(accountClient) { mutableStateOf(false) }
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
        settings.putString(draftKey, content.text.toString())
        settings.putBoolean("$draftKey.toc", tocEnabled)
        settings.putBoolean("$draftKey.rich", richMode)
        if (richMode) settings.putString("$draftKey.html", richEditor.html)
    }

    /** 退出或切换账号时仍写入原草稿键，不依赖下一次状态流调度。 */
    DisposableEffect(draftKey, accountClient) {
        onDispose { persistDraft() }
    }

    suspend fun ensureAnswerId(): Long? {
        val cached = existingAnswerId
        if (cached != null) return cached
        if (account.client !== accountClient) throw kotlinx.coroutines.CancellationException("账号已切换")
        val answerId = answerDraftApi.existingAnswerId(destination.questionId)
        currentCoroutineContext().ensureActive()
        if (account.client !== accountClient) throw kotlinx.coroutines.CancellationException("账号已切换")
        existingAnswerId = answerId
        return answerId
    }

    fun showPreview() {
        if (isSubmitting || !hasContent) return
        if (richMode) {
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

    fun submitAnswer(publish: Boolean, silent: Boolean = false) {
        if (publish && !hasContent) {
            userMessages.showShortMessage(ContentStrings.contentEmpty)
            return
        }
        if (account.client !== accountClient || isSubmitting || isUploadingImage || !editorAvailable || !initialContentLoaded) return
        persistDraft()
        val snapshot = (if (richMode) richEditor.html else content.text.toString()) to tocEnabled
        isSubmitting = true
        coroutineScope.launch {
            runCatching {
                val html = if (richMode) richEditor.snapshotHtml() else compileMdToZhihuHtml(markdown = snapshot.first)
                currentCoroutineContext().ensureActive()
                if (account.client !== accountClient) throw kotlinx.coroutines.CancellationException("账号已切换")
                val answerId = ensureAnswerId()
                answerDraftApi.save(destination.questionId, answerId, html, snapshot.second, remoteSettings)
                currentCoroutineContext().ensureActive()
                if (account.client !== accountClient) throw kotlinx.coroutines.CancellationException("账号已切换")
                if (publish) {
                    answerDraftApi.publish(destination.questionId, answerId, html, snapshot.second)
                } else {
                    null
                }
            }.onSuccess { answerId ->
                currentCoroutineContext().ensureActive()
                if (account.client !== accountClient) return@onSuccess
                lastAutoSavedText = snapshot
                draftSaveStatus = { ContentStrings.draftSaved }
                if (publish) {
                    draftPublished = true
                    settings.remove(draftKey)
                    settings.remove("$draftKey.toc")
                    settings.remove("$draftKey.html")
                    settings.remove("$draftKey.rich")
                    userMessages.showShortMessage(ContentStrings.published)
                    navigator.onNavigateBack()
                    navigator.onNavigate(Article(type = ArticleType.Answer, id = answerId ?: return@onSuccess))
                } else if (!silent) {
                    userMessages.showShortMessage(ContentStrings.draftSavedConfirmation)
                }
            }.onFailure { e ->
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                if (account.client !== accountClient) return@onFailure
                draftSaveStatus = { ContentStrings.cloudSaveFailedLocalKept }
                if (!silent) {
                    errorDialogMessage = buildWriteOperationErrorMessage(
                        title = if (publish) ContentStrings.publishFailed else ContentStrings.draftSaveFailed,
                        throwable = e,
                    )
                }
            }
            isSubmitting = false
        }
    }

    val launchImagePicker = if (isImagePickerSupported) {
        rememberImagePickerLauncher { picked ->
            if (account.client !== accountClient || isSubmitting || isUploadingImage) return@rememberImagePickerLauncher
            isUploadingImage = true
            coroutineScope.launch {
                runCatching {
                    uploadZhihuImage(
                        environment,
                        picked.bytes,
                        picked.mimeType,
                        picked.fileName,
                        ZhihuImageUploadSource.Answer,
                    )
                }.onSuccess { uploaded ->
                    currentCoroutineContext().ensureActive()
                    if (account.client !== accountClient) return@onSuccess
                    val title = buildString {
                        append("zhimg:w=").append(uploaded.rawWidth)
                        append(";h=").append(uploaded.rawHeight)
                        uploaded.watermark?.let { append(";wm=").append(if (it) 1 else 0) }
                        if (uploaded.watermark == true) {
                            uploaded.watermarkUrl?.let { append(";wmsrc=").append(it) }
                        }
                    }
                    val alt = picked.fileName
                        ?.substringBeforeLast('.')
                        ?.takeIf { it.isNotBlank() }
                        .orEmpty()
                    val snippet = "![$alt](${uploaded.url} \"$title\")"
                    if (richMode) {
                        richEditor.insertImage(uploaded.url, uploaded.rawWidth, uploaded.rawHeight)
                    } else {
                        content.edit { replaceSelection(snippet, cursorOffsetInInsert = snippet.length) }
                    }
                    persistDraft()
                    userMessages.showShortMessage(ContentStrings.imageInserted)
                }.onFailure { e ->
                    if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                    if (account.client !== accountClient) return@onFailure
                    if (e is UnknownImageFormatException) {
                        userMessages.showShortMessage(e.message ?: ContentStrings.unsupportedImageFormat)
                    } else {
                        errorDialogMessage = buildWriteOperationErrorMessage(ContentStrings.insertImageFailed, e)
                    }
                }
                isUploadingImage = false
            }
        }
    } else {
        null
    }

    AccountLaunchedEffect(draftKey, accountClient, draftLoadAttempt) {
        if (account.client !== accountClient) return@AccountLaunchedEffect
        initialContentLoaded = false
        isDetecting = true
        try {
            existingAnswerId = ensureAnswerId()
            val draft = answerDraftApi.load(destination.questionId)
            currentCoroutineContext().ensureActive()
            if (account.client !== accountClient) return@AccountLaunchedEffect
            val remoteHtml = draft["editable_content"]?.jsonPrimitive?.contentOrNull
                ?: draft["content"]?.jsonPrimitive?.contentOrNull
            remoteSettings = draft["settings"] as? JsonObject
            lastAutoSavedText = (if (richMode) remoteHtml.orEmpty() else zhihuHtmlToEditorMarkdown(remoteHtml.orEmpty())) to
                (remoteSettings?.get("table_of_contents_enabled")?.jsonPrimitive?.booleanOrNull ?: false)
            if (!hasContent) {
                tocEnabled = remoteSettings?.get("table_of_contents_enabled")?.jsonPrimitive?.booleanOrNull ?: false
                if (!remoteHtml.isNullOrBlank()) {
                    if (richMode) {
                        richEditor.loadHtml(remoteHtml)
                    } else {
                        content.edit {
                            replace(0, length, zhihuHtmlToEditorMarkdown(remoteHtml))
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
                    isLoadingExistingAnswer = true
                    val answer = environment.fetchContentDetail(Article(type = ArticleType.Answer, id = answerId)) as? DataHolder.Answer
                        ?: error(ContentStrings.existingAnswerLoadFailedRetry)
                    currentCoroutineContext().ensureActive()
                    if (account.client !== accountClient) return@AccountLaunchedEffect
                    if (!hasContent) {
                        tocEnabled = answer.settings?.tableOfContents?.enabled ?: false
                        if (richMode) {
                            richEditor.loadHtml(answer.editableContent ?: answer.content)
                        } else {
                            content.edit {
                                replace(0, length, zhihuHtmlToEditorMarkdown(answer.editableContent ?: answer.content))
                                selection = TextRange.Zero
                            }
                        }
                    }
                }
            }
            initialContentLoaded = true
        } catch (error: kotlin.coroutines.cancellation.CancellationException) {
            throw error
        } catch (error: Exception) {
            if (account.client !== accountClient) return@AccountLaunchedEffect
            draftSaveStatus = { ContentStrings.cloudDraftUnavailableLocalEditable }
        } finally {
            isLoadingExistingAnswer = false
            isDetecting = false
        }
    }

    LaunchedEffect(draftKey, accountClient) {
        snapshotFlow { Triple(if (richMode) richEditor.html else content.text.toString(), tocEnabled, initialContentLoaded && editorAvailable && !isUploadingImage) }
            .debounce(8_000)
            .collect { (text, toc, loaded) ->
                val saved = lastAutoSavedText
                if (!loaded || text to toc == saved || (!hasContent && saved?.first?.isBlank() == true && toc == saved.second)) return@collect
                submitAnswer(publish = false, silent = true)
            }
    }

    LaunchedEffect(draftKey, accountClient) {
        snapshotFlow { Triple(content.text.toString(), richEditor.html, richMode to tocEnabled) }
            .collect { if (account.client === accountClient) persistDraft() }
    }

    AppScaffold(
        sampleContent = !richMode,
        topBar = {
            WriteAnswerTopBar(
                isDetecting = isDetecting,
                isLoadingExistingAnswer = isLoadingExistingAnswer,
                existingAnswerId = existingAnswerId,
                isSubmitting = isSubmitting,
                publishEnabled = initialContentLoaded && !isSubmitting && !isUploadingImage && editorAvailable && hasContent,
                onBack = {
                    persistDraft()
                    navigator.onNavigateBack()
                },
                onShowSettings = { showSettingsSheet = true },
                onPublish = { submitAnswer(publish = true) },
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
            if (isRichEditorSupported) {
                WriteAnswerModeSelector(
                    richMode = richMode,
                    onModeChange = { index ->
                        val nextRich = index == 0
                        if (nextRich != richMode && !isEditorConverting) {
                            coroutineScope.launch {
                                isEditorConverting = true
                                try {
                                    if (nextRich) {
                                        richEditor.loadHtml(compileMdToZhihuHtml(content.text.toString()))
                                    } else {
                                        val markdown = zhihuHtmlToEditorMarkdown(richEditor.snapshotHtml())
                                        if (account.client !== accountClient) return@launch
                                        content.edit {
                                            replace(0, length, markdown)
                                            selection = TextRange.Zero
                                        }
                                    }
                                    if (account.client !== accountClient) return@launch
                                    richMode = nextRich
                                    settings.putBoolean("$draftKey.rich", richMode)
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
            }
            WriteAnswerEditorSection(
                draftSaveStatus = draftSaveStatus(),
                initialContentLoaded = initialContentLoaded,
                isDetecting = isDetecting,
                richMode = richMode,
                richEditor = richEditor,
                content = content,
                isSubmitting = isSubmitting,
                isEditorConverting = isEditorConverting,
                onRetryDraftLoad = { draftLoadAttempt++ },
            )
            WriteAnswerActionToolbar(
                isSubmitting = isSubmitting,
                hasContent = hasContent,
                editorAvailable = editorAvailable,
                isUploadingImage = isUploadingImage,
                initialContentLoaded = initialContentLoaded,
                onShowPreview = ::showPreview,
                onInsertImage = { launchImagePicker?.launch() },
                onSaveDraft = { submitAnswer(publish = false) },
            )
        }
    }

    if (showSettingsSheet) {
        WriteAnswerSettingsSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = settingsSheetState,
            tocEnabled = tocEnabled,
            onTocEnabledChange = {
                tocEnabled = it
                settings.putBoolean("$draftKey.toc", it)
            },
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
            copyToClipboard("write-answer-error", message)
            userMessages.showShortMessage(ContentStrings.errorCopied)
        },
    )
}
