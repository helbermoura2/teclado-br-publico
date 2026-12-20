# SPDX-License-Identifier: GPL-3.0-only
"""Focused suggestions integration against the pinned upstream."""
import json
import shutil
from pathlib import Path

def apply(context):
    root, here, replace = context.root, context.here, context.replace
    # Instagram message composers may opt out of suggestions. Limit the workaround
    # to ordinary prose; keep password, address, filter and numeric fields untouched.
    replace('app/src/main/java/helium314/keyboard/compat/AppWorkarounds.kt',
        '    fun adjustInputType(inputType: Int, packageName: String?): Int {\n        return when (packageName) {',
        '    fun adjustInputType(inputType: Int, packageName: String?): Int {\n        if (packageName == "com.instagram.android"\n            && inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT) {\n            val variation = inputType and InputType.TYPE_MASK_VARIATION\n            if (variation == InputType.TYPE_TEXT_VARIATION_NORMAL\n                || variation == InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE\n                || variation == InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE\n                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT) {\n                return inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS.inv()\n            }\n        }\n        return when (packageName) {')
    # Native toolbar language switch, including all three icon styles.
    replace('app/src/main/java/helium314/keyboard/latin/utils/ToolbarUtils.kt',
        '    EMOJI -> KeyCode.EMOJI', '    LANGUAGE -> KeyCode.LANGUAGE_SWITCH\n    EMOJI -> KeyCode.EMOJI')
    replace('app/src/main/java/helium314/keyboard/latin/utils/ToolbarUtils.kt',
        '    PAGE_UP, PAGE_DOWN, FULL_LEFT, FULL_RIGHT, PAGE_START, PAGE_END\n}',
        '    PAGE_UP, PAGE_DOWN, FULL_LEFT, FULL_RIGHT, PAGE_START, PAGE_END, LANGUAGE\n}')
    for style, drawable in [('holo', 'sym_keyboard_language_switch'), ('lxx', 'sym_keyboard_language_switch_lxx'), ('rounded', 'sym_keyboard_language_switch_lxx')]:
        replace('app/src/main/java/helium314/keyboard/keyboard/internal/KeyboardIconsSet.kt',
            f'                    ToolbarKey.EMOJI -> R.drawable.sym_keyboard_smiley_{style}',
            f'                    ToolbarKey.LANGUAGE -> R.drawable.{drawable}\n                    ToolbarKey.EMOJI -> R.drawable.sym_keyboard_smiley_{style}')
    strings = root/'app/src/main/res/values/strings.xml'
    strings.write_text(strings.read_text().replace('</resources>', '<string name="language">Idiomas</string>\n</resources>'))
    # Keep the typed word visible so an unknown word can be saved explicitly.
    replace('app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripLayoutHelper.java',
        'settingsValues.mGestureFloatingPreviewTextEnabled, true);',
        'settingsValues.mGestureFloatingPreviewTextEnabled, suggestedWords.mInputStyle != SuggestedWords.INPUT_STYLE_TYPING);')
    # Explicit, user-triggered personal dictionary entry from a suggested word.
    strip = root/'app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripView.kt'
    text = strip.read_text()
    start = text.index('    private fun onLongClickSuggestion(wordView: TextView): Boolean {')
    end = text.index('    private fun showMoreSuggestions(): Boolean {', start)
    text = text[:start] + '''    private fun onLongClickSuggestion(wordView: TextView): Boolean {
            val index = wordView.tag as? Int ?: return false
            if (index < 0 || index >= suggestedWords.size()) return false
            val info = suggestedWords.getInfo(index)
            val word = info.mWord
            if (word.isEmpty()) return false
            helium314.keyboard.latin.SuggestionActions.show(context, wordView, word,
                { listener.pickSuggestionManually(info) },
                { helium314.keyboard.latin.PersonalWords.save(context, word, Settings.getValues().mLocale) },
                if (info.mSourceDict != Dictionary.DICTIONARY_USER_TYPED) Runnable { removeSuggestionByWord(word) } else null,
                { showMoreSuggestions() })
            return true
        }

    ''' + text[end:]
    text = text.replace('    private fun removeSuggestion(wordView: TextView) {\n        val word = wordView.text.toString()', '    private fun removeSuggestionByWord(word: String) {')
    strip.write_text(text)

    # A visible editor-word action remains available even when the typed token is absent
    # from native candidates (e.g. elongated informal spellings).
    shutil.copyfile(here/'overlay/PersonalWords.java', root/'app/src/main/java/helium314/keyboard/latin/PersonalWords.java')
    replace('app/src/main/res/layout/suggestions_strip.xml',
        '        <LinearLayout\n            android:id="@+id/pinned_keys"',
        '\n        <TextView android:id="@+id/teclado_add_word" android:layout_width="40dp" android:layout_height="match_parent" android:gravity="center" android:text="＋" android:textSize="26sp" android:contentDescription="Adicionar palavra ao dicionário" android:focusable="true" android:clickable="true"/>\n        <LinearLayout\n            android:id="@+id/pinned_keys"')
    replace('app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripView.kt',
        '        toolbarExpandKey.scaleX = (if (toolbarVisible && !locked) -1f else 1f) * direction',
        '        findViewById<TextView>(R.id.teclado_add_word).apply {\n            isVisible = !locked && !toolbarVisible && !Settings.getValues().mIncognitoModeEnabled\n            setTextColor(Settings.getValues().mColors.get(ColorType.KEY_TEXT))\n            setOnClickListener { listener.onCodeInput(-11051, 0, 0, false) }\n        }\n        toolbarExpandKey.scaleX = (if (toolbarVisible && !locked) -1f else 1f) * direction')
    replace('app/src/main/java/helium314/keyboard/latin/LatinIME.java',
        '    public void onEvent(@NonNull final Event event) {',
        '    public void onEvent(@NonNull final Event event) {\n        if (event.getKeyCode() == -11051) { PersonalWords.open(this, mInputView.findViewById(R.id.teclado_add_word)); return; }')

    # Focused typography and full-word popup are isolated from upstream touch logic.
    for helper in ('Typography.java', 'SuggestionActions.java'):
        shutil.copyfile(here/'overlay'/helper, root/'app/src/main/java/helium314/keyboard/latin'/helper)
    replace('app/src/main/java/helium314/keyboard/keyboard/KeyboardView.java',
        'paint.setTextSize(key.selectHintTextSize(params) * mFontSizeMultiplier);',
        'paint.setTextSize(key.selectHintTextSize(params) * helium314.keyboard.latin.Typography.symbolScale());')

    # Predictions must be invalidated when the local language model learns a word.
    # Otherwise an empty result cached before the phrase was learned survives the whole field session.
    replace('app/src/main/java/helium314/keyboard/latin/inputlogic/InputLogic.java',
        '        mDictionaryFacilitator.addToUserHistory(word, wasAutoCapitalized, ngramContext,\n                timeStampInSeconds, settingsValues.mBlockPotentiallyOffensive);',
        '        mDictionaryFacilitator.addToUserHistory(word, wasAutoCapitalized, ngramContext,\n                timeStampInSeconds, settingsValues.mBlockPotentiallyOffensive);\n        mSuggest.clearNextWordSuggestionsCache();')
    replace('app/src/main/java/helium314/keyboard/latin/Suggest.kt',
        'private val nextWordSuggestionsCache = HashMap<NgramContext, SuggestionResults>()',
        'private val nextWordSuggestionsCache = java.util.concurrent.ConcurrentHashMap<NgramContext, SuggestionResults>()')
    replace('app/src/main/java/helium314/keyboard/latin/Suggest.kt',
        '        nextWordSuggestionsCache[ngramContext] = newResults',
        '        if (!newResults.isEmpty()) nextWordSuggestionsCache[ngramContext] = newResults')


    # A toolbar opened by the user stays open until the next actual text input.
    replace('app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripView.kt',
        '    private var suggestedWords = SuggestedWords.getEmptyInstance()',
        '    private var toolbarManuallyExpanded = false\n    fun onKeyboardInput() { toolbarManuallyExpanded = false; if (Settings.getValues().mAutoHideToolbar && Settings.getValues().isSuggestionsEnabledPerUserSettings()) setToolbarVisibility(false) }\n    fun hideToolbarForSuggestions() { if (!toolbarManuallyExpanded) setToolbarVisibility(false) }\n    private var suggestedWords = SuggestedWords.getEmptyInstance()')
    replace('app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripView.kt',
        '        if (view === toolbarExpandKey) {\n            setToolbarVisibility(toolbarContainer.visibility != VISIBLE)',
        '        if (view === toolbarExpandKey) {\n            toolbarManuallyExpanded = toolbarContainer.visibility != VISIBLE\n            setToolbarVisibility(toolbarManuallyExpanded)')
    replace('app/src/main/java/helium314/keyboard/latin/LatinIME.java',
        '            if (currentSettingsValues.mAutoHideToolbar && !noSuggestionsFromDictionaries) {\n                mSuggestionStripView.setToolbarVisibility(false);',
        '            if (currentSettingsValues.mAutoHideToolbar && !noSuggestionsFromDictionaries) {\n                mSuggestionStripView.hideToolbarForSuggestions();')

    # Samsung-style strip while typing: the best correction takes the center
    # (bold), the typed word goes to the corner, other suggestions fill the
    # remaining slots. Upstream only centers the correction when it is already
    # confident enough to auto-correct; otherwise the typed word sits in the
    # center and the correction is pushed to the corner. The internal list is
    # untouched (index 0 = typed, index 1 = auto-correction candidate), so
    # space auto-correction, learning and touch handling keep upstream
    # semantics; only the visual placement changes.
    shutil.copyfile(here/'overlay/NeighborCorrections.java',
        root/'app/src/main/java/helium314/keyboard/latin/NeighborCorrections.java')
    helper = root/'app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripLayoutHelper.java'
    text = helper.read_text()
    # Bold the centered best correction even before auto-correct confidence.
    old = ('        final boolean isAutoCorrection = suggestedWords.mWillAutoCorrect\n'
           '                && indexInSuggestedWords == SuggestedWords.INDEX_OF_AUTO_CORRECTION;')
    assert text.count(old) == 1
    text = text.replace(old,
        '        final boolean isAutoCorrection = (suggestedWords.mWillAutoCorrect\n'
        '                || (suggestedWords.mInputStyle == SuggestedWords.INPUT_STYLE_TYPING\n'
        '                        && !suggestedWords.mTypedWordValid && suggestedWords.size() > 1))\n'
        '                && indexInSuggestedWords == SuggestedWords.INDEX_OF_AUTO_CORRECTION;')
    # Typing uses a dedicated placement that skips the duplicated typed word
    # upstream inserts at index 2, so the third slot shows a real suggestion
    # instead of repeating the typed word.
    old = ('    private int setupWordViewsAndReturnStartIndexOfMoreSuggestions(\n'
           '            final SuggestedWords suggestedWords, final int maxSuggestionInStrip) {')
    assert text.count(old) == 1
    typing_setup = '''    private int setupTypingWordViewsAndReturnStartIndexOfMoreSuggestions(
            final SuggestedWords suggestedWords, final int maxSuggestionInStrip) {
        for (int positionInStrip = 0; positionInStrip < maxSuggestionInStrip; ++positionInStrip) {
            final TextView wordView = mWordViews.get(positionInStrip);
            wordView.setText(null);
            wordView.setTag(null);
            if (SuggestionStripView.DEBUG_SUGGESTIONS) {
                mDebugInfoViews.get(positionInStrip).setText(null);
            }
        }
        final boolean centerBest = suggestedWords.size() > 1
                && (suggestedWords.mWillAutoCorrect || !suggestedWords.mTypedWordValid);
        final int centerIndex = centerBest ? SuggestedWords.INDEX_OF_AUTO_CORRECTION
                : SuggestedWords.INDEX_OF_TYPED_WORD;
        final ArrayList<Integer> order = new ArrayList<>();
        if (suggestedWords.size() > 0) order.add(centerIndex);
        if (suggestedWords.size() > 1) order.add(1 - centerIndex);
        for (int i = 2; i < suggestedWords.size(); i++) {
            if (suggestedWords.getInfo(i).isKindOf(SuggestedWordInfo.KIND_TYPED)) continue;
            order.add(i);
        }
        int count = 0;
        int lastShownIndex = -1;
        for (final int indexInSuggestedWords : order) {
            if (count >= maxSuggestionInStrip) break;
            final int offset = count == 0 ? 0 : (count % 2 == 1 ? -(count / 2 + 1) : count / 2);
            final int positionInStrip = mCenterPositionInStrip + offset;
            if (positionInStrip < 0 || positionInStrip >= maxSuggestionInStrip) continue;
            final TextView wordView = mWordViews.get(positionInStrip);
            wordView.setTag(indexInSuggestedWords);
            wordView.setText(getStyledSuggestedWord(suggestedWords, indexInSuggestedWords));
            wordView.setTextColor(getSuggestionTextColor(suggestedWords, indexInSuggestedWords));
            if (SuggestionStripView.DEBUG_SUGGESTIONS) {
                mDebugInfoViews.get(positionInStrip).setText(suggestedWords.getDebugString(indexInSuggestedWords));
            }
            lastShownIndex = Math.max(lastShownIndex, indexInSuggestedWords);
            count++;
        }
        return lastShownIndex + 1;
    }

'''
    text = text.replace(old, typing_setup + old + '\n'
        '        if (suggestedWords.mInputStyle == SuggestedWords.INPUT_STYLE_TYPING) {\n'
        '            return setupTypingWordViewsAndReturnStartIndexOfMoreSuggestions(\n'
        '                    suggestedWords, maxSuggestionInStrip);\n'
        '        }')
    helper.write_text(text)

    # Structural fallback for fast typing. The native engine never
    # auto-corrects a word containing a digit (wordComposer.hasDigits), so
    # "ex3mplo" got neither a suggestion nor a correction. Generate
    # dictionary-validated variants (digit -> letter below it, missing
    # accent, swapped letters, neighbouring key) and promote them to the
    # front. A unique variant is marked appropriate for auto-correction;
    # several variants are only suggested. Gated on isCorrectionEnabled, so
    # password/code fields and auto-correct-off keep upstream behaviour, and
    # on the typed word not being valid, so legitimate tokens stay intact.
    suggest = root/'app/src/main/java/helium314/keyboard/latin/Suggest.kt'
    text = suggest.read_text()
    old = ('        val firstOccurrenceOfTypedWordInSuggestions = SuggestedWordInfo.removeDupsAndTypedWord(capitalizedTypedWord, suggestionsContainer)\n'
           '        makeFirstTwoSuggestionsNonEmoji(suggestionsContainer)')
    assert text.count(old) == 1
    fallback = old + '''
        if (isCorrectionEnabled && capitalizedTypedWord.isNotEmpty()
                && !mDictionaryFacilitator.isValidSpellingWord(capitalizedTypedWord)) {
            val digitCandidates = NeighborCorrections.validVariants(
                NeighborCorrections.digitVariants(capitalizedTypedWord)
            ) { mDictionaryFacilitator.isValidSpellingWord(it) }
            val nativeIsWeak = suggestionsContainer.isEmpty()
                || suggestionsContainer.first().mScore < Settings.getValues().mScoreLimitForAutocorrect
                || !suggestionsContainer.first().isAppropriateForAutoCorrection()
            val fallbackCandidates = when {
                digitCandidates.isNotEmpty() -> digitCandidates
                !nativeIsWeak -> emptyList()
                else -> {
                    val accentCandidates = NeighborCorrections.validVariants(
                        NeighborCorrections.accentVariants(capitalizedTypedWord)
                    ) { mDictionaryFacilitator.isValidSpellingWord(it) }
                    if (accentCandidates.isNotEmpty()) accentCandidates else {
                        val transposedCandidates = NeighborCorrections.validVariants(
                            NeighborCorrections.transpositionVariants(capitalizedTypedWord)
                        ) { mDictionaryFacilitator.isValidSpellingWord(it) }
                        if (transposedCandidates.isNotEmpty()) transposedCandidates else {
                            val neighborCandidates = NeighborCorrections.validVariants(
                                NeighborCorrections.neighborSubstitutionVariants(capitalizedTypedWord)
                            ) { mDictionaryFacilitator.isValidSpellingWord(it) }
                            if (neighborCandidates.size == 1) neighborCandidates else emptyList()
                        }
                    }
                }
            }
            if (fallbackCandidates.isNotEmpty()) {
                val unique = fallbackCandidates.size == 1
                val existingSources = suggestionsContainer
                    .filter { it.mWord in fallbackCandidates }
                    .associate { it.mWord to it.mSourceDict }
                suggestionsContainer.removeAll { it.mWord in fallbackCandidates }
                fallbackCandidates.asReversed().forEach { candidate ->
                    suggestionsContainer.add(0, SuggestedWordInfo(candidate, "",
                        if (unique) 1200000 else 900000,
                        if (unique) SuggestedWordInfo.KIND_OOV_CORRECTION
                            or SuggestedWordInfo.KIND_FLAG_APPROPRIATE_FOR_AUTO_CORRECTION
                        else SuggestedWordInfo.KIND_CORRECTION,
                        existingSources[candidate] ?: Dictionary.DICTIONARY_USER_TYPED,
                        SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE))
                }
            }
        }'''
    text = text.replace(old, fallback)
    # A digit word may auto-correct only to our unique digit-neighbour
    # candidate; every other digit token keeps the upstream block.
    old = '            || wordComposer.hasDigits() // If the word is mostly caps, we never auto-correct because this is almost'
    assert text.count(old) == 1
    text = text.replace(old,
        '            || (wordComposer.hasDigits()\n'
        '                    && firstSuggestionInContainer?.isKindOf(SuggestedWordInfo.KIND_OOV_CORRECTION) != true)'
        ' // If the word is mostly caps, we never auto-correct because this is almost')
    # The engine may return no results at all for a digit word; the injected
    # candidate in the container is enough to evaluate auto-correction.
    old = '            || suggestionResults.isEmpty() // If the word has digits, we never auto-correct because it\'s likely the word'
    assert text.count(old) == 1
    text = text.replace(old,
        '            || (suggestionResults.isEmpty() && firstSuggestionInContainer == null)'
        ' // If the word has digits, we never auto-correct because it\'s likely the word')
    suggest.write_text(text)

    # Recorrection: moving the cursor back onto a typed word must recalculate
    # its suggestions (Samsung behaviour). Two upstream behaviours blocked
    # that for fast-typing errors:
    # 1. getTouchedWordRange split the word at a digit, so "Ex3mplo" was read
    #    as "mplo" and the strip showed mplo/molo/amplo. A digit inside a
    #    word is part of the composition for range purposes; legitimate
    #    digit tokens (s25, dates, codes) still get no structural candidate
    #    from NeighborCorrections, so they are not rewritten.
    string_utils = root/'app/src/main/java/helium314/keyboard/latin/common/StringUtils.kt'
    text = string_utils.read_text()
    old = ('private fun isPartOfCompositionForScript(codePoint: Int, spacingAndPunctuations: SpacingAndPunctuations, script: String) =\n'
           '    spacingAndPunctuations.isWordConnector(codePoint) // We always consider word connectors part of compositions.')
    assert text.count(old) == 1
    text = text.replace(old,
        'private fun isPartOfCompositionForScript(codePoint: Int, spacingAndPunctuations: SpacingAndPunctuations, script: String) =\n'
        '    Character.isDigit(codePoint) // A slipped digit inside a word ("Ex3mplo") must not split it.\n'
        '        || spacingAndPunctuations.isWordConnector(codePoint) // We always consider word connectors part of compositions.')
    string_utils.write_text(text)

    # 2. restartSuggestions reused the suggestion spans stored on the word
    #    when it was committed, so stale options survived a cursor move.
    #    Always recompute for the word under the cursor; the recomputation
    #    goes through Suggest, which includes the structural fallback above
    #    and the centre-best strip layout.
    input_logic = root/'app/src/main/java/helium314/keyboard/latin/inputlogic/InputLogic.java'
    text = input_logic.read_text()
    old = '        if (suggestions.size() <= 1) {'
    assert text.count(old) == 1
    text = text.replace(old,
        '        if (true) { // HBX: always recalculate for the word under the cursor, never reuse stale spans.')
    input_logic.write_text(text)

    # Portuguese emoji suggestion (beta.25): typing a related word offers
    # the emoji in the strip, after the best correction. Inserted at
    # container index 1 (final list index 2, third slot) with a plain
    # KIND_CORRECTION and no auto-correction flag, so space behaviour,
    # learning and the centre-best layout are untouched. Gated on the
    # user's suggest-emojis setting and on correction being enabled, so
    # password/code fields never see it.
    shutil.copyfile(here/'overlay/EmojiSuggestions.java',
        root/'app/src/main/java/helium314/keyboard/latin/EmojiSuggestions.java')
    suggest = root/'app/src/main/java/helium314/keyboard/latin/Suggest.kt'
    text = suggest.read_text()
    old = '        val (allowsToBeAutoCorrected, hasAutoCorrection) = shouldBeAutoCorrected('
    assert text.count(old) == 1
    emoji_block = '''        if (isCorrectionEnabled && Settings.getValues().mSuggestEmojis) {
            val emoji = EmojiSuggestions.forWord(capitalizedTypedWord)
            if (emoji != null && suggestionsContainer.none { it.mWord == emoji }) {
                val at = minOf(1, suggestionsContainer.size)
                suggestionsContainer.add(at, SuggestedWordInfo(emoji, "", 800000,
                    SuggestedWordInfo.KIND_CORRECTION,
                    Dictionary.DICTIONARY_USER_TYPED,
                    SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE))
            }
        }

'''
    text = text.replace(old, emoji_block + old)
    suggest.write_text(text)
