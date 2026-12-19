// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import android.text.InputType;
/** Pure dictation text rules: protected fields and light local cleanup. */
final class DictationText {
    private DictationText() {}
    static boolean isProtected(int inputType) {
        int cls = inputType & InputType.TYPE_MASK_CLASS;
        int variation = inputType & InputType.TYPE_MASK_VARIATION;
        if (cls == InputType.TYPE_CLASS_NUMBER
                && (variation & InputType.TYPE_NUMBER_VARIATION_PASSWORD) != 0) return true;
        if (cls != InputType.TYPE_CLASS_TEXT) return true;
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS;
    }
    /** Trim, collapse whitespace, fix space before punctuation, capitalize first letter. */
    static String clean(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("\\s+", " ").trim();
        s = s.replaceAll(" +([,.!?;:])", "$1");
        if (!s.isEmpty()) s = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        return s;
    }
    /** Text to commit given what precedes the cursor (null when unknown). */
    static String commitText(String cleaned, CharSequence beforeCursor) {
        if (cleaned.isEmpty()) return "";
        if (beforeCursor == null || beforeCursor.length() == 0) return cleaned;
        char last = beforeCursor.charAt(beforeCursor.length() - 1);
        if (Character.isWhitespace(last) || last == '(' || last == '"' || last == '“') return cleaned;
        return " " + cleaned;
    }
}
