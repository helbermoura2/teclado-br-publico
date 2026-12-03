#!/usr/bin/env python3
"""Prepare isolated HBX Next prototype against a pinned WM Keyboard checkout."""
from pathlib import Path
import re
import subprocess
import sys

root = Path(sys.argv[1]).resolve()
upstream = "fd4f78b491b610dec6ea7be9e97ddb6173d88141"
assert subprocess.check_output(["git", "-C", str(root), "rev-parse", "HEAD"], text=True).strip() == upstream, "Unexpected upstream revision"

def patch(path, old, new):
    p = root / path
    s = p.read_text(encoding="utf-8")
    if s.count(old) != 1:
        raise RuntimeError(f"{path}: expected exactly one patch anchor: {old[:100]}")
    p.write_text(s.replace(old, new, 1), encoding="utf-8")

base = "com/wasimaster/wmkeyboard"
common = f"core/common/src/main/java/{base}/core/settings"
ime = f"feature/ime/src/main/java/{base}/ime/ui"
tools = f"core/tools/src/main/java/{base}/core/tools"
clip = f"core/content/src/main/java/{base}/core/clipboard"
patch("app/build.gradle.kts", 'applicationId = "com.wasimaster.wmkeyboard"', 'applicationId = "br.com.tecladobr.wm.next"')
patch("gradle.properties", "wmkb.versionName=0.6.8rc1", "wmkb.versionName=0.1.10-hbx-next")
patch("gradle.properties", "wmkb.versionCode=46", "wmkb.versionCode=56")
# Disable automatic sticker suggestions while typing; manual emoji/stickers remain.
patch(f"core/settings/src/main/java/{base}/core/settings/DynamicStickerSettings.kt",
      "val inTray: Boolean = true,", "val inTray: Boolean = false,")
patch(f"{ime}/StickerOfferUi.kt", """    return when {
        offer.inEmojiPanel -> state.panel == PanelMode.EMOJI
        state.panel != PanelMode.NONE -> false
        offerStyle(state, offer) == StickerSuggestStyle.TRAY -> true
        else -> offer.expanded
    }""", """    return offer.inEmojiPanel && state.panel == PanelMode.EMOJI""")
patch(f"{ime}/StickerOfferUi.kt", """    val offer = state.stickerOffer ?: return false
    return !offer.inEmojiPanel && state.panel == PanelMode.NONE &&
        offerStyle(state, offer) != StickerSuggestStyle.TRAY""", """    // HBX typing always keeps the ordinary word/toolbar strip.
    return false""")
patch(f"{common}/ToolbarTool.kt",
      "listOf(ToolbarTool.EMOJI, ToolbarTool.CLIPBOARD, ToolbarTool.SETTINGS)",
      "listOf(ToolbarTool.AI, ToolbarTool.CLIPBOARD, ToolbarTool.TEXT_EDIT, ToolbarTool.EMOJI, ToolbarTool.TRANSLATE, ToolbarTool.SETTINGS, ToolbarTool.UNDO, ToolbarTool.REDO)")
# Editing: preserve native arrow/selection actions, put Cut in a fifth row
# together with explicit document start/end. Undo/redo are pinned tools.
panel = f"core/language/src/main/java/{base}/core/layout/BuiltInPanelLayouts.kt"
anchor = """                    edit(TextEditAction.BACKSPACE, width = 1.46f),
                ),
"""
patch(panel, anchor, anchor + """                listOf(
                    edit(TextEditAction.CUT, width = 1.47f),
                    edit(TextEditAction.DOC_START, width = 1.47f),
                    edit(TextEditAction.DOC_END, width = 1.46f),
                ),
""")
# Keep the legacy migration fixture aligned with the new shipped arrangement.
legacy = root / f"{common}/TextEditLayout.kt"
s = legacy.read_text(encoding="utf-8")
anchor = re.search(r"(\s+TextEditKey\(TextEditAction\.BACKSPACE, width = 1\.46f\),\s*\),)", s)
if anchor:
    legacy.write_text(s[:anchor.end()] + """
        listOf(
            TextEditKey(TextEditAction.CUT, width = 1.47f),
            TextEditKey(TextEditAction.DOC_START, width = 1.47f),
            TextEditKey(TextEditAction.DOC_END, width = 1.46f),
        ),""" + s[anchor.end():], encoding="utf-8")
