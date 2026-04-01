package com.jlaude.ports;

import com.jlaude.domain.model.ToolDefinition;

import java.util.List;
import java.util.Optional;

public interface ToolRegistry {
    void register(Tool tool);
    Optional<Tool> findByName(String name);
    List<ToolDefinition> allDefinitions();
}
