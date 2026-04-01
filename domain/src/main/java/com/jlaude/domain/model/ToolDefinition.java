package com.jlaude.domain.model;

public record ToolDefinition(
        String name,
        String displayName,
        String description,
        String inputSchema,
        PermissionLevel requiredPermission
) {}
