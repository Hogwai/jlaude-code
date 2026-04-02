package com.jlaude.app;

import com.jlaude.adapters.config.FileConfigProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class BootstrapTest {

    @TempDir Path tempDir;

    private Path writeConfig(String model) throws IOException {
        var f = tempDir.resolve("config.json");
        Files.writeString(f, """
                {"apiKey":"sk-test","model":"%s","toolPermissions":{},"systemPrompt":null,"authMode":"API_KEY"}
                """.formatted(model));
        return f;
    }

    @Test
    void sessionOverrideReplacesModelWithoutPersisting() throws IOException {
        var configFile = writeConfig("claude-sonnet-4-6");
        var bootstrap = new Bootstrap("claude-opus-4-6", configFile);

        assertThat(bootstrap.resolveModel()).isEqualTo("claude-opus-4-6");

        // config.json must still have the original model
        var reloaded = new FileConfigProvider(configFile).load();
        assertThat(reloaded.model()).isEqualTo("claude-sonnet-4-6");
    }

    @Test
    void noOverrideUsesConfigModel() throws IOException {
        var configFile = writeConfig("claude-sonnet-4-6");
        var bootstrap = new Bootstrap(null, configFile);

        assertThat(bootstrap.resolveModel()).isEqualTo("claude-sonnet-4-6");
    }

    @Test
    void setModelPersistsNewModelToConfig() throws IOException {
        var configFile = writeConfig("claude-sonnet-4-6");
        var bootstrap = new Bootstrap(null, configFile);

        bootstrap.setModel("claude-opus-4-6");

        var reloaded = new FileConfigProvider(configFile).load();
        assertThat(reloaded.model()).isEqualTo("claude-opus-4-6");
    }

    @Test
    void setModelPreservesOtherConfigFields() throws IOException {
        var configFile = writeConfig("claude-sonnet-4-6");
        var bootstrap = new Bootstrap(null, configFile);

        bootstrap.setModel("claude-opus-4-6");

        var reloaded = new FileConfigProvider(configFile).load();
        assertThat(reloaded.apiKey()).isEqualTo("sk-test");
    }
}
