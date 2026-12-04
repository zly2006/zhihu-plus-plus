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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.rememberTextMeasurer
import com.github.zly2006.zhihu.account.BrowserBusinessRequestRejected
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.editor.ArticleEditorDraft
import com.github.zly2006.zhihu.editor.ZhihuArticleDraftApi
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
import com.github.zly2006.zhihu.navigation.WriteArticle
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDialog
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
import com.github.zly2006.zhihu.util.HttpStatusException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

const val WRITE_ARTICLE_BACK_BUTTON_TAG = "write_article_back_button"
const val WRITE_ARTICLE_TITLE_TAG = "write_article_title"
const val WRITE_ARTICLE_CONTENT_TAG = "write_article_content"
const val WRITE_ARTICLE_PREVIEW_TAG = "write_article_preview"
const val WRITE_ARTICLE_IMAGE_TAG = "write_article_image"
const val WRITE_ARTICLE_SAVE_TAG = "write_article_save"
const val WRITE_ARTICLE_PUBLISH_TAG = "write_article_publish"

@Serializable
private data class LocalArticleDraft(
    val title: String = "",
    val markdown: String = "",
    val articleId: Long? = null,
    val html: String = "",
    val richMode: Boolean = true,
    val browserCreateUncertain: Boolean = false,
)

