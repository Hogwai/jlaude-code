package com.jlaude.app;

import com.jlaude.domain.model.PermissionLevel;
import com.jlaude.domain.model.ToolResult;
import com.jlaude.domain.model.ToolSuccess;
import com.jlaude.ports.PermissionDecision;
import com.jlaude.ports.Tool;
import com.jlaude.ports.ToolContext;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TerminalPermissionHandlerTest {
    @Test void alwaysAllowToolsSkipPrompt() {
        var handler = new TerminalPermissionHandler(p -> "n");
        assertThat(handler.request(stubTool("read", PermissionLevel.ALWAYS_ALLOW), "{}"))
                .isEqualTo(PermissionDecision.ALLOW_ONCE);
    }

    @Test void deniedToolsReturnDeny() {
        var handler = new TerminalPermissionHandler(p -> "n");
        assertThat(handler.request(stubTool("x", PermissionLevel.DENY), "{}"))
                .isEqualTo(PermissionDecision.DENY);
    }

    @Test void askUserAccepts() {
        var handler = new TerminalPermissionHandler(p -> "y");
        assertThat(handler.request(stubTool("bash", PermissionLevel.ASK_USER), "{}"))
                .isEqualTo(PermissionDecision.ALLOW_ONCE);
    }

    @Test void askUserDenies() {
        var handler = new TerminalPermissionHandler(p -> "n");
        assertThat(handler.request(stubTool("bash", PermissionLevel.ASK_USER), "{}"))
                .isEqualTo(PermissionDecision.DENY);
    }

    private Tool stubTool(String name, PermissionLevel level) {
        return new Tool() {
            @Override public String name() { return name; }
            @Override public String displayName() { return name; }
            @Override public String description() { return "stub"; }
            @Override public String inputSchema() { return "{}"; }
            @Override public PermissionLevel requiredPermission() { return level; }
            @Override public ToolResult execute(String input, ToolContext ctx) { return new ToolSuccess("ok"); }
        };
    }
}
