package com.jlaude.adapters.config;

import com.jlaude.domain.model.PermissionLevel;
import com.jlaude.ports.AuthMode;
import com.jlaude.ports.JlaudeConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class FileConfigProviderTest {

    @TempDir
    Path tempDir;

    @Test
    void loadsConfigFromJsonFile() throws IOException {
        var configFile = tempDir.resolve("config.json");
        Files.writeString(configFile, """
                {
                  "apiKey": "sk-test-123",
                  "model": "claude-sonnet-4-5",
                  "toolPermissions": {},
                  "systemPrompt": null
                }
                """);

        var provider = new FileConfigProvider(configFile);
        var config = provider.load();

        assertThat(config.apiKey()).isEqualTo("sk-test-123");
        assertThat(config.model()).isEqualTo("claude-sonnet-4-5");
        assertThat(config.systemPrompt()).isEmpty();
    }

    @Test
    void fallsBackToDefaultsWhenFileNotFound() {
        var configFile = tempDir.resolve("nonexistent.json");
        var provider = new FileConfigProvider(configFile);
        var config = provider.load();

        assertThat(config.model()).isEqualTo("claude-sonnet-4-6");
    }

    @Test
    void savesAndReloadsConfig() {
        var configFile = tempDir.resolve("config.json");
        var provider = new FileConfigProvider(configFile);

        var config = new JlaudeConfig(
                "sk-test-456",
                "claude-opus-4-5",
                Map.of("bash", PermissionLevel.ALWAYS_ALLOW),
                Optional.of("be helpful"),
                null,
                null
        );
        provider.save(config);

        assertThat(configFile).exists();
        var reloaded = provider.load();
        assertThat(reloaded.apiKey()).isEqualTo("sk-test-456");
        assertThat(reloaded.model()).isEqualTo("claude-opus-4-5");
        assertThat(reloaded.toolPermissions()).containsEntry("bash", PermissionLevel.ALWAYS_ALLOW);
        assertThat(reloaded.systemPrompt()).contains("be helpful");
    }

    @Test
    void savesAndLoadsAuthMode() {
        var configFile = tempDir.resolve("config.json");
        var provider = new FileConfigProvider(configFile);

        var config = new JlaudeConfig("", "claude-sonnet-4-5", Map.of(),
                Optional.empty(), AuthMode.OAUTH, null);
        provider.save(config);

        var loaded = provider.load();
        assertThat(loaded.authMode()).isEqualTo(AuthMode.OAUTH);
    }

    @Test
    void loadsNullAuthModeWhenAbsent() {
        var configFile = tempDir.resolve("nonexistent2.json");
        var provider = new FileConfigProvider(configFile);

        var loaded = provider.load();
        assertThat(loaded.authMode()).isNull();
    }
}
