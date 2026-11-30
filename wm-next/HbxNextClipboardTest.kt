package com.wasimaster.wmkeyboard.core.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HbxNextClipboardTest {
    @Test
    fun normalTextSurvivesSystemClipboardDisappearanceForAtLeastOneHour() {
        val store = ClipboardStore(storageFile = null)
        val copied = store.add("texto comum", now = 1L)

        assertEquals("texto comum", copied?.text)
        // A normal clip is not the secret currently held on Android's clipboard.
        assertNull(store.forgetCleared())
        assertEquals(
            listOf("texto comum"),
            store.items(now = 60L * 60L * 1000L + 1L).map { it.text },
        )
        assertTrue(ClipboardStore.DEFAULT_EXPIRY_MILLIS >= 60L * 60L * 1000L)
    }

    @Test
    fun flaggedPasswordsAndRecognizedOtpAreNeverRetained() {
        val store = ClipboardStore(storageFile = null)

        assertNull(store.add("Tr0ub4dor&3xz", now = 1L))
        assertNull(store.add("483920", now = 2L))
        assertNull(store.add("texto comum", now = 3L, sensitive = true))
        assertTrue(store.items(now = 4L).isEmpty())
    }
}
