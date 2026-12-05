package com.workspaceba.integration.jira;

import com.workspaceba.exception.JiraException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

@Component
public class JiraTokenCipher {
    private final String encodedKey;
    private final SecureRandom random = new SecureRandom();

    public JiraTokenCipher(@Value("${app.jira.token-encryption-key:}") String encodedKey) {
        this.encodedKey = encodedKey;
    }

    public void requireConfigured() { key(); }

    public String encrypt(String token, String workspaceId) {
        try {
            byte[] nonce = new byte[12];
            random.nextBytes(nonce);
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, nonce, workspaceId);
            return "v1:" + Base64.getEncoder().encodeToString(nonce) + ":"
                    + Base64.getEncoder().encodeToString(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw unavailable();
        }
    }

    public String decrypt(String encrypted, String workspaceId) {
        try {
            String[] parts = encrypted.split(":");
            if (parts.length != 3 || !"v1".equals(parts[0])) throw new IllegalArgumentException();
            byte[] nonce = Base64.getDecoder().decode(parts[1]);
            if (nonce.length != 12) throw new IllegalArgumentException();
            Cipher cipher = cipher(Cipher.DECRYPT_MODE, nonce, workspaceId);
            return new String(cipher.doFinal(Base64.getDecoder().decode(parts[2])), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException | NullPointerException exception) {
            throw unavailable();
        }
    }

    private Cipher cipher(int mode, byte[] nonce, String workspaceId) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key(), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(workspaceId.getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    private SecretKeySpec key() {
        try {
            byte[] bytes = Base64.getDecoder().decode(encodedKey);
            if (bytes.length != 32) throw new IllegalArgumentException();
            return new SecretKeySpec(bytes, "AES");
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new JiraException(HttpStatus.SERVICE_UNAVAILABLE, "JIRA_NOT_CONFIGURED",
                    "Configure JIRA_TOKEN_ENCRYPTION_KEY with a Base64-encoded 32-byte key.");
        }
    }

    private static JiraException unavailable() {
        return new JiraException(HttpStatus.SERVICE_UNAVAILABLE, "JIRA_CREDENTIALS_UNAVAILABLE",
                "Stored Jira credentials could not be read. Restore the encryption key or reconnect Jira.");
    }
}
