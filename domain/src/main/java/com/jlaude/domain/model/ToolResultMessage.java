package com.jlaude.domain.model;

import java.util.List;

public record ToolResultMessage(List<ToolResultBlock> toolResults) implements Message {}
