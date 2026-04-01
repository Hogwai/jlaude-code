package com.jlaude.domain.model;

import java.util.List;

public record QueryParams(
        List<Message> messages,
        List<ToolDefinition> tools,
        String systemPrompt,
        TokenBudget budget
) {}
