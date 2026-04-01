package com.jlaude.adapters.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class CredentialsReaderTest {

    @TempDir
    Path tempDir;

    @Test
    void readsValidCredentials() throws Exception {
        var credFile = tempDir.resolve(".credentials.json");
        Files.writeString(credFile, """
                {
                  "claudeAiOauth": {
                    "accessToken": "acc-token-123",
                    "refreshToken": "ref-token-456",
                    "expiresAt": 1712000000000
                  }
                }
                """);

        var result = CredentialsReader.read(credFile);

        assertThat(result).isPresent();
        assertThat(result.get().accessToken()).isEqualTo("acc-token-123");
        assertThat(result.get().refreshToken()).isEqualTo("ref-token-456");
        assertThat(result.get().expiresAt()).isEqualTo(1712000000000L);
    }

    @Test
    void returnsEmptyForMissingFile() {
        var result = CredentialsReader.read(tempDir.resolve("nonexistent.json"));
        assertThat(result).isEmpty();
    }

    @Test
    void returnsEmptyForMalformedJson() throws Exception {
        var credFile = tempDir.resolve(".credentials.json");
        Files.writeString(credFile, "not json");

        var result = CredentialsReader.read(credFile);
        assertThat(result).isEmpty();
    }

    @Test
    void returnsEmptyWhenOauthSectionMissing() throws Exception {
        var credFile = tempDir.resolve(".credentials.json");
        Files.writeString(credFile, """
                {
                  "someOtherKey": "value"
                }
                """);

        var result = CredentialsReader.read(credFile);
        assertThat(result).isEmpty();
    }
}
