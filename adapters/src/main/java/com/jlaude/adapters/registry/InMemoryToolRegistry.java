package com.jlaude.adapters.registry;

import com.jlaude.domain.model.ToolDefinition;
import com.jlaude.ports.Tool;
import com.jlaude.ports.ToolRegistry;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class InMemoryToolRegistry implements ToolRegistry {

    private final Map<String, Tool> tools = new LinkedHashMap<>();

    @Override
    public void register(Tool tool) {
        tools.put(tool.name(), tool);
    }

    @Override
    public Optional<Tool> findByName(String name) {
        return Optional.ofNullable(tools.get(name));
    }

    @Override
    public List<ToolDefinition> allDefinitions() {
        return tools.values().stream()
                .map(Tool::toDefinition)
                .toList();
    }
}
