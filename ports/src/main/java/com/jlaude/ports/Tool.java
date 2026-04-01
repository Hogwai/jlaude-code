package com.jlaude.ports;

import com.jlaude.domain.model.PermissionLevel;
import com.jlaude.domain.model.ToolDefinition;
import com.jlaude.domain.model.ToolResult;

public interface Tool {
    String name();
    String displayName();
    String description();
    String inputSchema();
    PermissionLevel requiredPermission();
    ToolResult execute(String input, ToolContext context);

    default ToolDefinition toDefinition() {
        return new ToolDefinition(name(), displayName(), description(), inputSchema(), requiredPermission());
    }
}
