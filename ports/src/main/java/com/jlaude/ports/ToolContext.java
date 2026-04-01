package com.jlaude.ports;

import java.nio.file.Path;

public record ToolContext(
        Path workingDirectory,
        ConfigProvider config,
        PermissionHandler permissions
) {}
