// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Beta.29: clipboard suggestion once per copy/field; 12h expiry, pins kept. */
public class ClipboardPolicyTest {
    private static final long HOUR = 3_600_000L;

    @Test public void suggestionShowsOncePerCopyAndFieldNotEverySpace() {
        ClipboardSuggestionPolicy policy = new ClipboardSuggestionPolicy();
        long t = 1_000_000L;
        assertTrue(policy.shouldShow("clip1", "app/field1", t));
        // Same strip-refresh burst may re-create the view.
        assertTrue(policy.shouldShow("clip1", "app/field1", t + 500));
        // Later spaces in the same field: never again.
        assertFalse(policy.shouldShow("clip1", "app/field1", t + 10_000));
        assertFalse(policy.shouldShow("clip1", "app/field1", t + 60_000));
        // A different field may show it once.
        assertTrue(policy.shouldShow("clip1", "app/field2", t + 70_000));
        assertFalse(policy.shouldShow("clip1", "app/field2", t + 90_000));
        // Copying again (new clip key) shows once more.
        assertTrue(policy.shouldShow("clip2", "app/field1", t + 100_000));
    }

    @Test public void dismissedCopyNeverComesBack() {
        ClipboardSuggestionPolicy policy = new ClipboardSuggestionPolicy();
        long t = 2_000_000L;
        assertTrue(policy.shouldShow("clip1", "app/field1", t));
        policy.dismiss("clip1");
        assertFalse(policy.shouldShow("clip1", "app/field1", t + 500));
        assertFalse(policy.shouldShow("clip1", "other/field9", t + 5_000));
        // A fresh copy of the same text is a new clip and may show.
        assertTrue(policy.shouldShow("clip1-recopied", "app/field1", t + 6_000));
    }

    @Test public void historyExpiresAfter12HoursButPinnedStays() {
        long now = 100 * HOUR;
        assertEquals(720L, ClipboardSuggestionPolicy.RETENTION_12H_MINUTES);
        assertFalse(ClipboardSuggestionPolicy.isExpired(
                now - 11 * HOUR, now, false, 720));
        assertTrue(ClipboardSuggestionPolicy.isExpired(
                now - 13 * HOUR, now, false, 720));
        // Pinned items are permanent.
        assertFalse(ClipboardSuggestionPolicy.isExpired(
                now - 100 * HOUR, now, true, 720));
        // "No limit" (721) never expires.
        assertFalse(ClipboardSuggestionPolicy.isExpired(
                now - 100 * HOUR, now, false,
                ClipboardSuggestionPolicy.RETENTION_NO_LIMIT_MINUTES));
    }
}
