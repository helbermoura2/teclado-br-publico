package com.wasimaster.wmkeyboard.core.layout

import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import org.junit.Assert.assertTrue
import org.junit.Test

class HbxNextEditingTest {
    @Test
    fun editingPadExposesSelectionClipboardAndArrowActions() {
        val actions = BuiltInPanelLayouts.TEXT_EDIT.grid.rows
            .flatten()
            .mapNotNull { key -> (key.action as? KeyAction.Edit)?.op }
            .toSet()

        assertTrue(
            actions.containsAll(
                setOf(
                    TextEditAction.SELECT_ALL,
                    TextEditAction.SELECT,
                    TextEditAction.COPY,
                    TextEditAction.PASTE,
                    TextEditAction.CUT,
                    TextEditAction.LEFT,
                    TextEditAction.RIGHT,
                    TextEditAction.UP,
                    TextEditAction.DOWN,
                    TextEditAction.DOC_START,
                    TextEditAction.DOC_END,
                ),
            ),
        )
    }
}
