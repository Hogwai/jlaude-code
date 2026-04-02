package com.jlaude.domain.model;

public sealed interface Message permits UserMessage, AssistantMessage, SystemMessage, ToolResultMessage {
}
