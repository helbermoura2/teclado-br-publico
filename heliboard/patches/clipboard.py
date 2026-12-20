# SPDX-License-Identifier: GPL-3.0-only
"""Beta.29 clipboard: suggestion once per copy/field; 12h history expiry.

Helber (20/12/2026): every space brought the copied-text suggestion back
into the strip, and he asked for the copy to stay about 12 hours and
then disappear. Upstream showed the suggestion on every beginning-of-
sentence prediction while the clip was under 3 minutes old (only the
close button or pasting set dontShowCurrentSuggestion), and retention
capped at 120 minutes or unlimited. Pinned items already never expire
in clearOldClips; that is preserved.
"""
import shutil


def apply(context):
    root, here, replace = context.root, context.here, context.replace
    manager = 'app/src/main/java/helium314/keyboard/latin/ClipboardHistoryManager.kt'

    # Pure policy class (unit-tested) next to the manager.
    shutil.copyfile(here / 'overlay/ClipboardSuggestionPolicy.java',
                    root / 'app/src/main/java/helium314/keyboard/latin/ClipboardSuggestionPolicy.java')

    # Expire old history as soon as the keyboard starts, not only when
    # the history panel is opened or a new clip arrives.
    replace(manager,
        '        clipboardDao = ClipboardDao.getInstance(latinIME)\n'
        '        if (latinIME.mSettings.current.mClipboardHistoryEnabled)',
        '        clipboardDao = ClipboardDao.getInstance(latinIME)\n'
        '        clipboardDao?.clearOldClips(true)\n'
        '        if (latinIME.mSettings.current.mClipboardHistoryEnabled)')

    # A new copy is a new clip key; the policy itself decides showing.
    # No blanket reset that made every space re-show the same copy.
    replace(manager,
        '            fetchPrimaryClip()\n'
        '            dontShowCurrentSuggestion = false\n',
        '            fetchPrimaryClip()\n')

    replace(manager,
        '        if (!latinIME.mSettings.current.mSuggestClipboardContent) return null\n'
        '        if (dontShowCurrentSuggestion) return null\n',
        '        if (!latinIME.mSettings.current.mSuggestClipboardContent) return null\n')

    # Once per copy and field: after the content is known, ask the
    # policy. Later spaces in the same field get null and predictions
    # take the strip back.
    replace(manager,
        '        val inputType = editorInfo?.inputType ?: InputType.TYPE_NULL\n'
        '        if (InputTypeUtils.isNumberInputType(inputType) && !content.isValidNumber()) return null\n',
        '        val inputType = editorInfo?.inputType ?: InputType.TYPE_NULL\n'
        '        if (InputTypeUtils.isNumberInputType(inputType) && !content.isValidNumber()) return null\n'
        '        val clipKey = timeStamp.toString() + ":" + content.hashCode()\n'
        '        val fieldKey = (editorInfo?.packageName ?: "") + "/" + (editorInfo?.fieldId ?: 0)\n'
        '        if (!suggestionPolicy.shouldShow(clipKey, fieldKey, System.currentTimeMillis())) return null\n'
        '        currentClipKey = clipKey\n')

    # Pasting from the suggestion dismisses that copy for good.
    replace(manager,
        '        textView.setOnClickListener {\n'
        '            dontShowCurrentSuggestion = true\n',
        '        textView.setOnClickListener {\n'
        '            suggestionPolicy.dismiss(clipKey)\n')

    # Close button / clear history: dismissed copy never comes back.
    replace(manager,
        '    private fun removeClipboardSuggestion() {\n'
        '        dontShowCurrentSuggestion = true\n',
        '    private fun removeClipboardSuggestion() {\n'
        '        suggestionPolicy.dismiss(currentClipKey)\n')

    replace(manager,
        '    private var clipboardSuggestionView: View? = null\n',
        '    private var clipboardSuggestionView: View? = null\n'
        '    private var currentClipKey: String? = null\n')

    replace(manager,
        '        private var dontShowCurrentSuggestion: Boolean = false\n',
        '        private val suggestionPolicy = ClipboardSuggestionPolicy()\n')

    # Retention: default and ceiling become 12 hours (720 minutes);
    # 721 on the slider means no limit. Pinned items stay exempt in
    # clearOldClips (COLUMN_PINNED = 0 in the delete, !isPinned in cache).
    replace('app/src/main/java/helium314/keyboard/latin/settings/Defaults.kt',
        '    const val PREF_CLIPBOARD_HISTORY_RETENTION_TIME = 10 // minutes',
        '    const val PREF_CLIPBOARD_HISTORY_RETENTION_TIME = 720 // minutes (12 hours)')
    replace('app/src/main/java/helium314/keyboard/latin/database/ClipboardDao.kt',
        '        val retentionTime = Settings.getValues()?.mClipboardHistoryRetentionTime ?: 121L\n'
        '        if (retentionTime > 120) return',
        '        val retentionTime = Settings.getValues()?.mClipboardHistoryRetentionTime ?: 720L\n'
        '        if (retentionTime > 720) return // above 12h means no limit; pinned never expire')
    replace('app/src/main/java/helium314/keyboard/settings/screens/PreferencesScreen.kt',
        '                if (it > 120) stringResource(R.string.settings_no_limit)\n'
        '                else stringResource(R.string.abbreviation_unit_minutes, it.toString())\n'
        '            },\n'
        '            range = 1f..121f,',
        '                if (it > 720) stringResource(R.string.settings_no_limit)\n'
        '                else if (it >= 60 && it % 60 == 0) (it / 60).toString() + " h"\n'
        '                else stringResource(R.string.abbreviation_unit_minutes, it.toString())\n'
        '            },\n'
        '            range = 1f..721f,')
