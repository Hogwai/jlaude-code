package com.jlaude.adapters.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jlaude.domain.model.PermissionLevel;
import com.jlaude.domain.model.ToolError;
import com.jlaude.domain.model.ToolResult;
import com.jlaude.domain.model.ToolSuccess;
import com.jlaude.ports.Tool;
import com.jlaude.ports.ToolContext;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class BashTool implements Tool {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final long DEFAULT_TIMEOUT_MS = 120_000;

    @Override public String name() { return "bash"; }
    @Override public String displayName() { return "Bash"; }
    @Override public String description() { return "Executes a bash command and returns its output."; }
    @Override public String inputSchema() {
        return "{\"type\":\"object\",\"properties\":{\"command\":{\"type\":\"string\"},\"timeout\":{\"type\":\"integer\"}},\"required\":[\"command\"]}";
    }
    @Override public PermissionLevel requiredPermission() { return PermissionLevel.ASK_USER; }

    @Override
    public ToolResult execute(String input, ToolContext context) {
        try {
            var node = MAPPER.readTree(input);
            var command = node.get("command").asText();
            long timeoutMs = node.has("timeout") ? node.get("timeout").asLong() : DEFAULT_TIMEOUT_MS;
            var process = new ProcessBuilder("bash", "-c", command).redirectErrorStream(true).start();
            boolean finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            if (!finished) { process.destroyForcibly(); return new ToolError("Command timeout after " + timeoutMs + "ms"); }
            var output = new String(process.getInputStream().readAllBytes()).stripTrailing();
            int exitCode = process.exitValue();
            if (exitCode != 0) return new ToolError("Command failed with exit code " + exitCode + (output.isEmpty() ? "" : "\n" + output));
            return new ToolSuccess(output);
        } catch (IOException | InterruptedException e) { return new ToolError("Failed to execute command: " + e.getMessage()); }
    }
}