@OptIn(FlowPreview::class)
@Composable
fun WriteArticleScreen(destination: WriteArticle) {
    val navigator = LocalNavigator.current
    val userMessages = rememberUserMessageSink()
    val coroutineScope = rememberAccountCoroutineScope()
    val environment = rememberPageEnvironment(false)
    val account = rememberZhihuAccountStore()
    val accountClient = account.client
    val articleDraftApi = remember(accountClient) { ZhihuArticleDraftApi(accountClient) }
    val settings = rememberSettingsStore()
    val clipboard = rememberPlainTextClipboard()
    val draftKey = "creation.article.${account.session.profile?.id.orEmpty()}.draft"
    val initialDraft = remember(draftKey) {
        runCatching {
            ZhihuJson.json.decodeFromString<LocalArticleDraft>(settings.getString(draftKey, ""))
        }.getOrDefault(LocalArticleDraft())
    }
    val title = key(draftKey) { rememberTextFieldState(initialDraft.title) }
    val content = remember(draftKey) {
        TextFieldState(
            initialText = if (!isRichEditorSupported && initialDraft.richMode && initialDraft.html.isNotBlank()) {
                zhihuHtmlToEditorMarkdown(initialDraft.html)
            } else {
                initialDraft.markdown
            },
            initialSelection = TextRange.Zero,
        )
    }
    var articleId by remember(draftKey) { mutableStateOf(initialDraft.articleId) }
    var browserCreateUncertain by remember(draftKey) { mutableStateOf(initialDraft.browserCreateUncertain) }
    var confirmNewDraft by remember(draftKey) { mutableStateOf(false) }
    var richMode by remember(draftKey) {
        mutableStateOf(isRichEditorSupported && initialDraft.richMode && (initialDraft.html.isNotBlank() || initialDraft.markdown.isBlank()))
    }
    val richEditor = remember(draftKey) { RichEditorState(initialDraft.html) }
    var isEditorConverting by remember(accountClient) { mutableStateOf(false) }
    val hasContent by remember(draftKey) { derivedStateOf { if (richMode) richEditor.hasContent else content.text.toString().isNotBlank() } }
    val editorAvailable by remember(draftKey) { derivedStateOf { !isEditorConverting && (!richMode || richEditor.isReady) } }
    var isSaving by remember(accountClient) { mutableStateOf(false) }
    var isSubmitting by remember(accountClient) { mutableStateOf(false) }
    var isUploadingImage by remember(accountClient) { mutableStateOf(false) }
    var errorMessage by remember(accountClient) { mutableStateOf<(() -> String)?>(null) }
    var saveStatus by remember(accountClient) { mutableStateOf<() -> String>({ ContentStrings.draftSavedLocally }) }
    var lastSaved by remember(draftKey) { mutableStateOf<Pair<String, String>?>(null) }
    var showPreview by remember(accountClient) { mutableStateOf(false) }
    var previewMarkdown by remember(accountClient) { mutableStateOf("") }
    var previewHtml by remember(accountClient) { mutableStateOf<String?>(null) }
    val previewSheetState = rememberAppBottomSheetState(skipPartiallyExpanded = true)
    val saveMutex = remember(accountClient) { Mutex() }
    var draftPublished by remember(draftKey) { mutableStateOf(false) }

    fun persistDraft() {
        if (draftPublished) return
        val draft = LocalArticleDraft(title.text.toString(), content.text.toString(), articleId, richEditor.html, richMode, browserCreateUncertain)
        if (draft == initialDraft && settings.getStringOrNull(draftKey) == null) return
        settings.putString(draftKey, ZhihuJson.json.encodeToString(draft))
    }

    /** 退出或切换账号时仍写入原草稿键，不依赖下一次状态流调度。 */
    DisposableEffect(draftKey, accountClient) {
        onDispose { persistDraft() }
    }

    suspend fun submit(publish: Boolean, silent: Boolean = false) {
        saveMutex.withLock {
            if (isSubmitting || isUploadingImage || !editorAvailable) return@withLock
            if (account.isBrowserPlatform && browserCreateUncertain && articleId == null) {
                persistDraft()
                saveStatus = { ContentStrings.articleCreateUncertain }
                if (!silent) errorMessage = { ContentStrings.articleCreateUncertain }
                return@withLock
            }
            val currentContent = if (richMode) richEditor.html else content.text.toString()
            val snapshot = title.text.toString() to currentContent
            if (publish && snapshot.first.isBlank()) {
                userMessages.showShortMessage(ContentStrings.articleTitleRequired)
                return@withLock
            }
            if (silent && snapshot == lastSaved) return@withLock
            if (account.client !== accountClient) return@withLock
            persistDraft()
            if (accountClient.load().cookies["z_c0"].isNullOrBlank()) {
                if (!silent) errorMessage = { ContentStrings.articleSaveLoginRequired }
                return@withLock
            }
            isSaving = !publish
            isSubmitting = publish
            saveStatus = { if (publish) ContentStrings.publishing else ContentStrings.savingDraft }
            try {
                val html = if (richMode) richEditor.snapshotHtml() else compileMdToZhihuHtml(snapshot.second)
                val hasBody = writeArticleScreenHasBody(html)
                if (!hasBody && (publish || snapshot.first.isBlank())) {
                    saveStatus = { ContentStrings.draftSavedLocally }
                    if (publish) userMessages.showShortMessage(ContentStrings.articleEmpty)
                    return@withLock
                }
                currentCoroutineContext().ensureActive()
                if (account.client !== accountClient) return@withLock
                /** 草稿结果回写到发布之间仍持有原账号操作范围，避免关联身份切换插入。 */
                accountClient.withAuthenticatedClient { _, _ ->
                    val currentId = articleId
                    if (account.isBrowserPlatform && currentId == null) {
                        // 请求发出前持久化，关闭页面、取消和断网都不会让下一次自动保存重复新建。
                        browserCreateUncertain = true
                        persistDraft()
                    }
                    val saved = if (currentId != null && snapshot == lastSaved && publish) {
                        ArticleEditorDraft(currentId, snapshot.first, html)
                    } else {
                        articleDraftApi.save(snapshot.first, html, currentId)
                    }
                    currentCoroutineContext().ensureActive()
                    if (account.client !== accountClient) return@withAuthenticatedClient
                    articleId = saved.id
                    browserCreateUncertain = false
                    lastSaved = snapshot.first to if (richMode) html else snapshot.second
                    persistDraft()
                    saveStatus = { ContentStrings.draftSaved }
                    if (!publish) {
                        if (!silent) userMessages.showShortMessage(ContentStrings.draftSavedConfirmation)
                    } else {
                        val published = articleDraftApi.publish(snapshot.first, html, saved.id)
                        currentCoroutineContext().ensureActive()
                        if (account.client !== accountClient) return@withAuthenticatedClient
                        draftPublished = true
                        settings.remove(draftKey)
                        userMessages.showShortMessage(ContentStrings.articlePublished)
                        navigator.onNavigateBack()
                        navigator.onNavigate(Article(title = snapshot.first, type = ArticleType.Article, id = published.id))
                    }
                }
            } catch (error: kotlin.coroutines.cancellation.CancellationException) {
                throw error
            } catch (error: Exception) {
                if (account.client !== accountClient) return@withLock
                if (account.isBrowserPlatform && articleId == null) {
                    if (error is BrowserBusinessRequestRejected || error is HttpStatusException && error.status.value in 400..499) {
                        browserCreateUncertain = false
                    }
                    persistDraft()
                }
                saveStatus = if (browserCreateUncertain) {
                    { ContentStrings.articleCreateUncertain }
                } else {
                    { ContentStrings.cloudSaveFailedLocalKept }
                }
                if (!silent || publish) {
                    errorMessage = {
                        buildWriteOperationErrorMessage(if (publish) ContentStrings.articlePublishFailed else ContentStrings.articleDraftSaveFailed, error)
                    }
                }
            } finally {
                isSaving = false
                isSubmitting = false
            }
        }
    }

    AccountLaunchedEffect(draftKey, accountClient) {
        snapshotFlow { Triple(title.text.toString(), if (richMode) richEditor.html else content.text.toString(), editorAvailable && !isUploadingImage) }
            .debounce(3_000)
            .collect { snapshot ->
                if (snapshot.third && (snapshot.first.isNotBlank() || hasContent)) submit(publish = false, silent = true)
            }
    }

    LaunchedEffect(draftKey, accountClient) {
        snapshotFlow { LocalArticleDraft(title.text.toString(), content.text.toString(), articleId, richEditor.html, richMode, browserCreateUncertain) }
            .collect { if (account.client === accountClient) persistDraft() }
    }

    val picker = if (isImagePickerSupported) {
        rememberImagePickerLauncher { picked ->
            if (account.client !== accountClient || isSubmitting || isSaving || isUploadingImage) return@rememberImagePickerLauncher
            isUploadingImage = true
            coroutineScope.launch {
                try {
                    val image = uploadZhihuImage(environment, picked.bytes, picked.mimeType, picked.fileName, ZhihuImageUploadSource.Article)
                    currentCoroutineContext().ensureActive()
                    if (account.client !== accountClient) return@launch
                    val snippet = writeArticleScreenImageSnippet(image)
                    if (richMode) {
                        richEditor.insertImage(image.url, image.rawWidth, image.rawHeight)
                    } else {
                        content.edit { replaceSelection(snippet, cursorOffsetInInsert = snippet.length) }
                    }
                    persistDraft()
                } catch (error: kotlin.coroutines.cancellation.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (account.client !== accountClient) return@launch
                    errorMessage = { buildWriteOperationErrorMessage(ContentStrings.insertImageFailed, error) }
                } finally {
                    isUploadingImage = false
                }
            }
        }
    } else {
        null
    }

    if (confirmNewDraft) {
        AppDialog(
            title = ContentStrings.articleCreateUncertainTitle,
            summary = ContentStrings.articleCreateUncertainSummary,
            confirmText = ContentStrings.articleCreateUncertainConfirm,
            confirmEnabled = !isSaving && !isSubmitting,
            dismissText = ContentStrings.articleCreateUncertainKeepPaused,
            onDismissRequest = { confirmNewDraft = false },
            onConfirm = {
                if (!isSaving && !isSubmitting) {
                    browserCreateUncertain = false
                    confirmNewDraft = false
                    persistDraft()
                    saveStatus = { ContentStrings.draftSavedLocally }
                }
            },
        )
    }
    AppScaffold(
        sampleContent = !richMode,
        topBar = {
            val textMeasurer = rememberTextMeasurer()
            WriteArticleScreenTopBar(
                textMeasurer = textMeasurer,
                isSubmitting = isSubmitting,
                publishEnabled = !isSubmitting && !isSaving && !isUploadingImage && editorAvailable && title.text.isNotBlank() && hasContent,
                onBack = {
                    persistDraft()
                    navigator.onNavigateBack()
                },
                onPublish = { coroutineScope.launch { submit(publish = true) } },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .testTag("write_article_page")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space12),
        ) {
            if (browserCreateUncertain && articleId == null) {
                AppButton(
                    ContentStrings.articleCreateUncertainAction,
                    enabled = !isSaving && !isSubmitting,
                    onClick = { if (!isSaving && !isSubmitting) confirmNewDraft = true },
                )
            }
            WriteArticleScreenEditor(
                title = title,
                richMode = richMode,
                isSubmitting = isSubmitting,
                isSaving = isSaving,
                isUploadingImage = isUploadingImage,
                editorAvailable = editorAvailable,
                hasContent = hasContent,
                saveStatus = saveStatus(),
                content = content,
                richEditor = richEditor,
                isEditorConverting = isEditorConverting,
                onModeSelect = { index ->
                    val nextRich = index == 0
                    if (nextRich != richMode && !isEditorConverting && !isSaving && !isSubmitting) {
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
                                persistDraft()
                            } catch (error: kotlin.coroutines.cancellation.CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                if (account.client !== accountClient) return@launch
                                errorMessage = { buildWriteOperationErrorMessage(ContentStrings.editorModeSwitchFailed, error) }
                            } finally {
                                isEditorConverting = false
                            }
                        }
                    }
                },
                onPreview = {
                    coroutineScope.launch {
                        try {
                            val html = if (richMode) richEditor.snapshotHtml() else null
                            if (account.client !== accountClient) return@launch
                            previewHtml = html
                            previewMarkdown = content.text.toString()
                            showPreview = true
                        } catch (error: kotlin.coroutines.cancellation.CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            if (account.client !== accountClient) return@launch
                            errorMessage = { buildWriteOperationErrorMessage(ContentStrings.previewFailed, error) }
                        }
                    }
                },
                onImage = { picker?.launch() },
                onSave = { coroutineScope.launch { submit(publish = false) } },
            )
        }
    }
    if (showPreview) {
        WriteContentPreviewSheet(
            sheetState = previewSheetState,
            useWebView = false,
            isLoading = false,
            html = previewHtml,
            markdown = previewMarkdown,
            onDismissRequest = { showPreview = false },
        )
    }
    WriteOperationErrorDialog(
        message = errorMessage?.invoke(),
        onDismissRequest = { errorMessage = null },
        onCopy = { clipboard("write-article-error", it) },
    )
}