# Keep normal clipboard history independent of Android's primary clip. The
# pinned upstream already gives ordinary clips a 24-hour lifetime. Preserve its
# sensitive-item lifecycle: flagged/detected secrets remain masked and short-lived,
# while the NEVER_SAVE preference keeps unpinned sensitive clips out of disk.
# Rejecting them in add() would break paste, wipe, pin and expiry semantics.
p = root / f"{clip}/ClipboardStore.kt"
s = p.read_text(encoding="utf-8")
required_clipboard_contract = (
    "sensitive = existing.sensitive || sensitive",
    "sensitive = sensitive,",
    "const val DEFAULT_EXPIRY_MILLIS = 24L * 60 * 60 * 1000",
    "const val DEFAULT_SENSITIVE_EXPIRY_MILLIS = 5L * 60 * 1000",
    "val ClipItem.clipEditable: Boolean get() = kind.isTextual && !sensitive",
)
for contract in required_clipboard_contract:
    if contract not in s:
        raise RuntimeError(f"Upstream clipboard safety contract changed: {contract}")
# Normalize OTP token recognition across upper- and lowercase Latin letters.
# Upstream's original [A-Z0-9] rejected common lowercase SMS/email codes.
patch(f"{clip}/ClipSensitivity.kt", 'private val BARE_CODE = Regex("""[A-Z0-9]{4,8}""")', 'private val BARE_CODE = Regex("""[A-Za-z0-9]{4,8}""")')
# HBX Next deliberately favors OTP privacy over retaining ambiguous short IDs.
# A standalone 4-8 character alphanumeric token containing a digit is treated
# as sensitive even when the optional notification listener is unavailable.
patch(f"{clip}/ClipSensitivity.kt", """    fun looksSensitive(text: String): Boolean {
        val token = text.trim()
        if (token.isEmpty() || token.any { it.isWhitespace() }) return false
        if (isBareCode(token)) return true
        return isGeneratedSecret(token)
    }""", """    fun looksSensitive(text: String): Boolean {
        val token = text.trim()
        if (token.isEmpty() || token.any { it.isWhitespace() }) return false
        if (isBareCode(token)) return true
        return isGeneratedSecret(token)
    }

    /**
     * HBX Next clipboard-history policy. Protect OTP-shaped bare codes without
     * depending on optional notification access. This may also classify short IDs.
     */
    fun shouldProtectHistory(text: String, detectionEnabled: Boolean): Boolean =
        detectionEnabled && looksSensitive(text)
""")
settings = root / f"core/settings/src/main/java/{base}/core/settings/SettingsRepository.kt"
s = settings.read_text(encoding="utf-8")
# The pinned upstream already defaults to NEVER_SAVE and 24 hours.
# Verify both in ClipboardSettings without touching the separate OTP expiry.
clipboard = re.search(r"(?m)^data class ClipboardSettings\s*\(", s)
if not clipboard:
    raise RuntimeError("Review clipboard settings declaration before building")
next_decl = re.search(r"(?m)^(?:data class|enum class|class|interface)\s+", s[clipboard.end():])
block = s[clipboard.start():clipboard.end() + next_decl.start()] if next_decl else s[clipboard.start():]
if len(re.findall(r"\bval\s+sensitiveHandling\s*:\s*SensitiveClipHandling\s*=\s*SensitiveClipHandling\.NEVER_SAVE\b", block)) != 1:
    raise RuntimeError("Review clipboard sensitive default before building")
if len(re.findall(r"\bval\s+expiryMinutes\s*:\s*Int\s*=\s*(?:24\s*\*\s*60|1440)\s*,", block)) != 1:
    raise RuntimeError("Review clipboard 24-hour expiry before building")
# The first build is a separate app. Do not use a production signing key or
# update.json. Remove accessibility and overlay capabilities, but retain the
# upstream notification listener as an opt-in OTP safeguard. Android does not
# grant notification access merely because this service is declared.
for p in (root / "app/src").rglob("AndroidManifest.xml"):
    s = p.read_text(encoding="utf-8")
    s = re.sub(r"<service\b[^>]*android:permission=\"android\.permission\.BIND_ACCESSIBILITY_SERVICE\"[^>]*(?:/>|>[\s\S]*?</service>)", "", s)
    s = re.sub(r"<uses-permission\b[^>]*android:name=\"android\.permission\.SYSTEM_ALERT_WINDOW\"[^>]*/>", "", s)
    p.write_text(s, encoding="utf-8")
