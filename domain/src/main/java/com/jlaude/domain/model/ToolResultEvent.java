package com.jlaude.domain.model;

public record ToolResultEvent(String toolId, ToolResult result) implements StreamEvent {}
