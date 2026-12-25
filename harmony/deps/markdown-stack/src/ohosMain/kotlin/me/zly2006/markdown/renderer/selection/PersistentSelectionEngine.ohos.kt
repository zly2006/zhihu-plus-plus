@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package me.zly2006.markdown.renderer.selection

import androidx.compose.foundation.text.selection.Selectable
import androidx.compose.foundation.text.selection.SelectionLayoutBuilder
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import me.zly2006.markdown.renderer.selection.androidx.MarkdownSelectionContainer

@Composable
internal actual fun PersistentSelectionEngine(
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    MarkdownSelectionContainer(modifier, content)
}

internal actual fun createPersistentSelectable(
    delegate: Selectable,
    documentOrder: List<Int>,
): PersistentSelectable = object : PersistentSelectable(delegate, documentOrder) {
    override fun appendSelectableInfoToBuilder(builder: SelectionLayoutBuilder) {
        this.delegate?.appendSelectableInfoToBuilder(builder)
    }
}