otp_manifest = (root / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
if 'android:name="com.wasimaster.wmkeyboard.core.media.MediaNotificationListener"' not in otp_manifest:
    raise RuntimeError("Upstream opt-in OTP notification listener disappeared")
if 'android.permission.BIND_NOTIFICATION_LISTENER_SERVICE' not in otp_manifest:
    raise RuntimeError("Upstream OTP notification-listener binding disappeared")
otp_listener = root / "core/content/src/main/java/com/wasimaster/wmkeyboard/core/media/MediaNotificationListener.kt"
if "if (!NotificationOtpCapture.isEnabled(this)) return" not in otp_listener.read_text(encoding="utf-8"):
    raise RuntimeError("OTP notification listener is no longer gated by the user's capture setting")
# Opting out must erase every recently seen OTP from memory, not only the
# currently displayed chip. Serialize each notification read/extract/publish
# transaction with opt-out so a background shade scan cannot republish a code
# after the user has turned capture off.
otp_source = f"core/content/src/main/java/{base}/core/otp/NotificationOtp.kt"
patch(otp_source, "object NotificationOtpCapture {", """internal object NotificationOtpCaptureLock {
    private val lock = Any()

    /** Shared gate for notification reads and the user's opt-out operation. */
    fun <T> withLock(action: () -> T): T = synchronized(lock) { action() }

    /** Execute one complete capture transaction only while the setting is enabled. */
    fun <T> withCaptureEnabled(isEnabled: () -> Boolean, action: () -> T): T? =
        synchronized(lock) { if (isEnabled()) action() else null }

    /** Publish the new preference and perform opt-out cleanup as one transaction. */
    fun setEnabled(update: () -> Unit, onDisabled: () -> Unit) {
        synchronized(lock) {
            update()
            onDisabled()
        }
    }
}

object NotificationOtpCapture {""")
patch(otp_source, """    fun isEnabled(context: Context): Boolean =
        cached ?: prefs(context).getBoolean(KEY_ENABLED, false).also { cached = it }

    fun setEnabled(context: Context, value: Boolean) {
        cached = value
        prefs(context).edit().putBoolean(KEY_ENABLED, value).apply()
        // Turning the feature off must also drop a code already captured —
        // holding it would be exactly the reading the user just opted out of.
        if (!value) NotificationOtpBus.clear()
    }""", """    private fun isEnabledLocked(context: Context): Boolean =
        cached ?: prefs(context).getBoolean(KEY_ENABLED, false).also { cached = it }

    fun isEnabled(context: Context): Boolean =
        NotificationOtpCaptureLock.withLock { isEnabledLocked(context) }

    /**
     * Holds the capture gate for one complete notification transaction.
     * Opting out waits for an in-flight transaction, then clears its result;
     * queued scans observe the disabled state and do not read notification text.
     */
    fun <T> withCaptureEnabled(context: Context, action: () -> T): T? =
        NotificationOtpCaptureLock.withCaptureEnabled({ isEnabledLocked(context) }, action)

    fun setEnabled(context: Context, value: Boolean) {
        NotificationOtpCaptureLock.setEnabled(
            update = {
                cached = value
                prefs(context).edit().putBoolean(KEY_ENABLED, value).apply()
            },
            onDisabled = {
                // Turning the feature off must also drop every code and match marker.
                if (!value) NotificationOtpBus.forgetAll()
            },
        )
    }""")
patch(otp_source, """    /** The code was used, dismissed, or expired — drop it everywhere at once. */
    fun clear() {
        _latest.value?.let { otp ->
            val key = keyOf(otp)
            synchronized(firstSeen) {
                firstSeen.getOrPut(key) { otp.postedAt }
                retired.add(key)
            }
        }
        _latest.value = null
    }
}""", """    /** The code was used, dismissed, or expired — drop it everywhere at once. */
    fun clear() {
        _latest.value?.let { otp ->
            val key = keyOf(otp)
            synchronized(firstSeen) {
                firstSeen.getOrPut(key) { otp.postedAt }
                retired.add(key)
            }
        }
        _latest.value = null
    }

    /** Forget every in-memory code when the user opts out of notification capture. */
    fun forgetAll() {
        _latest.value = null
        synchronized(firstSeen) {
            firstSeen.clear()
            retired.clear()
        }
    }
}""")
monitor_source = f"core/content/src/main/java/{base}/core/otp/NotificationOtpMonitor.kt"
patch(monitor_source, """    fun process(context: Context, sbn: StatusBarNotification): Boolean {
        // Our own notifications, and anything pinned: a media session, a
""", """    fun process(context: Context, sbn: StatusBarNotification): Boolean =
        NotificationOtpCapture.withCaptureEnabled(context) {
            processEnabled(context, sbn)
        } ?: false

    private fun processEnabled(context: Context, sbn: StatusBarNotification): Boolean {
        // Our own notifications, and anything pinned: a media session, a
""")
# Serialize UI-side OTP dismissal/expiry with the capture gate as well.
# Otherwise clear() can read the current code, lose a race to forgetAll(),
# and reinsert its match marker after opt-out has completed.
patch(otp_source, """    /** The code was used, dismissed, or expired — drop it everywhere at once. */
    fun clear() {
        _latest.value?.let { otp ->
            val key = keyOf(otp)
            synchronized(firstSeen) {
                firstSeen.getOrPut(key) { otp.postedAt }
                retired.add(key)
            }
        }
        _latest.value = null
    }

    /** Forget every in-memory code when the user opts out of notification capture. */
    fun forgetAll() {
        _latest.value = null
        synchronized(firstSeen) {
            firstSeen.clear()
            retired.clear()
        }
    }""", """    /** The code was used, dismissed, or expired — drop it everywhere at once. */
    fun clear() = NotificationOtpCaptureLock.withLock {
        _latest.value?.let { otp ->
            val key = keyOf(otp)
            synchronized(firstSeen) {
                firstSeen.getOrPut(key) { otp.postedAt }
                retired.add(key)
            }
        }
        _latest.value = null
    }

    /** Forget every in-memory code when the user opts out of notification capture. */
    fun forgetAll() = NotificationOtpCaptureLock.withLock {
        _latest.value = null
        synchronized(firstSeen) {
            firstSeen.clear()
            retired.clear()
        }
    }""")
otp_test = f"core/content/src/test/java/{base}/core/otp/NotificationOtpSeenTest.kt"
patch(otp_test, """package com.wasimaster.wmkeyboard.core.otp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
""", """package com.wasimaster.wmkeyboard.core.otp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
""")
patch(otp_test, """    @Test fun aUsedCodeStillCounts() {
        val at = 4_000_000L
        arrived("KX4Q9Z", at)
        NotificationOtpBus.clear()
        assertTrue(NotificationOtpBus.seenWithin("kx4q9z", at + 5_000L))
    }
}""", """    @Test fun aUsedCodeStillCounts() {
        val at = 4_000_000L
        arrived("KX4Q9Z", at)
        NotificationOtpBus.clear()
        assertTrue(NotificationOtpBus.seenWithin("kx4q9z", at + 5_000L))
    }

    @Test fun optingOutForgetsAllRecentlySeenCodes() {
        NotificationOtpBus.forgetAll()
        val at = 5_000_000L
        arrived("ABC123", at)
        arrived("ZX9Y8W", at + 1L)
        NotificationOtpBus.forgetAll()
        assertFalse(NotificationOtpBus.seenWithin("ABC123", at + 5_000L))
        assertFalse(NotificationOtpBus.seenWithin("ZX9Y8W", at + 5_000L))
        assertNull(NotificationOtpBus.latest.value)
    }

    @Test fun optingOutWaitsForInFlightCaptureAndErasesIt() {
        NotificationOtpBus.forgetAll()
        var enabled = true
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>(null)
        val captureResult = AtomicReference<Boolean?>(null)
        val processing = Thread {
            try {
                captureResult.set(
                    NotificationOtpCaptureLock.withCaptureEnabled({ enabled }) {
                        entered.countDown()
                        check(release.await(5, TimeUnit.SECONDS))
                        arrived("AB1234", 6_000_000L)
                        true
                    },
                )
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        processing.start()
        assertTrue(entered.await(5, TimeUnit.SECONDS))

        val disableStarted = CountDownLatch(1)
        val disableFinished = CountDownLatch(1)
        val disabling = Thread {
            disableStarted.countDown()
            NotificationOtpCaptureLock.setEnabled(
                update = { enabled = false },
                onDisabled = { NotificationOtpBus.forgetAll() },
            )
            disableFinished.countDown()
        }
        disabling.start()
        assertTrue(disableStarted.await(5, TimeUnit.SECONDS))
        assertFalse(disableFinished.await(500, TimeUnit.MILLISECONDS))

        release.countDown()
        processing.join(5_000L)
        disabling.join(5_000L)
        assertFalse(processing.isAlive)
        assertFalse(disabling.isAlive)
        assertNull(failure.get())
        assertTrue(captureResult.get() == true)
        assertFalse(enabled)
        assertNull(NotificationOtpBus.latest.value)
        assertFalse(NotificationOtpBus.seenWithin("AB1234", 6_000_005L))

        var queuedReadExecuted = false
        val queuedResult = NotificationOtpCaptureLock.withCaptureEnabled({ enabled }) {
            queuedReadExecuted = true
            true
        }
        assertNull(queuedResult)
        assertFalse(queuedReadExecuted)
    }

    @Test fun optingOutSerializesConcurrentDismissalAndErasesMarkers() {
        NotificationOtpBus.forgetAll()
        val at = 7_000_000L
        arrived("CD5678", at)
        val gateEntered = CountDownLatch(1)
        val releaseGate = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>(null)
        val gateHolder = Thread {
            try {
                NotificationOtpCaptureLock.withLock {
                    gateEntered.countDown()
                    check(releaseGate.await(5, TimeUnit.SECONDS))
                }
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        gateHolder.start()
        assertTrue(gateEntered.await(5, TimeUnit.SECONDS))

        val clearStarted = CountDownLatch(1)
        val clearFinished = CountDownLatch(1)
        val disableStarted = CountDownLatch(1)
        val disableFinished = CountDownLatch(1)
        val clearing = Thread {
            try {
                clearStarted.countDown()
                NotificationOtpBus.clear()
                clearFinished.countDown()
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        val disabling = Thread {
            try {
                disableStarted.countDown()
                NotificationOtpCaptureLock.setEnabled(
                    update = {},
                    onDisabled = { NotificationOtpBus.forgetAll() },
                )
                disableFinished.countDown()
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        clearing.start()
        disabling.start()
        assertTrue(clearStarted.await(5, TimeUnit.SECONDS))
        assertTrue(disableStarted.await(5, TimeUnit.SECONDS))
        assertFalse(clearFinished.await(500, TimeUnit.MILLISECONDS))
        assertFalse(disableFinished.await(500, TimeUnit.MILLISECONDS))

        releaseGate.countDown()
        assertTrue(clearFinished.await(5, TimeUnit.SECONDS))
        assertTrue(disableFinished.await(5, TimeUnit.SECONDS))
        gateHolder.join(5_000L)
        clearing.join(5_000L)
        disabling.join(5_000L)
        assertFalse(gateHolder.isAlive)
        assertFalse(clearing.isAlive)
        assertFalse(disabling.isAlive)
        assertNull(failure.get())
        assertNull(NotificationOtpBus.latest.value)
        assertFalse(NotificationOtpBus.seenWithin("CD5678", at + 5_000L))
    }
}""")
otp_test_content = (root / otp_test).read_text(encoding="utf-8")
if (
    "fun optingOutForgetsAllRecentlySeenCodes()" not in otp_test_content
    or "fun optingOutWaitsForInFlightCaptureAndErasesIt()" not in otp_test_content
    or "NotificationOtpCaptureLock.withCaptureEnabled({ enabled })" not in otp_test_content
    or "NotificationOtpCaptureLock.setEnabled(" not in otp_test_content
    or "fun optingOutSerializesConcurrentDismissalAndErasesMarkers()" not in otp_test_content
):
    raise RuntimeError("Both OTP regressions must exercise the shared capture gate")
otp_source_content = (root / otp_source).read_text(encoding="utf-8")
monitor_content = (root / monitor_source).read_text(encoding="utf-8")
for contract in (
    "NotificationOtpCaptureLock.withCaptureEnabled({ isEnabledLocked(context) }, action)",
    "NotificationOtpCaptureLock.setEnabled(",
    "if (!value) NotificationOtpBus.forgetAll()",
    "fun clear() = NotificationOtpCaptureLock.withLock {",
    "fun forgetAll() = NotificationOtpCaptureLock.withLock {",
):
    if contract not in otp_source_content:
        raise RuntimeError(f"OTP production opt-out wiring changed: {contract}")
if "NotificationOtpCapture.withCaptureEnabled(context)" not in monitor_content:
    raise RuntimeError("OTP monitor no longer gates each notification transaction")
# Upstream NPU settings still import two icons from the removed extended
# Material Icons library. Use the existing local Material Symbols instead.
npu = f"app/src/main/java/{base}/app/NpuBuildSettings.kt"
kotlin_package = base.replace("/", ".")
for icon in ("Memory", "Speed"):
    patch(npu, f"import androidx.compose.material.icons.outlined.{icon}", f"import {kotlin_package}.core.icons.symbols.outlined.{icon}")
# Check the actual generated imports, not only the source patch anchors.
for line in (root / npu).read_text(encoding="utf-8").splitlines():
    if line.startswith("import ") and "/" in line:
        raise RuntimeError(f"Invalid Kotlin import: {line}")
# Actual provider actions: no mock completion. Keep all existing actions available.
patch(f"{tools}/AiActions.kt", '    const val CUSTOM_ID = "builtin_custom"', '''    const val CUSTOM_ID = "builtin_custom"
    const val HBX_BULLETS_ID = "hbx_bullets"
    const val HBX_TABLE_ID = "hbx_table"''')
patch(f"{tools}/AiActions.kt", """        AiActionSpec(
            id = CUSTOM_ID,""", """        AiActionSpec(
            id = HBX_BULLETS_ID,
            name = "Marcador",
            task = "organize the supplied text into concise bullet points in its original language; preserve facts and never invent details.",
        ),
        AiActionSpec(
            id = HBX_TABLE_ID,
            name = "Tabela",
            task = "organize only the supplied information in a readable Markdown table; use the original language and mark unknown information as unavailable.",
        ),
        AiActionSpec(
            id = CUSTOM_ID,""")
patch("app/src/main/res/values/strings_clipboard.xml", """    <string name="clipboard_detect_sensitive_subtitle">Also treat a clip that looks like a generated password, or a code that a notification just brought, as sensitive, not only the clips that the copying app marks</string>
    <string name="clipboard_detect_sensitive_info">Most password managers are older than the sensitive mark of Android. The keyboard looks for their passwords on your device, and the test is narrow on purpose. A clip matches only when the whole clip is one long token mixing capital letters, small letters, digits and symbols. A bare number or code counts only when a notification brought that same code in the last 10 minutes, which needs notification access for one-time codes. Any other number or code, such as one copied out of a game, is kept like any other clip. Sentences, links and email addresses never match.</string>""", """    <string name="clipboard_detect_sensitive_subtitle">Also treat generated passwords and standalone 4–8 character codes containing a digit as sensitive, even without notification access</string>
    <string name="clipboard_detect_sensitive_info">Most password managers are older than the sensitive mark of Android. The keyboard detects generated passwords and standalone uppercase/digit tokens of 4–8 characters containing at least one digit, even when notification access is off. This deliberately favors privacy and may also hide short order, game or reference IDs from clipboard history. Four-digit years from 1900 to 2099, sentences, links and email addresses do not match. The original copy remains available on the Android clipboard for immediate pasting.</string>""")
# Built-in local proofreading uses only the selected field and a compact prompt.
# Keep the original engine and the editor's existing replacement guards.
service = f"feature/ime/src/main/java/{base}/ime/WMKeyboardService.kt"
patch(service, """        // Our own read of the text, for the password managers that predate the
        // flag, and for a bare code only when a notification brought that very
        // code in the last few minutes: a number copied out of a game or an
        // order code is the same shape, and "Never save it" dropped every one
        // (Telegram). With notification access off, nothing matches.
        val detecting = handling != SensitiveClipHandling.KEEP && state.settings.clipboard.detectSensitive
        val looksSecret = detecting && (
            ClipSensitivity.looksSecretToKeepOut(text) ||
                ClipSensitivity.isBareCode(text.trim()) &&
                com.wasimaster.wmkeyboard.core.otp.NotificationOtpBus.seenWithin(text.trim(), System.currentTimeMillis())
            )""", """        // Protect OTP-shaped bare codes even when optional notification access
        // is off. This may also hide standalone order/game/reference IDs.
        val detecting = handling != SensitiveClipHandling.KEEP && state.settings.clipboard.detectSensitive
        val looksSecret = ClipSensitivity.shouldProtectHistory(text, detecting)""")
patch(service, """        val flagged = marked && handling != SensitiveClipHandling.KEEP
        if (flagged && handling == SensitiveClipHandling.NEVER_SAVE) {
            ClipboardDiagnostics.onSensitiveDrop()
            return
        }""", """        val flagged = marked && handling != SensitiveClipHandling.KEEP
        val detecting = handling != SensitiveClipHandling.KEEP && state.settings.clipboard.detectSensitive
        val looksSecret = ClipSensitivity.shouldProtectHistory(text, detecting)
        if ((flagged || looksSecret) && handling == SensitiveClipHandling.NEVER_SAVE) {
            ClipboardDiagnostics.onSensitiveDrop()
            return
        }""")
patch(service, "val ruled = if (secureKept || flagged) text else tidyCopy(text, state.settings.clipboard)",
              "val ruled = if (secureKept || flagged || looksSecret) text else tidyCopy(text, state.settings.clipboard)")
patch(service, "val added = clipboardStore.add(tidied, sensitive = secureCopyMasked(state) || flagged) ?: return",
              "val added = clipboardStore.add(tidied, sensitive = secureCopyMasked(state) || flagged || looksSecret) ?: return")
patch(service, "import com.wasimaster.wmkeyboard.core.tools.AiPrompts",
      "import com.wasimaster.wmkeyboard.core.tools.AiPrompts\nimport com.wasimaster.wmkeyboard.core.tools.HbxProofreading")
patch(service, """        val modelId = effectiveLocalModelId(settings)
        val modelFile = effectiveLocalModelFile(settings)
            ?: throw IOException(getString(R.string.ime_ai_error_model_missing))
        val implicitThink = isReasoningModel(modelId)
        val startedAt = SystemClock.uptimeMillis()
        var lastPartialAt = 0L
        val text = AiToolLoop.run(""",
      """        if (!generated && !action.rawPrompt && action.id == BuiltInAiActions.FIX_GRAMMAR_ID &&
            action.task == BuiltInAiActions.byId(BuiltInAiActions.FIX_GRAMMAR_ID)?.task
        ) {
            HbxProofreading.greeting(source)?.let { return AiClient.Completion(it) }
            val file = effectiveLocalModelFile(settings)
                ?: throw IOException(getString(R.string.ime_ai_error_model_missing))
            val raw = LocalLlmEngine.generate(
                context = applicationContext, modelFile = file,
                backend = settings.ai.localBackend, contextTokens = settings.ai.localContextTokens,
                system = HbxProofreading.SYSTEM, user = source,
            )
            return AiClient.Completion(HbxProofreading.finalText(raw, source)
                ?: throw IOException("O modelo não entregou uma revisão pronta para substituir. Tente outro modelo."))
        }
        val modelId = effectiveLocalModelId(settings)
        val modelFile = effectiveLocalModelFile(settings)
            ?: throw IOException(getString(R.string.ime_ai_error_model_missing))
        val implicitThink = isReasoningModel(modelId)
        val startedAt = SystemClock.uptimeMillis()
        var lastPartialAt = 0L
        val text = AiToolLoop.run(""")
dest = root / f"{tools}/HbxProofreading.kt"
dest.write_text((Path(__file__).parent / dest.name).read_text(encoding="utf-8"), encoding="utf-8")
patch(f"{ime}/AiPanel.kt",
      "                rememberModelDownload()?.let { ModelDownloadProgress(it, wide = false) }\n                ActionChips(actions, onAction, enabled = state.aiHasText, focused = focusedResult)",
      "                rememberModelDownload()?.let { ModelDownloadProgress(it, wide = false) }\n                HbxWritingMenu(actions, onAction, enabled = state.aiHasText, focused = focusedResult)")
# The visual menu remains visible before provider setup, but existing
# setup gates still prevent all provider actions until ready.
patch(f"{ime}/AiPanel.kt",
      """                val setupText = if (BuildConfig.ENABLE_LOCAL_LLM) {""",
      """                HbxWritingMenu(actions, onAction, enabled = false, focused = null, providerReady = false)
                Spacer(Modifier.height(6.dp))
                val setupText = if (BuildConfig.ENABLE_LOCAL_LLM) {""")
patch(f"{ime}/AiPanel.kt",
      """                val download = rememberModelDownload()
                if (download != null) {""",
      """                HbxWritingMenu(actions, onAction, enabled = false, focused = null, providerReady = false)
                Spacer(Modifier.height(6.dp))
                val download = rememberModelDownload()
                if (download != null) {""")
dest = root / f"{ime}/HbxWritingMenu.kt"
dest.write_text((Path(__file__).parent / "HbxWritingMenu.kt").read_text(encoding="utf-8"), encoding="utf-8")
test = root / f"app/src/test/java/{base}/core/tools/HbxProofreadingTest.kt"
test.write_text((Path(__file__).parent / test.name).read_text(encoding="utf-8"), encoding="utf-8")
clipboard_test = root / f"app/src/test/java/{base}/core/clipboard/HbxNextClipboardTest.kt"
clipboard_test.parent.mkdir(parents=True, exist_ok=True)
clipboard_test.write_text((Path(__file__).parent / clipboard_test.name).read_text(encoding="utf-8"), encoding="utf-8")
patch(f"app/src/test/java/{base}/core/clipboard/HbxNextClipboardTest.kt",
      '        assertTrue(ClipSensitivity.shouldProtectHistory("G4K7QP", detectionEnabled = true))',
      '        assertTrue(ClipSensitivity.shouldProtectHistory("G4K7QP", detectionEnabled = true))\\n        assertTrue(ClipSensitivity.shouldProtectHistory("g4k7qp", detectionEnabled = true))\\n        assertTrue(ClipSensitivity.shouldProtectHistory("ab12cd", detectionEnabled = true))')
editing_test = root / f"app/src/test/java/{base}/core/layout/HbxNextEditingTest.kt"
editing_test.parent.mkdir(parents=True, exist_ok=True)
editing_test.write_text((Path(__file__).parent / editing_test.name).read_text(encoding="utf-8"), encoding="utf-8")
print("HBX Next prepared; isolated package; source, tests and upstream license retained.")

# Isolate the native updater from upstream and official beta20; retain native signature checks.
patch("app/src/main/java/com/wasimaster/wmkeyboard/app/updates/GithubRelease.kt", "const val REPO = \"wasi-master/WMKeyboard\"", "const val REPO = \"helbermoura2/teclado-br-publico\"")
patch("app/src/main/java/com/wasimaster/wmkeyboard/app/updates/GithubRelease.kt", "releases?per_page=5\"", "releases?per_page=30\"")
patch("app/src/main/java/com/wasimaster/wmkeyboard/app/updates/UpdatePrefs.kt", "const val DEFAULT_PRERELEASES = false", "const val DEFAULT_PRERELEASES = true")
patch("app/src/main/java/com/wasimaster/wmkeyboard/app/updates/UpdatePrefs.kt", "private const val FILE_NAME = \"app_updates\"", "private const val FILE_NAME = \"hbx_next_updates\"")
patch("app/src/github/java/com/wasimaster/wmkeyboard/app/updates/ApkDownload.kt", "private const val DIR = \"updates\"", "private const val DIR = \"hbx_next_updates\"")
patch("app/src/main/java/com/wasimaster/wmkeyboard/app/updates/GithubUpdateChecker.kt", "    private val cache: ReleaseCache,\n", "    private val cache: ReleaseCache,\n    private val releaseFilter: (List<GithubRelease>) -> List<GithubRelease> = { it },\n")
patch("app/src/main/java/com/wasimaster/wmkeyboard/app/updates/GithubUpdateChecker.kt", "            releases = releases,", "            releases = releaseFilter(releases),")
patch("app/src/github/java/com/wasimaster/wmkeyboard/app/updates/GithubUpdateManager.kt", "        cache = ReleaseFileCache(ApkStaging.listCache(context)),", "        cache = ReleaseFileCache(ApkStaging.listCache(context)),\n        releaseFilter = HbxNextUpdateChannel::eligible,")
patch("app/src/main/java/com/wasimaster/wmkeyboard/app/updates/UpdateUi.kt", "    val title = R.string.update_row_check_title\n    WmRow(\n        title = stringResource(title),", "    val title = R.string.update_row_check_title\n    WmRow(\n        title = \"ATUALIZAR\",")
(root / "app/src/main/java/com/wasimaster/wmkeyboard/app/updates/HbxNextUpdateChannel.kt").write_text((Path(__file__).parent / "HbxNextUpdateChannel.kt").read_text(encoding="utf-8"), encoding="utf-8")
(root / "app/src/test/java/com/wasimaster/wmkeyboard/app/updates/HbxNextUpdateChannelTest.kt").write_text((Path(__file__).parent / "HbxNextUpdateChannelTest.kt").read_text(encoding="utf-8"), encoding="utf-8")

# The pinned upstream has an ordinary Robolectric test, but declares its
# dependency only inside the docShots flag (which filters out ordinary tests).
# Add the existing catalog dependency to the normal test classpath only.
patch("app/build.gradle.kts", "    testImplementation(libs.junit)\n", "    testImplementation(libs.junit)\n    testImplementation(libs.robolectric)\n")

# Always expose the existing native update state machine on settings home.
patch(f"app/src/main/java/{base}/app/updates/UpdateUi.kt",
      "            UpdateCardKind.NONE -> Unit",
      """            UpdateCardKind.NONE -> UpdateCardFrame(
                title = "ATUALIZAR APLICATIVO",
                body = "Versão instalada: " + BuildConfig.VERSION_NAME + " · " + stringResource(shown.checkSubtitle()),
                modifier = modifier,
                busy = shown == UpdateState.Checking,
            ) {
                Button(
                    onClick = { updater.check(userAsked = true) },
                    enabled = shown != UpdateState.Checking && shown != UpdateState.Unsupported,
                ) { Text("Verificar atualizações") }
            }""")
# Manual checks should give immediate feedback even if a background check is running.
patch(f"app/src/github/java/{base}/app/updates/GithubUpdateManager.kt",
      "        if (running?.isActive == true) return\n        val app = context.applicationContext\n        val prefs = UpdatePrefs(app)\n        if (_switching.value)",
      """        if (running?.isActive == true) {
            if (userAsked && (_state.value == UpdateState.Idle || _state.value is UpdateState.UpToDate || _state.value is UpdateState.Failed)) {
                val previous = running
                _state.value = UpdateState.Checking
                running = scope.launch {
                    previous?.join()
                    runCheck(context.applicationContext, UpdatePrefs(context.applicationContext), true, allowPrompt)
                }
            }
            return
        }
        val app = context.applicationContext
        val prefs = UpdatePrefs(app)
        if (_switching.value)""")
