package com.jlaude.domain.model;

public sealed interface ContentBlock permits TextBlock, ToolUseBlock, ThinkingBlock, ToolResultBlock {
}
