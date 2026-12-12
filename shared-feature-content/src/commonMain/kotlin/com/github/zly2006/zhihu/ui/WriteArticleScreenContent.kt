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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppSegmentedControl
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.AppTextField
import com.github.zly2006.zhihu.ui.components.RichEditorState
import com.github.zly2006.zhihu.ui.components.WriteContentMarkdownEditor
import com.github.zly2006.zhihu.ui.components.WriteContentRichEditor

@Composable
internal fun ColumnScope.WriteArticleScreenEditor(
    title: TextFieldState,
    richMode: Boolean,
    isSubmitting: Boolean,
    isSaving: Boolean,
    isUploadingImage: Boolean,
    editorAvailable: Boolean,
    hasContent: Boolean,
    saveStatus: String,
    content: TextFieldState,
    richEditor: RichEditorState,
    isEditorConverting: Boolean,
    onModeSelect: (Int) -> Unit,
    onPreview: () -> Unit,
    onImage: () -> Unit,
    onSave: () -> Unit,
) {
    AppTextField(
        state = title,
        placeholder = ContentStrings.articleTitle,
        labelText = ContentStrings.title,
        enabled = !isSubmitting,
        modifier = Modifier.fillMaxWidth().testTag(WRITE_ARTICLE_TITLE_TAG),
    )
    AppSegmentedControl(
        options = listOf(ContentStrings.richText, "Markdown"),
        selectedIndex = if (richMode) 0 else 1,
        onSelect = onModeSelect,
        enabled = !isSubmitting && !isSaving && !isUploadingImage && editorAvailable,
        modifier = Modifier.fillMaxWidth().padding(top = AppDimens.Space12),
    )
    Text(
        saveStatus,
        modifier = Modifier
            .padding(vertical = AppDimens.Space12)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (richMode) {
        WriteContentRichEditor(
            state = richEditor,
            placeholder = ContentStrings.startWriting,
            enabled = !isSubmitting && !isEditorConverting,
            modifier = Modifier.testTag(WRITE_ARTICLE_CONTENT_TAG),
        )
    } else {
        WriteContentMarkdownEditor(
            state = content,
            placeholder = ContentStrings.startWriting,
            contentTag = WRITE_ARTICLE_CONTENT_TAG,
            enabled = !isSubmitting && !isEditorConverting,
        )
    }
    Row(
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .padding(vertical = AppDimens.Space8)
            .testTag("write_article_action_toolbar"),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconButton(
            onClick = onPreview,
            enabled = hasContent && !isSubmitting && editorAvailable,
            modifier = Modifier.size(AppDimens.TouchTarget).testTag(WRITE_ARTICLE_PREVIEW_TAG),
        ) {
            AppIcon(Icons.Filled.Visibility, contentDescription = ContentStrings.preview)
        }
        AppIconButton(
            onClick = onImage,
            enabled = !isSubmitting && !isSaving && !isUploadingImage && editorAvailable,
            modifier = Modifier
                .size(AppDimens.TouchTarget)
                .testTag(WRITE_ARTICLE_IMAGE_TAG)
                .semantics { contentDescription = ContentStrings.insertImage },
        ) {
            if (isUploadingImage) {
                AppSpinner(modifier = Modifier, size = AppDimens.IconSizeCompact)
            } else {
                AppIcon(Icons.Filled.Image, contentDescription = ContentStrings.insertImage)
            }
        }
        AppTextButton(
            text = ContentStrings.draft,
            onClick = onSave,
            enabled = !isSubmitting && !isSaving && !isUploadingImage && editorAvailable,
            modifier = Modifier
                .widthIn(min = AppDimens.TouchTarget)
                .testTag(WRITE_ARTICLE_SAVE_TAG)
                .semantics { contentDescription = ContentStrings.saveDraft },
        )
    }
}
