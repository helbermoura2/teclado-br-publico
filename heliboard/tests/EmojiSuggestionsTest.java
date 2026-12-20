// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin;
import org.junit.Test;
import static org.junit.Assert.*;
public class EmojiSuggestionsTest {
    @Test public void relatedWordOffersEmoji() {
        assertEquals("❤️", EmojiSuggestions.forWord("amor"));
        assertEquals("❤️", EmojiSuggestions.forWord("Coração"));
        assertEquals("☕", EmojiSuggestions.forWord("café"));
        assertEquals("⚽", EmojiSuggestions.forWord("futebol"));
        assertEquals("🎂", EmojiSuggestions.forWord("aniversário"));
    }
    @Test public void pluralAndCaseTolerated() {
        assertEquals("🌸", EmojiSuggestions.forWord("Flores"));
        assertEquals("😘", EmojiSuggestions.forWord("BEIJOS"));
    }
    @Test public void unrelatedOrPartialWordGetsNothing() {
        assertNull(EmojiSuggestions.forWord("exemplo"));
        assertNull(EmojiSuggestions.forWord("amo"));
        assertNull(EmojiSuggestions.forWord("amorzinho"));
        assertNull(EmojiSuggestions.forWord(""));
        assertNull(EmojiSuggestions.forWord(null));
        assertNull(EmojiSuggestions.forWord("s25"));
    }
}
