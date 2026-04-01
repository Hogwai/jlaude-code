package com.jlaude.ports;

public interface PermissionHandler {
    PermissionDecision request(Tool tool, String input);
}
