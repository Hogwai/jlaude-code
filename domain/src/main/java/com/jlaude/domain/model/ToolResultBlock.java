package com.jlaude.domain.model;

public record ToolResultBlock(String toolUseId, String content, boolean isError) implements ContentBlock {}
