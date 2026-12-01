package com.wasimaster.wmkeyboard.core.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HbxNextClipboardTest {
    @Test
    fun normalTextSurvivesSystemClipboardDisappearanceForAtLeastOneHour() {
        val store = ClipboardStore(storageFile = null)
        val copied = store.add("texto comum", now = 1L)!!

        // Android clearing an ordinary primary clip must not clear local history.
        store.systemClipChanged(copied, secret = false)
        // Model Android removing the primary clip after this ordinary copy.
        store.systemClipChanged(null, secret = false)
        assertNull(store.forgetCleared())
        assertEquals(
            listOf("texto comum"),
            store.items(now = 60L * 60L * 1000L + 1L).map { it.text },
        )
        assertTrue(ClipboardStore.DEFAULT_EXPIRY_MILLIS >= 60L * 60L * 1000L)
    }

    @Test
    fun generatedPasswordsAndBareOtpCodesAreDetectedAndKeptSensitive() {
        val store = ClipboardStore(storageFile = null)
        val passwordText = "Tr0ub4dor&3xz"
        val otpText = "483920"

        assertTrue(ClipSensitivity.looksSensitive(passwordText))
        assertTrue(ClipSensitivity.looksSensitive(otpText))

        val password = store.add(passwordText, now = 1L, sensitive = true)!!
        assertTrue(password.sensitive)
        assertFalse(password.clipEditable)
        store.systemClipChanged(password, secret = false)
        assertEquals(password.id, store.forgetCleared()?.id)

        val otp = store.add(otpText, now = 2L, sensitive = true)!!
        assertTrue(otp.sensitive)
        assertFalse(otp.clipEditable)
        store.systemClipChanged(otp, secret = false)
        assertEquals(otp.id, store.forgetCleared()?.id)
        assertTrue(store.items(now = 3L).isEmpty())
    }

    @Test
    fun sensitivePasswordsAndOtpExpireBeforeOrdinaryHistory() {
        val store = ClipboardStore(
            storageFile = null,
            expiryMillis = 24L * 60L * 60L * 1000L,
            sensitiveExpiryMillis = 5L * 60L * 1000L,
        )
        store.add("Tr0ub4dor&3xz", now = 1_000L, sensitive = true)
        store.add("483920", now = 1_000L, sensitive = true)
        store.add("texto comum", now = 1_000L)

        assertEquals(
            listOf("texto comum", "483920", "Tr0ub4dor&3xz"),
            store.items(now = 1_000L + 4L * 60L * 1000L).map { it.text },
        )
        assertEquals(
            listOf("texto comum"),
            store.items(now = 1_000L + 6L * 60L * 1000L).map { it.text },
        )
    }
}
