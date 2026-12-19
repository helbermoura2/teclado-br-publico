// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import android.content.*;
import android.database.Cursor;
import android.provider.UserDictionary;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import java.util.*;
/**
 * Samsung-style text shortcuts: typing the short word followed by a separator
 * replaces it with the registered phrase. Entries live in the Android personal
 * dictionary (word = phrase, shortcut = short word), so the existing personal
 * dictionary JSON backup already carries them; nothing leaves the device.
 */
public final class TextShortcuts {
    private TextShortcuts() {}
    static final int MAX_SHORTCUT_LENGTH = 32;
    static final int MAX_PHRASE_LENGTH = 500;
    private static volatile Map<String,String> cache;
    private static volatile long cacheAtMillis;
    private static final long CACHE_TTL_MILLIS = 5000;

    /** Canonical shortcut form, or null when it can never be typed as one word. */
    static String normalizeShortcut(String raw) {
        if (raw == null) return null;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty() || s.length() > MAX_SHORTCUT_LENGTH) return null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isLetterOrDigit(c)) return null;
        }
        return s;
    }
    /** Trimmed phrase, or null when empty, oversized or carrying control codes. */
    static String normalizePhrase(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty() || s.length() > MAX_PHRASE_LENGTH) return null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isISOControl(c) && c != '\n') return null;
        }
        return s;
    }
    /**
     * Password and non-text fields never expand, and neither do fields that
     * opted out of suggestions (codes, filters). E-mail/URI fields do expand:
     * "meuemail" -> address is the classic use.
     */
    static boolean isProtectedField(int inputType) {
        if ((inputType & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0) return true;
        int cls = inputType & InputType.TYPE_MASK_CLASS;
        int variation = inputType & InputType.TYPE_MASK_VARIATION;
        if (cls == InputType.TYPE_CLASS_NUMBER
                && (variation & InputType.TYPE_NUMBER_VARIATION_PASSWORD) != 0) return true;
        if (cls != InputType.TYPE_CLASS_TEXT) return true;
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
    }
    /** Phrase for a typed word, honouring its capitalisation; null = no match. */
    static String expansionFor(Map<String,String> shortcuts, String typedWord) {
        if (shortcuts == null || typedWord == null || typedWord.isEmpty()) return null;
        String phrase = shortcuts.get(typedWord.toLowerCase(Locale.ROOT));
        if (phrase == null || phrase.equals(typedWord)) return null;
        boolean hasLetter = false, allUpper = true;
        for (int i = 0; i < typedWord.length(); i++) {
            char c = typedWord.charAt(i);
            if (Character.isLetter(c)) {
                hasLetter = true;
                if (!Character.isUpperCase(c)) allUpper = false;
            }
        }
        if (hasLetter && allUpper && typedWord.length() > 1)
            return phrase.toUpperCase(Locale.ROOT);
        if (Character.isUpperCase(typedWord.charAt(0)) && !phrase.isEmpty())
            return Character.toUpperCase(phrase.charAt(0)) + phrase.substring(1);
        return phrase;
    }
    /** Expansion for the composing word in this editor, or null to type normally. */
    public static String expansionFor(Context context, String typedWord, EditorInfo editorInfo) {
        if (editorInfo == null || isProtectedField(editorInfo.inputType)) return null;
        if (normalizeShortcut(typedWord) == null) return null;
        return expansionFor(load(context), typedWord);
    }
    static Map<String,String> load(Context context) {
        Map<String,String> current = cache;
        long now = System.currentTimeMillis();
        if (current != null && now - cacheAtMillis < CACHE_TTL_MILLIS) return current;
        Map<String,String> loaded = new HashMap<>();
        try (Cursor rows = context.getContentResolver().query(UserDictionary.Words.CONTENT_URI,
                new String[] {"word", "shortcut"}, "shortcut IS NOT NULL", null, null)) {
            if (rows != null) while (rows.moveToNext()) {
                String phrase = normalizePhrase(rows.getString(0));
                String shortcut = normalizeShortcut(rows.getString(1));
                if (phrase != null && shortcut != null) loaded.put(shortcut, phrase);
            }
        } catch (Exception ignored) {
            // A broken provider must never break typing; shortcuts just pause.
            return current != null ? current : Collections.emptyMap();
        }
        cache = loaded;
        cacheAtMillis = now;
        return loaded;
    }
    static void invalidate() {
        cache = null;
        cacheAtMillis = 0;
    }
    /** One entry per shortcut: saving replaces any previous phrase for it. */
    static void save(Context context, String shortcut, String phrase) {
        delete(context, shortcut);
        UserDictionary.Words.addWord(context, phrase, 250, shortcut, null);
        invalidate();
    }
    static void delete(Context context, String shortcut) {
        context.getContentResolver().delete(UserDictionary.Words.CONTENT_URI,
                "shortcut = ? COLLATE NOCASE", new String[] {shortcut});
        invalidate();
    }
    static List<String[]> list(Context context) {
        List<String[]> entries = new ArrayList<>();
        for (Map.Entry<String,String> e : load(context).entrySet())
            entries.add(new String[] {e.getKey(), e.getValue()});
        entries.sort(Comparator.comparing(a -> a[0]));
        return entries;
    }
}
