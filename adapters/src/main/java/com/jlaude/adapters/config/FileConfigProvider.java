package com.jlaude.adapters.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.jlaude.domain.model.PermissionLevel;
import com.jlaude.ports.AuthMode;
import com.jlaude.ports.ConfigProvider;
import com.jlaude.ports.JlaudeConfig;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

public class FileConfigProvider implements ConfigProvider {

    private static final String DEFAULT_MODEL = "claude-sonnet-4-6";

    private final Path configFile;
    private final ObjectMapper mapper;

    public FileConfigProvider(Path configFile) {
        this.configFile = configFile;
        this.mapper = new ObjectMapper()
                .setSerializationInclusion(JsonInclude.Include.NON_NULL)
                .enable(SerializationFeature.INDENT_OUTPUT);
    }

    @Override
    public JlaudeConfig load() {
        if (!Files.exists(configFile)) {
            return defaultConfig();
        }
        try {
            var node = mapper.readTree(configFile.toFile());
            var apiKey = node.has("apiKey") && !node.get("apiKey").isNull()
                    ? node.get("apiKey").asText()
                    : envApiKey();
            var model = node.has("model") && !node.get("model").isNull()
                    ? node.get("model").asText()
                    : DEFAULT_MODEL;
            Map<String, PermissionLevel> perms = Map.of();
            if (node.has("toolPermissions") && node.get("toolPermissions").isObject()) {
                var permsNode = node.get("toolPermissions");
                var builder = new java.util.HashMap<String, PermissionLevel>();
                permsNode.fields().forEachRemaining(entry ->
                        builder.put(entry.getKey(), PermissionLevel.valueOf(entry.getValue().asText())));
                perms = Map.copyOf(builder);
            }
            Optional<String> sysPrompt = node.has("systemPrompt") && !node.get("systemPrompt").isNull()
                    ? Optional.of(node.get("systemPrompt").asText())
                    : Optional.empty();
            AuthMode authMode = null;
            if (node.has("authMode") && !node.get("authMode")
                                             .isNull()) {
                authMode = switch ( node.get("authMode")
                                        .asText() ) {
                    case "oauth", "OAUTH" -> AuthMode.OAUTH;
                    case "api_key", "API_KEY" -> AuthMode.API_KEY;
                    default -> null;
                };
            }

            String permissionMode = node.has("permissionMode") && !node.get("permissionMode").isNull()
                    ? node.get("permissionMode").asText()
                    : null;

            return new JlaudeConfig(apiKey, model, perms, sysPrompt, authMode, permissionMode);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read config: " + configFile, e);
        }
    }

    @Override
    public void save(JlaudeConfig config) {
        try {
            Files.createDirectories(configFile.getParent());
            var node = mapper.createObjectNode();
            node.put("apiKey", config.apiKey());
            node.put("model", config.model());
            var permsNode = node.putObject("toolPermissions");
            config.toolPermissions().forEach((k, v) -> permsNode.put(k, v.name()));
            config.systemPrompt().ifPresentOrElse(
                    sp -> node.put("systemPrompt", sp),
                    () -> node.putNull("systemPrompt"));
            if (config.authMode() != null) {
                node.put("authMode", config.authMode()
                                           .name());
            }
            if (config.permissionMode() != null) {
                node.put("permissionMode", config.permissionMode());
            }
            mapper.writeValue(configFile.toFile(), node);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to save config: " + configFile, e);
        }
    }

    private JlaudeConfig defaultConfig() {
        return new JlaudeConfig(envApiKey(), DEFAULT_MODEL, Map.of(), Optional.empty(), null, null);
    }

    private String envApiKey() {
        var key = System.getenv("ANTHROPIC_API_KEY");
        return key != null ? key : "";
    }
}
