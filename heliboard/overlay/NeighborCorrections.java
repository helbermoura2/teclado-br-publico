// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Conservative structural corrections for fast typing, used only as a fallback
 * when the native dictionary engine does not produce a confident suggestion.
 *
 * Every candidate produced here still has to exist in a real dictionary
 * (see {@link #validVariants}) and the typed word must not be a valid word,
 * so legitimate tokens with digits (codes, model names such as "s25", dates)
 * are never rewritten by this code.
 */
public final class NeighborCorrections {
    private NeighborCorrections() {}

    // Letter directly below each number-row key first, then its neighbours.
    // "ex3mplo" -> 3 sits above "e", so "exemplo" is the primary variant.
    private static final String[] DIGIT_NEIGHBORS = {
            "po",   // 0
            "qw",   // 1
            "wqe",  // 2
            "ewr",  // 3
            "ert",  // 4
            "try",  // 5
            "ytu",  // 6
            "uyi",  // 7
            "iuo",  // 8
            "oip",  // 9
    };

    private static final String[] ROWS = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};

    /**
     * Variants replacing a single digit inside a word with the letter below
     * it on the number row (and that letter's neighbours). Returns an empty
     * list unless the token has exactly one digit, at least three letters,
     * and nothing but letters besides the digit.
     */
    public static List<String> digitVariants(final String typed) {
        final List<String> variants = new ArrayList<>();
        if (typed == null) return variants;
        int digitIndex = -1;
        int letters = 0;
        for (int i = 0; i < typed.length(); i++) {
            final char c = typed.charAt(i);
            if (c >= '0' && c <= '9') {
                if (digitIndex >= 0) return variants; // more than one digit: code/date, leave it
                digitIndex = i;
            } else if (Character.isLetter(c)) {
                letters++;
            } else {
                return variants;
            }
        }
        if (digitIndex < 0 || letters < 3) return variants;
        final String neighbors = DIGIT_NEIGHBORS[typed.charAt(digitIndex) - '0'];
        for (int i = 0; i < neighbors.length(); i++) {
            char letter = neighbors.charAt(i);
            if (digitIndex == 0 && Character.isUpperCase(typed.charAt(0))) {
                letter = Character.toUpperCase(letter);
            }
            variants.add(typed.substring(0, digitIndex) + letter + typed.substring(digitIndex + 1));
        }
        return variants;
    }

    /** Variants with one pair of adjacent letters swapped ("exemlpo" -> "exemplo"). */
    public static List<String> transpositionVariants(final String typed) {
        final List<String> variants = new ArrayList<>();
        if (!isAllLetters(typed) || typed.length() < 4) return variants;
        for (int i = 0; i + 1 < typed.length(); i++) {
            if (typed.charAt(i) == typed.charAt(i + 1)) continue;
            variants.add(typed.substring(0, i) + typed.charAt(i + 1) + typed.charAt(i)
                    + typed.substring(i + 2));
        }
        return variants;
    }

    /** Variants with one unaccented letter replaced by its accented form ("voce" -> "você"). */
    public static List<String> accentVariants(final String typed) {
        final List<String> variants = new ArrayList<>();
        if (!isAllLetters(typed) || typed.length() < 3) return variants;
        for (int i = 0; i < typed.length(); i++) {
            final String accented = accentedForms(Character.toLowerCase(typed.charAt(i)));
            for (int j = 0; j < accented.length(); j++) {
                char replacement = accented.charAt(j);
                if (Character.isUpperCase(typed.charAt(i))) {
                    replacement = Character.toUpperCase(replacement);
                }
                variants.add(typed.substring(0, i) + replacement + typed.substring(i + 1));
            }
        }
        return variants;
    }

    /** Variants with one letter replaced by a physically neighbouring QWERTY key. */
    public static List<String> neighborSubstitutionVariants(final String typed) {
        final List<String> variants = new ArrayList<>();
        if (!isAllLetters(typed) || typed.length() < 4) return variants;
        for (int i = 0; i < typed.length(); i++) {
            final char original = Character.toLowerCase(typed.charAt(i));
            for (final String row : ROWS) {
                final int pos = row.indexOf(original);
                if (pos < 0) continue;
                for (int delta = -1; delta <= 1; delta += 2) {
                    final int neighborPos = pos + delta;
                    if (neighborPos < 0 || neighborPos >= row.length()) continue;
                    char replacement = row.charAt(neighborPos);
                    if (Character.isUpperCase(typed.charAt(i))) {
                        replacement = Character.toUpperCase(replacement);
                    }
                    variants.add(typed.substring(0, i) + replacement + typed.substring(i + 1));
                }
            }
            // Keys in the rows above/below at roughly the same column.
            for (int r = 0; r < ROWS.length; r++) {
                final int pos = ROWS[r].indexOf(original);
                if (pos < 0) continue;
                for (int other = 0; other < ROWS.length; other++) {
                    if (other == r || Math.abs(other - r) != 1) continue;
                    for (int delta = -1; delta <= 1; delta++) {
                        final int neighborPos = pos + delta;
                        if (neighborPos < 0 || neighborPos >= ROWS[other].length()) continue;
                        char replacement = ROWS[other].charAt(neighborPos);
                        if (Character.isUpperCase(typed.charAt(i))) {
                            replacement = Character.toUpperCase(replacement);
                        }
                        variants.add(typed.substring(0, i) + replacement + typed.substring(i + 1));
                    }
                }
            }
        }
        return variants;
    }

    /**
     * Keeps, in order and without duplicates, only variants accepted by
     * {@code isValidWord}. Dictionaries store words in lower case, so a
     * capitalized variant ("Exemplo" from "Ex3mplo") is also validated in
     * lower case and returned with the typed capitalization.
     */
    public static List<String> validVariants(final List<String> variants,
            final Predicate<String> isValidWord) {
        final LinkedHashSet<String> valid = new LinkedHashSet<>();
        for (final String variant : variants) {
            if (isValidWord.test(variant)
                    || isValidWord.test(variant.toLowerCase(Locale.ROOT))) {
                valid.add(variant);
            }
        }
        return new ArrayList<>(valid);
    }

    private static boolean isAllLetters(final String typed) {
        if (typed == null || typed.isEmpty()) return false;
        for (int i = 0; i < typed.length(); i++) {
            if (!Character.isLetter(typed.charAt(i))) return false;
        }
        return true;
    }

    private static String accentedForms(final char c) {
        switch (c) {
            case 'a': return "áàâã";
            case 'e': return "éê";
            case 'i': return "í";
            case 'o': return "óôõ";
            case 'u': return "úü";
            case 'c': return "ç";
            default: return "";
        }
    }
}
