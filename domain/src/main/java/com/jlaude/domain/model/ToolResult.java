package com.jlaude.domain.model;

public sealed interface ToolResult permits ToolSuccess, ToolError {}
