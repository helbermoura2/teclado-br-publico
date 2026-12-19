// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import android.text.InputType;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class TextShortcutsTest {
    private Map<String,String> shortcuts() {
        Map<String,String> map=new HashMap<>();
        map.put("meuemail","helber@exemplo.com");
        map.put("obg","muito obrigado!");
        map.put("end","Rua das Flores, 123");
        return map;
    }
    @Test public void expandsExactWordOnly() {
        assertEquals("helber@exemplo.com",TextShortcuts.expansionFor(shortcuts(),"meuemail"));
        assertEquals("muito obrigado!",TextShortcuts.expansionFor(shortcuts(),"obg"));
        // Never inside another word, never a prefix, never unknown.
        assertNull(TextShortcuts.expansionFor(shortcuts(),"xmeuemail"));
        assertNull(TextShortcuts.expansionFor(shortcuts(),"meuemailx"));
        assertNull(TextShortcuts.expansionFor(shortcuts(),"meu"));
        assertNull(TextShortcuts.expansionFor(shortcuts(),"xyz"));
        assertNull(TextShortcuts.expansionFor(shortcuts(),""));
        assertNull(TextShortcuts.expansionFor(null,"obg"));
    }
    @Test public void capitalisationFollowsTypedWord() {
        assertEquals("Muito obrigado!",TextShortcuts.expansionFor(shortcuts(),"Obg"));
        assertEquals("MUITO OBRIGADO!",TextShortcuts.expansionFor(shortcuts(),"OBG"));
        assertEquals("Rua das Flores, 123",TextShortcuts.expansionFor(shortcuts(),"End"));
        assertEquals("RUA DAS FLORES, 123",TextShortcuts.expansionFor(shortcuts(),"END"));
    }
    @Test public void shortcutValidation() {
        assertEquals("meuemail",TextShortcuts.normalizeShortcut(" MeuEmail "));
        assertEquals("s25",TextShortcuts.normalizeShortcut("s25"));
        assertNull(TextShortcuts.normalizeShortcut("meu email"));
        assertNull(TextShortcuts.normalizeShortcut("meu-email"));
        assertNull(TextShortcuts.normalizeShortcut("meu@email"));
        assertNull(TextShortcuts.normalizeShortcut(""));
        assertNull(TextShortcuts.normalizeShortcut(null));
        char[] long32=new char[33];
        Arrays.fill(long32,'a');
        assertNull(TextShortcuts.normalizeShortcut(new String(long32)));
    }
    @Test public void phraseValidation() {
        assertEquals("muito obrigado!",TextShortcuts.normalizePhrase("  muito obrigado!  "));
        assertEquals("linha1\nlinha2",TextShortcuts.normalizePhrase("linha1\nlinha2"));
        assertNull(TextShortcuts.normalizePhrase(""));
        assertNull(TextShortcuts.normalizePhrase("   "));
        assertNull(TextShortcuts.normalizePhrase(null));
        char[] longPhrase=new char[501];
        Arrays.fill(longPhrase,'a');
        assertNull(TextShortcuts.normalizePhrase(new String(longPhrase)));
    }
    @Test public void protectedFieldsNeverExpand() {
        assertTrue(TextShortcuts.isProtectedField(InputType.TYPE_CLASS_TEXT
                |InputType.TYPE_TEXT_VARIATION_PASSWORD));
        assertTrue(TextShortcuts.isProtectedField(InputType.TYPE_CLASS_TEXT
                |InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD));
        assertTrue(TextShortcuts.isProtectedField(InputType.TYPE_CLASS_TEXT
                |InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD));
        assertTrue(TextShortcuts.isProtectedField(InputType.TYPE_CLASS_NUMBER
                |InputType.TYPE_NUMBER_VARIATION_PASSWORD));
        assertTrue(TextShortcuts.isProtectedField(InputType.TYPE_CLASS_PHONE));
        assertTrue(TextShortcuts.isProtectedField(InputType.TYPE_CLASS_TEXT
                |InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        assertFalse(TextShortcuts.isProtectedField(InputType.TYPE_CLASS_TEXT
                |InputType.TYPE_TEXT_VARIATION_NORMAL));
        assertFalse(TextShortcuts.isProtectedField(InputType.TYPE_CLASS_TEXT
                |InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE));
        // E-mail field is the classic shortcut use, so it expands.
        assertFalse(TextShortcuts.isProtectedField(InputType.TYPE_CLASS_TEXT
                |InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS));
    }
}
