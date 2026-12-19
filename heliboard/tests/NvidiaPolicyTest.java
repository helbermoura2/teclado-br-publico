// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai;
import org.junit.Test;
import static org.junit.Assert.*;
import java.net.SocketTimeoutException;
/** No real key and no external network. */
public final class NvidiaPolicyTest {
    @Test public void acceptsOnlyKnownNemotronModels() {
        new NvidiaClient("fake-test-key",()->false);
        new NvidiaClient("http://127.0.0.1:9/v1/chat/completions","fake-test-key",
            NvidiaClient.ULTRA,()->false,1000);
        boolean rejected=false;
        try {new NvidiaClient("http://127.0.0.1:9/v1/chat/completions","fake",
            "charged/model",()->false,1000);}
        catch(IllegalArgumentException e){rejected=true;}
        assertTrue(rejected);
    }
    @Test public void rejectsExternalHttpEndpoint() {
        boolean rejected=false;
        try {
            new NvidiaClient("http://bad.example/steal","fake-test-key",
                NvidiaClient.MODEL,()->false,1000);
        }catch(IllegalArgumentException e){rejected=true;}
        assertTrue(rejected);
    }
    @Test public void sanitizedErrorsDoNotIncludeSecrets() {
        assertTrue(NvidiaClient.diagnostic(new NvidiaClient.Failure(429)).contains("429"));
        String message=NvidiaClient.diagnostic(
            new SocketTimeoutException("secret fake-user-prompt"));
        assertFalse(message.contains("secret"));
        assertFalse(message.contains("fake-user-prompt"));
    }
}
