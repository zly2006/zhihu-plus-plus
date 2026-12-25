@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package me.zly2006.markdown.renderer.selection.androidx

import androidx.compose.foundation.text.selection.Selectable
import androidx.compose.foundation.text.selection.SelectionLayoutBuilder
import me.zly2006.markdown.renderer.selection.DocumentOrderedSelectable

internal actual val MarkdownSelectionManager.skipMarkdownCopyKeyEvent: Boolean
    get() = false

internal actual val isNewMarkdownContextMenuSupported: Boolean = false

internal actual fun createMarkdownSelectableAdapter(
    selectable: Selectable,
    orderedSelectable: DocumentOrderedSelectable,
): MarkdownSelectable = object : MarkdownSelectableAdapter(selectable, orderedSelectable) {
    override fun appendSelectableInfoToBuilder(builder: SelectionLayoutBuilder) {
        this.selectable.appendSelectableInfoToBuilder(builder)
    }
}

internal actual fun MarkdownSelectable.appendToSelectionLayout(
    builder: SelectionLayoutBuilder,
    isLast: Boolean,
) {
    appendSelectableInfoToBuilder(builder)
}
