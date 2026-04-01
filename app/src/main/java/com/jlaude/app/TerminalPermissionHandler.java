package com.jlaude.app;

import com.jlaude.ports.PermissionDecision;
import com.jlaude.ports.PermissionHandler;
import com.jlaude.ports.Tool;

import java.util.function.Function;

public class TerminalPermissionHandler implements PermissionHandler {
    private final Function<String, String> promptReader;

    public TerminalPermissionHandler(Function<String, String> promptReader) {
        this.promptReader = promptReader;
    }

    @Override
    public PermissionDecision request(Tool tool, String input) {
        return switch (tool.requiredPermission()) {
            case ALWAYS_ALLOW -> PermissionDecision.ALLOW_ONCE;
            case DENY -> PermissionDecision.DENY;
            case ASK_USER -> promptUser(tool);
        };
    }

    private PermissionDecision promptUser(Tool tool) {
        var answer = promptReader.apply("Allow " + tool.displayName() + "? [y/n] ");
        if (answer != null && answer.strip().equalsIgnoreCase("y")) return PermissionDecision.ALLOW_ONCE;
        return PermissionDecision.DENY;
    }
}
