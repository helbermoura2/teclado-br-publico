// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import org.junit.Test;
import static org.junit.Assert.*;
/** Ortografia usa o modelo gratuito mais forte de cada provedor. Sem rede. */
public final class ProofModelsPolicyTest {
    @Test public void proofModelsAreTheStrongFreeOnes() {
        // llama-3.3-70b-versatile saiu do plano gratuito da Groq em ago/2026;
        // o substituto oficial gratuito é o gpt-oss-120b.
        assertEquals("openai/gpt-oss-120b",GroqClient.PROOF_MODEL);
        assertEquals("meta/llama-3.3-70b-instruct",NvidiaClient.PROOF_MODEL);
        assertEquals("meta-llama/llama-3.3-70b-instruct:free",
            OpenRouterClient.PROOF_MODEL);
        assertEquals("glm-4.7-flash",ZaiClient.MODEL);
        // Gemini continua por último na cascata, modelo flash.
        assertTrue(GeminiClient.MODEL.endsWith("-flash"));
    }
    @Test public void proofModelsAcceptedAndOthersRejected() {
        new GroqClient("fake-test-key",GroqClient.PROOF_MODEL,()->false);
        new NvidiaClient("fake-test-key",NvidiaClient.PROOF_MODEL,()->false);
        new OpenRouterClient("fake-test-key",OpenRouterClient.PROOF_MODEL,()->false);
        boolean rejected=false;
        try {new GroqClient("fake","llama-3.3-70b-versatile",()->false);}
        catch(IllegalArgumentException e){rejected=true;}
        assertTrue("llama saiu do free da Groq, não pode voltar",rejected);
        rejected=false;
        try {new NvidiaClient("fake","meta/llama-3.3-70b-instruct-pago",()->false);}
        catch(IllegalArgumentException e){rejected=true;}
        assertTrue(rejected);
        rejected=false;
        try {new OpenRouterClient("fake",
            "meta-llama/llama-3.3-70b-instruct",()->false);}
        catch(IllegalArgumentException e){rejected=true;}
        assertTrue("sem :free seria pago",rejected);
    }
}
