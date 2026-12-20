// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;

import org.junit.Test;
import static org.junit.Assert.*;
/** Static allowlist checks: existing Gemma slot must never be discarded. */
public final class OfflineSlotsPolicyTest {
    @Test public void threeStableSlots() {
        assertEquals(3,ModelStore.SLOTS.length);
        assertEquals("existing",ModelStore.SLOTS[0]);
        assertEquals("qwen35-2b",ModelStore.SLOTS[1]);
        assertEquals("gemma4-e4b",ModelStore.SLOTS[2]);
    }
    @Test public void invalidSlotRejected() {
        try {ModelStore.label("../unsafe");fail("Unexpected slot");}
        catch(IllegalArgumentException expected){}
    }
    @Test public void footerNamesTheActualFileNotTheSlot() {
        // 20/12/2026: Qwen importado na posição legada e o rodapé dizia
        // "Modelo atual (Gemma 4 E2B) · Qwen_Qwen3.5-2B-Q4_K_M.gguf".
        assertEquals("Qwen_Qwen3.5-2B-Q4_K_M.gguf · 1331 MB",
            ModelStore.describe("Qwen_Qwen3.5-2B-Q4_K_M.gguf",1331L*1048576));
        assertFalse(ModelStore.describe("Qwen_Qwen3.5-2B-Q4_K_M.gguf",1).contains("Gemma"));
        assertEquals("GGUF local (sem nome registrado) · 10 MB",
            ModelStore.describe("",10L*1048576));
        for(String slot:ModelStore.SLOTS) {
            assertFalse(ModelStore.label(slot).contains("Gemma"));
            assertFalse(ModelStore.label(slot).contains("Qwen"));
        }
    }
}
