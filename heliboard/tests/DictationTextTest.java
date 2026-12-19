// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import android.text.InputType;
import org.junit.Test;
import static org.junit.Assert.*;
public class DictationTextTest {
    @Test public void protectedFields() {
        assertTrue(DictationText.isProtected(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD));
        assertTrue(DictationText.isProtected(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD));
        assertTrue(DictationText.isProtected(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS));
        assertTrue(DictationText.isProtected(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS));
        assertTrue(DictationText.isProtected(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_VARIATION_PASSWORD));
        assertFalse(DictationText.isProtected(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_NORMAL));
        assertFalse(DictationText.isProtected(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE));
    }
    @Test public void cleanup() {
        assertEquals("Olá, tudo bem?", DictationText.clean("  olá ,  tudo bem ? "));
        assertEquals("", DictationText.clean(null));
        assertEquals("", DictationText.clean("   "));
    }
    @Test public void commitSpacing() {
        assertEquals("Oi", DictationText.commitText("Oi", ""));
        assertEquals("Oi", DictationText.commitText("Oi", null));
        assertEquals("Oi", DictationText.commitText("Oi", "disse "));
        assertEquals(" Oi", DictationText.commitText("Oi", "disse"));
    }
}
