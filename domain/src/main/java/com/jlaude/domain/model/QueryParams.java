package com.jlaude.domain.model;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public record QueryParams(
        List<Message> messages,
        List<ToolDefinition> tools,
        String systemPrompt,
        TokenBudget budget,
        AtomicBoolean cancelled
) {
    public QueryParams(List<Message> messages, List<ToolDefinition> tools,
                       String systemPrompt, TokenBudget budget) {
        this(messages, tools, systemPrompt, budget, new AtomicBoolean(false));
    }
}
