// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
/** Structural fast-typing corrections: digit slips, accents, swaps, neighbours. */
public final class NeighborCorrectionsTest {
    private static List<String> valid(List<String> variants, String... dictionary) {
        Set<String> words = new HashSet<>(Arrays.asList(dictionary));
        return NeighborCorrections.validVariants(variants, words::contains);
    }

    @Test public void digitSlipSuggestsWordBelowNumberRow() {
        // Mandatory case: "ex3mplo" (3 instead of e) must yield "exemplo".
        assertEquals(Arrays.asList("exemplo"),
            valid(NeighborCorrections.digitVariants("ex3mplo"), "exemplo"));
        assertEquals("exemplo", NeighborCorrections.digitVariants("ex3mplo").get(0));
        assertEquals(Arrays.asList("exemplo"),
            valid(NeighborCorrections.digitVariants("exempl0"), "exemplo"));
        assertEquals(Arrays.asList("obrigado"),
            valid(NeighborCorrections.digitVariants("0brigado"), "obrigado"));
    }

    @Test public void capitalizedDigitSlipKeepsTypedCase() {
        // Helber's device case: "Ex3mplo" must yield "Exemplo" even though
        // the dictionary only stores the lower-case word.
        assertEquals(Arrays.asList("Exemplo"),
            valid(NeighborCorrections.digitVariants("Ex3mplo"), "exemplo"));
        assertEquals("Exemplo", NeighborCorrections.digitVariants("Ex3mplo").get(0));
        assertEquals(Arrays.asList("Você"),
            valid(NeighborCorrections.accentVariants("Voce"), "você"));
        assertEquals(Arrays.asList("Exemplo"),
            valid(NeighborCorrections.transpositionVariants("Exemlpo"), "exemplo"));
    }

    @Test public void legitimateDigitTokensAreLeftAlone() {
        assertTrue(NeighborCorrections.digitVariants("s25").isEmpty());
        assertTrue(NeighborCorrections.digitVariants("a1b2").isEmpty());
        assertTrue(NeighborCorrections.digitVariants("2026").isEmpty());
        assertTrue(NeighborCorrections.digitVariants("c4").isEmpty());
        assertTrue(NeighborCorrections.digitVariants("exemplo").isEmpty());
        assertTrue(NeighborCorrections.digitVariants("senha123").isEmpty());
    }

    @Test public void swappedLettersAndMissingAccent() {
        assertEquals(Arrays.asList("exemplo"),
            valid(NeighborCorrections.transpositionVariants("exemlpo"), "exemplo"));
        assertEquals(Arrays.asList("você"),
            valid(NeighborCorrections.accentVariants("voce"), "você"));
        assertEquals(Arrays.asList("não"),
            valid(NeighborCorrections.accentVariants("nao"), "não"));
        assertEquals(Arrays.asList("também"),
            valid(NeighborCorrections.accentVariants("tambem"), "também"));
    }

    @Test public void neighbourKeySubstitution() {
        // "exwmplo": w hit instead of e.
        assertTrue(valid(NeighborCorrections.neighborSubstitutionVariants("exwmplo"),
            "exemplo").contains("exemplo"));
        // "caza": z hit instead of s.
        assertTrue(valid(NeighborCorrections.neighborSubstitutionVariants("caza"),
            "casa").contains("casa"));
    }

    @Test public void variantsOutsideDictionaryAreDropped() {
        assertTrue(valid(NeighborCorrections.digitVariants("ex3mplo")).isEmpty());
        assertTrue(valid(NeighborCorrections.transpositionVariants("exemlpo"),
            "outra").isEmpty());
    }
}
