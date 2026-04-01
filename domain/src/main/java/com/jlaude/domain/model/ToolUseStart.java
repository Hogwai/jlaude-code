package com.jlaude.domain.model;

public record ToolUseStart(String toolId, String toolName) implements StreamEvent {}
