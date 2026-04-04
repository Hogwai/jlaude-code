package com.jlaude.app;

import com.jlaude.ports.PermissionDecision;
import com.jlaude.ports.PermissionHandler;
import com.jlaude.ports.Tool;

public class TerminalPermissionHandler implements PermissionHandler {
    /** Returns the selected option index (0=allow once, 1=allow always, 2+=deny). */
    @FunctionalInterface
    public interface PermissionSelector {
        int select(String prompt);
    }

    private final PermissionSelector selector;

    public TerminalPermissionHandler(PermissionSelector selector) {
        this.selector = selector;
    }

    @Override
    public PermissionDecision request(Tool tool, String toolInput) {
        return switch (tool.requiredPermission()) {
            case ALWAYS_ALLOW -> PermissionDecision.ALLOW_ONCE;
            case DENY -> PermissionDecision.DENY;
            case ASK_USER -> promptUser(tool);
        };
    }

    private PermissionDecision promptUser(Tool tool) {
        int choice = selector.select("  Allow " + tool.displayName() + "?");
        return switch (choice) {
            case 0 -> PermissionDecision.ALLOW_ONCE;
            case 1 -> PermissionDecision.ALLOW_ALWAYS;
            default -> PermissionDecision.DENY;
        };
    }
}
