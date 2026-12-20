// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin;

/**
 * Beta.29 clipboard rules (Helber, 20/12/2026):
 *
 * 1. The copied-text suggestion in the strip shows ONCE per copied
 *    content and field. Typing spaces must not bring it back every
 *    time. Dismissing it (or pasting from it) never brings that same
 *    copy back; copying again (new timestamp) may show once more.
 * 2. Clipboard history expires after 12 hours; pinned items are kept.
 *
 * Pure logic, no Android types, so it is unit-testable on the JVM.
 */
public final class ClipboardSuggestionPolicy {
    /** 12 hours, in the minutes unit of the retention preference. */
    public static final long RETENTION_12H_MINUTES = 720L;
    /** Retention values above 12h mean "no limit" (slider maximum). */
    public static final long RETENTION_NO_LIMIT_MINUTES = 721L;
    /**
     * The strip may ask for the suggestion view several times within a
     * single refresh burst (neutral strip + toolbar logic). Re-creating
     * the view inside this short window is the same single showing, not
     * a repeat; later spaces fall outside it and get nothing.
     */
    public static final long SAME_SHOWING_GRACE_MILLIS = 2000L;

    private String shownKey;
    private long shownAtMillis;
    private String dismissedClipKey;

    /**
     * Returns true only for the first showing of this copy in this
     * field (plus same-burst re-creations inside the grace window).
     */
    public synchronized boolean shouldShow(String clipKey, String fieldKey, long nowMillis) {
        if (clipKey == null || clipKey.equals(dismissedClipKey)) return false;
        String key = clipKey + "|" + (fieldKey == null ? "" : fieldKey);
        if (key.equals(shownKey)) {
            return nowMillis - shownAtMillis <= SAME_SHOWING_GRACE_MILLIS;
        }
        shownKey = key;
        shownAtMillis = nowMillis;
        return true;
    }

    /** Dismissed or pasted: this copy never suggests itself again. */
    public synchronized void dismiss(String clipKey) {
        if (clipKey != null) dismissedClipKey = clipKey;
    }

    /** History expiry: pinned items and "no limit" never expire. */
    public static boolean isExpired(long timeStampMillis, long nowMillis,
            boolean pinned, long retentionMinutes) {
        if (pinned || retentionMinutes > RETENTION_12H_MINUTES) return false;
        return timeStampMillis < nowMillis - retentionMinutes * 60_000L;
    }
}
