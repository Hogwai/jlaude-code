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
    private static final String PARAM_COMMAND = "command";
    private static final String PARAM_TIMEOUT = "timeout";
    private static final long DEFAULT_TIMEOUT_MS = 120_000;
    private static final int MAX_OUTPUT_BYTES = 1_048_576; // 1MB
    static final boolean IS_WINDOWS = System.getProperty("os.name", "")
            .toLowerCase().startsWith("win");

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
            var command = node.get(PARAM_COMMAND)
                              .asText();
            long timeoutMs = node.has(PARAM_TIMEOUT) ? node.get(PARAM_TIMEOUT)
                                                           .asLong() : DEFAULT_TIMEOUT_MS;

            var pb = IS_WINDOWS
                    ? new ProcessBuilder("cmd", "/c", command)
                    : new ProcessBuilder("bash", "-c", command);
            var process = pb.redirectErrorStream(true).start();
            try {
                var outputCapture = new java.io.ByteArrayOutputStream();
                var drainer = Thread.ofVirtual()
                                    .start(() -> {
                                        try {
                                            byte[] buf = new byte[8192];
                                            int n;
                                            var is = process.getInputStream();
                                            while ((n = is.read(buf)) != -1) {
                                                if (outputCapture.size() + n <= MAX_OUTPUT_BYTES) {
                                                    outputCapture.write(buf, 0, n);
                                                }
                                            }
                                        } catch (IOException _) {
                                        }
                                    });

                boolean finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
                if (!finished) {
                    process.descendants().forEach(ProcessHandle::destroyForcibly);
                    process.destroyForcibly();
                    drainer.join(1000);
                    return new ToolError("Command timeout after " + timeoutMs + "ms");
                }
                drainer.join(5000);

                var output = outputCapture.toString()
                                          .stripTrailing();
                int exitCode = process.exitValue();
                if (exitCode != 0) {
                    return new ToolError("Command failed with exit code " + exitCode + (output.isEmpty() ? "" : "\n" + output));
                }
                return new ToolSuccess(output);
            } finally {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        } catch (Exception e) {
            return new ToolError("Failed to execute command: " + e.getMessage());
        }
    }
}
