package com.jlaude.domain.model;

public record ToolUseEnd(String toolId, String input) implements StreamEvent {}
