package com.jlaude.adapters.auth;

import com.jlaude.ports.AuthMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OAuthAuthProviderTest {

    @TempDir
    Path tempDir;

    @Test
    void returnsAccessTokenFromCredentials() throws Exception {
        var credFile = writeCredentials(tempDir, "acc-123", "ref-456",
                System.currentTimeMillis() + 600_000); // expires in 10 min

        var provider = new OAuthAuthProvider(credFile);

        assertThat(provider.getToken()).isEqualTo("acc-123");
    }

    @Test
    void isValidWhenTokenNotExpired() throws Exception {
        var credFile = writeCredentials(tempDir, "acc-123", "ref-456",
                System.currentTimeMillis() + 600_000); // 10 min from now

        var provider = new OAuthAuthProvider(credFile);

        assertThat(provider.isValid()).isTrue();
    }

    @Test
    void isInvalidWhenTokenExpiresSoon() throws Exception {
        var credFile = writeCredentials(tempDir, "acc-123", "ref-456",
                System.currentTimeMillis() + 60_000); // 1 min from now (< 5 min buffer)

        var provider = new OAuthAuthProvider(credFile);

        assertThat(provider.isValid()).isFalse();
    }

    @Test
    void modeIsOAuth() throws Exception {
        var credFile = writeCredentials(tempDir, "acc-123", "ref-456",
                System.currentTimeMillis() + 600_000);

        var provider = new OAuthAuthProvider(credFile);

        assertThat(provider.mode()).isEqualTo(AuthMode.OAUTH);
    }

    @Test
    void throwsWhenCredentialsFileAbsent() {
        assertThatThrownBy(() -> new OAuthAuthProvider(tempDir.resolve("missing.json")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("credentials");
    }

    private static Path writeCredentials(Path dir, String access, String refresh, long expiresAt)
            throws Exception {
        var credFile = dir.resolve(".credentials.json");
        Files.writeString(credFile, """
                {
                  "claudeAiOauth": {
                    "accessToken": "%s",
                    "refreshToken": "%s",
                    "expiresAt": %d
                  }
                }
                """.formatted(access, refresh, expiresAt));
        return credFile;
    }
}
