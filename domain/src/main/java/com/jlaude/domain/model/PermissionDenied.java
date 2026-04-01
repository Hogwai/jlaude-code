package com.jlaude.domain.model;

public record PermissionDenied(
        String toolName,
        String toolUseId,
        String input,
        String sessionId
) implements StreamEvent {}
