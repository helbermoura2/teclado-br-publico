# SPDX-License-Identifier: GPL-3.0-only
"""Offline dictation integration: toolbar microphone -> whisper.cpp on-device."""
import shutil


def apply(context):
    root, here, replace = context.root, context.here, context.replace
    # The upstream VOICE toolbar key switches to a shortcut IME; route it to
    # our offline dictation panel instead. No audio ever leaves the device.
    replace('app/src/main/java/helium314/keyboard/latin/LatinIME.java',
        '        if (KeyCode.VOICE_INPUT == event.getKeyCode()) {\n'
        '            mRichImm.switchToShortcutIme(this);\n'
        '        }',
        '        if (KeyCode.VOICE_INPUT == event.getKeyCode()) {\n'
        '            helium314.keyboard.latin.ai.DictationPanel.toggle(this);\n'
        '            return;\n'
        '        }')
    # Recording stops with the input view, like the writing panel.
    for method in ('onFinishInputView(final boolean finishingInput)', 'onFinishInput()', 'onDestroy()'):
        replace('app/src/main/java/helium314/keyboard/latin/LatinIME.java',
            '\n    public void ' + method + ' {\n'
            '        helium314.keyboard.latin.ai.WritingPanel.dismiss();',
            '\n    public void ' + method + ' {\n'
            '        helium314.keyboard.latin.ai.WritingPanel.dismiss();\n'
            '        helium314.keyboard.latin.ai.DictationPanel.dismiss();')
    # Microphone permission is requested only from the setup activity, on tap.
    manifest = root / 'app/src/main/AndroidManifest.xml'
    text = manifest.read_text()
    assert 'RECORD_AUDIO' not in text
    text = text.replace(
        '<uses-permission android:name="android.permission.VIBRATE" />',
        '<uses-permission android:name="android.permission.VIBRATE" />\n'
        '    <uses-permission android:name="android.permission.RECORD_AUDIO" />')
    text = text.replace(
        '        <!-- Services -->',
        '''        <activity android:name=".ai.DictationActivity" android:exported="false"
                android:directBootAware="false" android:excludeFromRecents="true"
                android:theme="@android:style/Theme.Material.NoActionBar"/>
            <!-- Services -->''', 1)
    manifest.write_text(text)
    # Ship whisper.cpp license next to the llama.cpp one.
    license_src = root / 'whisper.cpp/LICENSE'
    if license_src.exists():
        shutil.copyfile(license_src, root / 'app/src/main/assets/TECLADO-BR-WHISPER-LICENSE.txt')
