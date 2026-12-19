# SPDX-License-Identifier: GPL-3.0-only
"""Samsung-style text shortcuts: short word + separator -> registered phrase."""


def apply(context):
    root, here, replace = context.root, context.here, context.replace
    # Expand before auto-correction so a registered shortcut always wins over
    # a dictionary guess. The phrase is committed directly (no suggestion span,
    # no history learning: a phrase is not a word), and LastComposedWord keeps
    # the typed short word, so backspace right after reverts the expansion
    # through the existing auto-correct revert path. Cursor in the middle of a
    # word never reaches here: handleSeparatorEvent resets that composition
    # first, and TextShortcuts refuses password/protected fields.
    replace('app/src/main/java/helium314/keyboard/latin/inputlogic/InputLogic.java',
        '        if (mWordComposer.isComposingWord()) {\n'
        '            if (settingsValues.mAutoCorrectEnabled && ! isInlineEmojiSearchAction()) {',
        '        if (mWordComposer.isComposingWord()) {\n'
        '            final String shortcutExpansion = isInlineEmojiSearchAction() ? null\n'
        '                    : helium314.keyboard.latin.ai.TextShortcuts.expansionFor(mLatinIME,\n'
        '                            mWordComposer.getTypedWord(), getCurrentInputEditorInfo());\n'
        '            if (shortcutExpansion != null) {\n'
        '                mConnection.commitText(shortcutExpansion, 1);\n'
        '                mLastComposedWord = mWordComposer.commitWord(\n'
        '                        LastComposedWord.COMMIT_TYPE_DECIDED_WORD, shortcutExpansion,\n'
        '                        shouldAvoidSendingCode ? LastComposedWord.NOT_A_SEPARATOR\n'
        '                                : StringUtils.newSingleCodePointString(codePoint),\n'
        '                        mConnection.getNgramContextFromNthPreviousWord(\n'
        '                                settingsValues.mSpacingAndPunctuations, 2));\n'
        '                inputTransaction.setDidAutoCorrect();\n'
        '            } else if (settingsValues.mAutoCorrectEnabled && ! isInlineEmojiSearchAction()) {')
    # Registration screen, reached from the writing settings like the
    # personal dictionary screen.
    manifest = root / 'app/src/main/AndroidManifest.xml'
    text = manifest.read_text()
    assert 'ShortcutsActivity' not in text
    text = text.replace(
        '        <!-- Services -->',
        '''        <activity android:name=".ai.ShortcutsActivity" android:exported="false"
                android:directBootAware="false" android:excludeFromRecents="true"
                android:theme="@android:style/Theme.Material.NoActionBar"/>
            <!-- Services -->''', 1)
    manifest.write_text(text)
