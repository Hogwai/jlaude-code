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
    private static final String KEY_API_KEY = "apiKey";
    private static final String KEY_MODEL = "model";
    private static final String KEY_TOOL_PERMISSIONS = "toolPermissions";
    private static final String KEY_SYSTEM_PROMPT = "systemPrompt";
    private static final String KEY_AUTH_MODE = "authMode";
    private static final String KEY_PERMISSION_MODE = "permissionMode";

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
            var apiKey = node.has(KEY_API_KEY) && !node.get(KEY_API_KEY)
                                                       .isNull()
                    ? node.get(KEY_API_KEY)
                          .asText()
                    : envApiKey();
            var model = node.has(KEY_MODEL) && !node.get(KEY_MODEL)
                                                    .isNull()
                    ? node.get(KEY_MODEL)
                          .asText()
                    : DEFAULT_MODEL;
            Map<String, PermissionLevel> perms = Map.of();
            if (node.has(KEY_TOOL_PERMISSIONS) && node.get(KEY_TOOL_PERMISSIONS)
                                                      .isObject()) {
                var permsNode = node.get(KEY_TOOL_PERMISSIONS);
                var builder = new java.util.HashMap<String, PermissionLevel>();
                permsNode.fields().forEachRemaining(entry ->
                        builder.put(entry.getKey(), PermissionLevel.valueOf(entry.getValue().asText())));
                perms = Map.copyOf(builder);
            }
            Optional<String> sysPrompt = node.has(KEY_SYSTEM_PROMPT) && !node.get(KEY_SYSTEM_PROMPT)
                                                                             .isNull()
                    ? Optional.of(node.get(KEY_SYSTEM_PROMPT)
                                      .asText())
                    : Optional.empty();
            AuthMode authMode = null;
            if (node.has(KEY_AUTH_MODE) && !node.get(KEY_AUTH_MODE)
                                                .isNull()) {
                authMode = switch ( node.get(KEY_AUTH_MODE)
                                        .asText() ) {
                    case "oauth", "OAUTH" -> AuthMode.OAUTH;
                    case "api_key", "API_KEY" -> AuthMode.API_KEY;
                    default -> null;
                };
            }

            String permissionMode = node.has(KEY_PERMISSION_MODE) && !node.get(KEY_PERMISSION_MODE)
                                                                          .isNull()
                    ? node.get(KEY_PERMISSION_MODE)
                          .asText()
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
            node.put(KEY_API_KEY, config.apiKey());
            node.put(KEY_MODEL, config.model());
            var permsNode = node.putObject(KEY_TOOL_PERMISSIONS);
            config.toolPermissions().forEach((k, v) -> permsNode.put(k, v.name()));
            config.systemPrompt().ifPresentOrElse(
                    sp -> node.put(KEY_SYSTEM_PROMPT, sp),
                    () -> node.putNull(KEY_SYSTEM_PROMPT));
            if (config.authMode() != null) {
                node.put(KEY_AUTH_MODE, config.authMode()
                                              .name());
            }
            if (config.permissionMode() != null) {
                node.put(KEY_PERMISSION_MODE, config.permissionMode());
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
        var key = System.getenv(JlaudeConfig.ANTHROPIC_API_KEY_ENV);
        return key != null ? key : "";
    }
}
