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
import androidx.compose.material3.Text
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
import com.github.zly2006.zhihu.account.BrowserBusinessRequestRejected
import com.github.zly2006.zhihu.editor.ArticleEditorDraft
import com.github.zly2006.zhihu.editor.ZhihuArticleDraftApi
import com.github.zly2006.zhihu.editor.ZhihuImageUploadSource
import com.github.zly2006.zhihu.editor.compileMdToZhihuHtml
import com.github.zly2006.zhihu.editor.rememberImagePickerLauncher
import com.github.zly2006.zhihu.editor.uploadZhihuImage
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
import com.github.zly2006.zhihu.ui.components.rememberAppBottomSheetState
import com.github.zly2006.zhihu.ui.platform.rememberPlainTextClipboard
import com.github.zly2006.zhihu.ui.state.AccountLaunchedEffect
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.util.HttpStatusException
import com.github.zly2006.zhihu.util.ZhihuRequestRejected
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val WRITE_ARTICLE_BACK_BUTTON_TAG = "write_article_back_button"
const val WRITE_ARTICLE_TITLE_TAG = "write_article_title"
const val WRITE_ARTICLE_CONTENT_TAG = "write_article_content"
const val WRITE_ARTICLE_PREVIEW_TAG = "write_article_preview"
const val WRITE_ARTICLE_IMAGE_TAG = "write_article_image"
const val WRITE_ARTICLE_SAVE_TAG = "write_article_save"
const val WRITE_ARTICLE_PUBLISH_TAG = "write_article_publish"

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
    val draftOwner = remember(accountClient) { account.accountsState.value.editorDraftOwner }
    val draftKey = "creation.article.$draftOwner.draft"
    val localDraft = remember(settings, draftKey) {
        LocalEditorDraft(settings, draftKey, LocalArticleDraft.serializer(), LocalArticleDraft())
    }
    val initialDraft = localDraft.initial
    val title = key(draftKey) { rememberTextFieldState(initialDraft.title) }
    val content = remember(draftKey) { TextFieldState(initialDraft.markdown, TextRange.Zero) }
    var articleId by remember(draftKey) { mutableStateOf(initialDraft.articleId) }
    var createUncertain by remember(draftKey) { mutableStateOf(initialDraft.browserCreateUncertain) }
    var confirmNewDraft by remember(draftKey) { mutableStateOf(false) }
    var richMode by remember(draftKey) {
        mutableStateOf(initialDraft.richMode && (initialDraft.html.isNotBlank() || initialDraft.markdown.isBlank()))
    }
    val richEditor = remember(draftKey) { RichEditorState(initialDraft.html) }
    var isEditorConverting by remember(accountClient) { mutableStateOf(false) }
    val hasContent by remember(draftKey) { derivedStateOf { if (richMode) richEditor.hasContent else content.text.toString().isNotBlank() } }
    val editorAvailable by remember(draftKey) { derivedStateOf { !isEditorConverting && (!richMode || richEditor.isReady) } }
    var isSaving by remember(accountClient) { mutableStateOf(false) }
    var isSubmitting by remember(accountClient) { mutableStateOf(false) }
    var isUploadingImage by remember(accountClient) { mutableStateOf(false) }
    var errorMessage by remember(accountClient) { mutableStateOf<(() -> String)?>(null) }
    var saveStatus by remember(draftKey, accountClient) { mutableStateOf<(() -> String)?>(null) }

    fun editorSnapshot() = title.text.toString() to if (richMode) richEditor.html else content.text.toString()

    // 打开本机稿不写云端。一次尝试只消费提交时的版本，手动重试不受此限制。
    var lastAttempt by remember(draftKey) { mutableStateOf(editorSnapshot()) }
    var lastSaved by remember(draftKey) { mutableStateOf<Pair<String, String>?>(null) }
    var showPreview by remember(accountClient) { mutableStateOf(false) }
    var previewMarkdown by remember(accountClient) { mutableStateOf("") }
    var previewHtml by remember(accountClient) { mutableStateOf<String?>(null) }
    val previewSheetState = rememberAppBottomSheetState(skipPartiallyExpanded = true)
    val saveMutex = remember(accountClient) { Mutex() }

    fun currentDraft() = LocalArticleDraft(title.text.toString(), content.text.toString(), articleId, richEditor.html, richMode, createUncertain)

    fun persistDraft() = localDraft.save(currentDraft())

    // 退出或切换账号时仍写入原草稿键，不依赖下一次状态流调度。
    DisposableEffect(draftKey, accountClient) {
        onDispose { persistDraft() }
    }

    suspend fun submit(publish: Boolean, silent: Boolean = false) {
        // 手动操作不在进行中的写入后排队，避免连点发布变成重复请求。自动保存仍可等待上次保存。
        if (isSubmitting || (!silent && isSaving)) return
        saveMutex.withLock {
            if (isUploadingImage || !editorAvailable) return@withLock
            if (createUncertain && articleId == null) {
                persistDraft()
                if (!silent) errorMessage = { ContentStrings.articleCreateUncertain }
                return@withLock
            }
            val snapshot = editorSnapshot()
            if (publish && snapshot.first.isBlank()) {
                userMessages.showShortMessage(ContentStrings.articleTitleRequired)
                return@withLock
            }
            if (silent && (snapshot == lastAttempt || snapshot == lastSaved)) return@withLock
            if (account.client !== accountClient) return@withLock
            persistDraft()
            if (accountClient.load().cookies["z_c0"].isNullOrBlank()) {
                if (!silent) errorMessage = { ContentStrings.articleSaveLoginRequired }
                return@withLock
            }
            lastAttempt = snapshot
            isSaving = !publish
            isSubmitting = publish
            saveStatus = { if (publish) ContentStrings.publishing else ContentStrings.savingDraft }
            try {
                val html = if (richMode) richEditor.snapshotHtml() else compileMdToZhihuHtml(snapshot.second)
                val hasBody = hasEditorBody(html)
                if (!hasBody && (publish || snapshot.first.isBlank())) {
                    saveStatus = null
                    if (publish) userMessages.showShortMessage(ContentStrings.articleEmpty)
                    return@withLock
                }
                currentCoroutineContext().ensureActive()
                if (account.client !== accountClient) return@withLock
                // 草稿结果回写到发布之间仍持有原账号操作范围，避免关联身份切换插入。
                accountClient.withAuthenticatedClient { _, _ ->
                    val currentId = articleId
                    if (currentId == null) {
                        // 请求发出前持久化，关闭页面、取消和断网都不会让下一次自动保存重复新建。
                        createUncertain = true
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
                    createUncertain = false
                    lastSaved = snapshot.first to if (richMode) html else snapshot.second
                    persistDraft()
                    val newerEdits = editorSnapshot() != lastSaved
                    saveStatus = if (newerEdits) null else ContentStrings::draftSaved
                    if (!publish) {
                        if (!silent && !newerEdits) userMessages.showShortMessage(ContentStrings.draftSavedConfirmation)
                    } else {
                        val published = articleDraftApi.publish(snapshot.first, html, saved.id)
                        currentCoroutineContext().ensureActive()
                        if (account.client !== accountClient) return@withAuthenticatedClient
                        localDraft.published()
                        userMessages.showShortMessage(ContentStrings.articlePublished)
                        navigator.onNavigateBack()
                        navigator.onNavigate(Article(title = snapshot.first, type = ArticleType.Article, id = published.id))
                    }
                }
            } catch (error: kotlin.coroutines.cancellation.CancellationException) {
                saveStatus = null
                throw error
            } catch (error: Exception) {
                if (account.client !== accountClient) return@withLock
                if (createUncertain && articleId == null) {
                    if (error is BrowserBusinessRequestRejected || error is ZhihuRequestRejected ||
                        (error is HttpStatusException && error.status.value in 400..499)
                    ) {
                        createUncertain = false
                    }
                    persistDraft()
                }
                saveStatus = if (localDraft.unreadable) ContentStrings::draftSaveFailed else ContentStrings::cloudSaveFailedLocalKept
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
        snapshotFlow { currentDraft() }
            .collect { if (account.client === accountClient) localDraft.save(it) }
    }

    val picker = key(draftKey, accountClient) {
        rememberImagePickerLauncher { selection ->
            if (account.client !== accountClient || isSubmitting || isSaving || isUploadingImage) return@rememberImagePickerLauncher
            isUploadingImage = true
            coroutineScope.launch {
                try {
                    val picked = selection.read()
                    val image = uploadZhihuImage(environment, picked.bytes, picked.mimeType, picked.fileName, ZhihuImageUploadSource.Article)
                    currentCoroutineContext().ensureActive()
                    if (account.client !== accountClient) return@launch
                    if (richMode) {
                        richEditor.insertImage(image.url, image.rawWidth, image.rawHeight)
                    } else {
                        content.insertUploadedImage(image)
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
                    createUncertain = false
                    lastAttempt = editorSnapshot()
                    confirmNewDraft = false
                    persistDraft()
                    saveStatus = null
                }
            },
        )
    }
    AppScaffold(
        sampleContent = !richMode,
        topBar = {
            CreationTopBar(
                title = ContentStrings.writeArticle,
                actionLabel = ContentStrings.publishing,
                backTag = WRITE_ARTICLE_BACK_BUTTON_TAG,
                onBack = {
                    persistDraft()
                    navigator.onNavigateBack()
                },
            ) {
                AppButton(
                    text = if (isSubmitting) ContentStrings.publishing else ContentStrings.publish,
                    enabled = !isSubmitting && !isSaving && !isUploadingImage && editorAvailable && title.text.isNotBlank() && hasContent,
                    onClick = { coroutineScope.launch { submit(publish = true) } },
                    modifier = Modifier.testTag(WRITE_ARTICLE_PUBLISH_TAG),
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
                .testTag("write_article_page")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space12),
        ) {
            val creationPaused = createUncertain && articleId == null && !isSubmitting && !isSaving
            if (creationPaused) {
                AppButton(
                    ContentStrings.articleCreateUncertainAction,
                    onClick = { confirmNewDraft = true },
                )
            }
            if (localDraft.unreadable) Text(ContentStrings.localDraftReadOnly)
            WriteArticleScreenEditor(
                title = title,
                richMode = richMode,
                isSubmitting = isSubmitting,
                isSaving = isSaving,
                isUploadingImage = isUploadingImage,
                editorAvailable = editorAvailable,
                hasContent = hasContent,
                saveStatus = if (creationPaused) {
                    ContentStrings.articleCreateUncertain
                } else {
                    saveStatus?.invoke() ?: if (localDraft.saved) ContentStrings.draftSavedLocally else ""
                },
                content = content,
                richEditor = richEditor,
                isEditorConverting = isEditorConverting,
                onModeSelect = { index ->
                    val nextRich = index == 0
                    if (nextRich != richMode && !isEditorConverting && !isSaving && !isSubmitting) {
                        coroutineScope.launch {
                            isEditorConverting = true
                            try {
                                if (!convertEditorContent(content, richEditor, nextRich) { account.client === accountClient }) return@launch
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
                onImage = { picker.launch() },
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
