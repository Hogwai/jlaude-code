package com.jlaude.domain.model;

import java.util.List;

public record AssistantMessage(List<ContentBlock> blocks) implements Message {}
