package com.jlaude.domain.model;

public record Cost(long inputTokens, long outputTokens, double dollars) {
    public Cost add(Cost other) {
        return new Cost(
                inputTokens + other.inputTokens,
                outputTokens + other.outputTokens,
                dollars + other.dollars
        );
    }
}
