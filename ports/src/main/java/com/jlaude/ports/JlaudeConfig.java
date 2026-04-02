package com.jlaude.ports;

import com.jlaude.domain.model.PermissionLevel;

import java.util.Map;
import java.util.Optional;

public record JlaudeConfig(
        String apiKey,
        String model,
        Map<String, PermissionLevel> toolPermissions,
        Optional<String> systemPrompt,
        AuthMode authMode,
        String permissionMode
) {
    public String effectivePermissionMode() {
        return permissionMode != null && !permissionMode.isBlank()
                ? permissionMode : "default";
    }
}
