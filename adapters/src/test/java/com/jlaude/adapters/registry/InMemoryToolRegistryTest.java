package com.jlaude.adapters.registry;

import com.jlaude.domain.model.PermissionLevel;
import com.jlaude.domain.model.ToolResult;
import com.jlaude.domain.model.ToolSuccess;
import com.jlaude.ports.Tool;
import com.jlaude.ports.ToolContext;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryToolRegistryTest {

    @Test
    void registersAndFindsToolByName() {
        var registry = new InMemoryToolRegistry();
        var tool = stubTool("bash", "Bash");
        registry.register(tool);
        assertThat(registry.findByName("bash")).contains(tool);
    }

    @Test
    void returnsEmptyForUnknownTool() {
        var registry = new InMemoryToolRegistry();
        assertThat(registry.findByName("unknown")).isEmpty();
    }

    @Test
    void listsAllToolDefinitions() {
        var registry = new InMemoryToolRegistry();
        registry.register(stubTool("bash", "Bash"));
        registry.register(stubTool("read", "Read"));
        var defs = registry.allDefinitions();
        assertThat(defs).hasSize(2);
        assertThat(defs).extracting("name").containsExactlyInAnyOrder("bash", "read");
    }

    private Tool stubTool(String name, String displayName) {
        return new Tool() {
            @Override public String name() { return name; }
            @Override public String displayName() { return displayName; }
            @Override public String description() { return "stub"; }
            @Override public String inputSchema() { return "{}"; }
            @Override public PermissionLevel requiredPermission() { return PermissionLevel.ASK_USER; }
            @Override public ToolResult execute(String input, ToolContext ctx) { return new ToolSuccess("ok"); }
        };
    }
}
