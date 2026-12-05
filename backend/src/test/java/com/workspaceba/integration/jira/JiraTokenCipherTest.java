package com.workspaceba.integration.jira;

import com.workspaceba.dto.request.JiraConnectRequest;
import com.workspaceba.exception.JiraException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JiraTokenCipherTest {
    private final JiraTokenCipher cipher = new JiraTokenCipher("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");

    @Test
    void encryptionIsRandomizedAndBoundToWorkspace() {
        String first = cipher.encrypt("secret-token", "workspace-a");
        String second = cipher.encrypt("secret-token", "workspace-a");
        assertNotEquals(first, second);
        assertFalse(first.contains("secret-token"));
        assertEquals("secret-token", cipher.decrypt(first, "workspace-a"));
        assertThrows(JiraException.class, () -> cipher.decrypt(first, "workspace-b"));
        assertThrows(JiraException.class, () -> cipher.decrypt(first.substring(0, first.length() - 5) + "AAAAA", "workspace-a"));
    }

    @Test
    void missingOrInvalidKeyFailsClosedAndCredentialsAreRedacted() {
        for (String key : new String[]{"", "invalid!", "dGVzdA=="}) {
            JiraException error = assertThrows(JiraException.class, () -> new JiraTokenCipher(key).encrypt("secret", "w"));
            assertEquals("JIRA_NOT_CONFIGURED", error.getCode());
        }
        assertFalse(new JiraConnectRequest("url", "private-email", "secret-token", null).toString().contains("secret-token"));
        assertFalse(new JiraConnectRequest("url", "private-email", "secret-token", null).toString().contains("private-email"));
    }
}
