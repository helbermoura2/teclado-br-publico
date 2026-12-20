// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import org.junit.Test;
import static org.junit.Assert.*;
import java.net.SocketTimeoutException;
/** No real key and no external network. */
public final class ZaiPolicyTest {
    @Test public void acceptsOnlyLockedFreeFlashModel() {
        new ZaiClient("fake-test-key",()->false);
        new ZaiClient("http://127.0.0.1:9/v1/chat/completions","fake-test-key",
            ZaiClient.MODEL,()->false,1000);
        boolean rejected=false;
        try {new ZaiClient("http://127.0.0.1:9/v1/chat/completions","fake",
            "glm-4.7",()->false,1000);}
        catch(IllegalArgumentException e){rejected=true;}
        assertTrue(rejected);
    }
    @Test public void rejectsExternalHttpEndpoint() {
        boolean rejected=false;
        try {
            new ZaiClient("http://bad.example/steal","fake-test-key",
                ZaiClient.MODEL,()->false,1000);
        }catch(IllegalArgumentException e){rejected=true;}
        assertTrue(rejected);
    }
    @Test public void sanitizedErrorsDoNotIncludeSecrets() {
        assertTrue(ZaiClient.diagnostic(new ZaiClient.Failure(429)).contains("429"));
        String message=ZaiClient.diagnostic(
            new SocketTimeoutException("secret fake-user-prompt"));
        assertFalse(message.contains("secret"));
        assertFalse(message.contains("fake-user-prompt"));
    }
}
