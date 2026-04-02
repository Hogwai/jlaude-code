package com.jlaude.adapters.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jlaude.domain.model.*;
import com.jlaude.ports.LlmClient;

import java.io.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * LlmClient backed by a persistent Claude CLI subprocess.
 * Keeps one process alive for multi-turn conversation with full context.
 * Manages tool permissions: user gets prompted on first use, can approve per-tool.
 */
public final class ClaudeCliLlmClient implements LlmClient, AutoCloseable {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String claudePath;
    private final String model;
    private final String permissionMode;
    private final File workingDir;

    private Process process;
    private BufferedReader stdout;
    private BufferedWriter stdin;
    private Thread stderrDrain;

    // Tools the user has approved during this session
    private final Set<String> approvedTools = new HashSet<>();
    // Callback to ask user for permission
    private PermissionPrompter permissionPrompter;
    // Heartbeat callback — called on every NDJSON line received
    private Runnable activityCallback;

    public ClaudeCliLlmClient(String claudePath, String model, String permissionMode) {
        this(claudePath, model, permissionMode, new File(System.getProperty("user.dir")));
    }

    public ClaudeCliLlmClient(String claudePath, String model, String permissionMode, File workingDir) {
        this.claudePath = claudePath;
        this.model = model;
        this.permissionMode = permissionMode;
        this.workingDir = workingDir;
    }

    public void setPermissionPrompter(PermissionPrompter prompter) {
        this.permissionPrompter = prompter;
    }

    public void setActivityCallback(Runnable callback) {
        this.activityCallback = callback;
    }

    @Override
    public void stream(QueryParams params, Consumer<StreamEvent> onEvent) {
        try {
            ensureProcess();

            var lastUserMessage = extractLastUserMessage(params);
            if (lastUserMessage == null) {
                onEvent.accept(new QueryError("No user message found"));
                return;
            }

            // Send user message via stdin
            var userMsg = MAPPER.createObjectNode();
            userMsg.put("type", "user");
            userMsg.put("session_id", "");
            userMsg.putNull("parent_tool_use_id");
            var message = userMsg.putObject("message");
            message.put("role", "user");
            message.put("content", lastUserMessage);

            stdin.write(MAPPER.writeValueAsString(userMsg));
            stdin.newLine();
            stdin.flush();

            // Read events until result
            var blocks = new ArrayList<ContentBlock>();
            var textBuffer = new StringBuilder();
            readUntilResult(onEvent, blocks, textBuffer, params.cancelled());

            if (!textBuffer.isEmpty()) {
                blocks.add(new TextBlock(textBuffer.toString()));
            }
            if (!blocks.isEmpty()) {
                onEvent.accept(new QueryComplete(new AssistantMessage(blocks)));
            }

        } catch (Exception e) {
            onEvent.accept(new QueryError(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
            destroyProcess();
        }
    }

    private void readUntilResult(Consumer<StreamEvent> onEvent,
                                 List<ContentBlock> blocks, StringBuilder textBuffer,
                                 java.util.concurrent.atomic.AtomicBoolean cancelled) throws IOException {
        String line;
        while ((line = stdout.readLine()) != null) {
            if (cancelled != null && cancelled.get()) return;
            if (line.isBlank()) continue;
            if (activityCallback != null) activityCallback.run();

            try {
                var node = MAPPER.readTree(line);
                var type = node.path("type").asText("");

                switch (type) {
                    case "assistant" -> handleAssistantEvent(node, onEvent, blocks, textBuffer);
                    case "result" -> {
                        handleResultEvent(node, onEvent, blocks, textBuffer);
                        // Check permission denials and handle retry
                        var denials = node.path("permission_denials");
                        if (denials.isArray() && !denials.isEmpty()) {
                            handleDenials(denials, onEvent, blocks, textBuffer);
                        }
                        return;
                    }
                    // Ignore system, hook, rate_limit_event, user (tool results from Claude)
                }
            } catch (Exception _) {
                // Skip unparseable lines
            }
        }
    }

    private void handleDenials(JsonNode denials, Consumer<StreamEvent> onEvent,
                                List<ContentBlock> blocks, StringBuilder textBuffer) throws IOException {
        if (permissionPrompter == null) return;

        for (var denial : denials) {
            var toolName = denial.path("tool_name").asText("");
            var toolInput = denial.path("tool_input");
            var summary = summarizeTool(toolName, toolInput);

            if (approvedTools.contains(toolName)) {
                // Already approved this session — auto-retry
                retryWithApproval(toolName, onEvent, blocks, textBuffer);
                return;
            }

            var decision = permissionPrompter.ask(toolName, summary);
            switch (decision) {
                case YES -> {
                    retryWithApproval(toolName, onEvent, blocks, textBuffer);
                    return;
                }
                case ALWAYS -> {
                    approvedTools.add(toolName);
                    retryWithApproval(toolName, onEvent, blocks, textBuffer);
                    return;
                }
                case NO -> {
                    // Do nothing, Claude already got the denial
                }
            }
        }
    }

    private void retryWithApproval(String toolName, Consumer<StreamEvent> onEvent,
                                    List<ContentBlock> blocks, StringBuilder textBuffer) throws IOException {
        // Send a follow-up telling Claude to retry with approval
        var msg = MAPPER.createObjectNode();
        msg.put("type", "user");
        msg.put("session_id", "");
        msg.putNull("parent_tool_use_id");
        var message = msg.putObject("message");
        message.put("role", "user");
        message.put("content",
                "I've approved the " + toolName + " tool. Please retry the operation.");

        stdin.write(MAPPER.writeValueAsString(msg));
        stdin.newLine();
        stdin.flush();

        // Continue reading the new turn
        readUntilResult(onEvent, blocks, textBuffer, null);
    }

    private void handleAssistantEvent(JsonNode node, Consumer<StreamEvent> onEvent,
                                       List<ContentBlock> blocks, StringBuilder textBuffer) {
        var message = node.path("message");
        var content = message.path("content");
        if (!content.isArray()) return;

        for (var block : content) {
            var blockType = block.path("type").asText("");
            switch (blockType) {
                case "text" -> {
                    var text = block.path("text").asText("");
                    if (!text.isEmpty()) {
                        textBuffer.append(text);
                        onEvent.accept(new TextDelta(text));
                    }
                }
                case "tool_use" -> {
                    if (!textBuffer.isEmpty()) {
                        blocks.add(new TextBlock(textBuffer.toString()));
                        textBuffer.setLength(0);
                    }
                    var toolId = block.path("id").asText("");
                    var toolName = block.path("name").asText("");
                    var input = block.path("input").toString();
                    onEvent.accept(new ToolUseStart(toolId, toolName));
                    onEvent.accept(new ToolUseEnd(toolId, input));
                }
            }
        }

        var usage = message.path("usage");
        if (!usage.isMissingNode() && usage.path("output_tokens").asLong(0) > 0) {
            long inputTokens = usage.path("input_tokens").asLong(0)
                    + usage.path("cache_read_input_tokens").asLong(0)
                    + usage.path("cache_creation_input_tokens").asLong(0);
            long outputTokens = usage.path("output_tokens").asLong(0);
            onEvent.accept(new CostUpdate(new Cost(inputTokens, outputTokens, 0.0)));
        }
    }

    private void handleResultEvent(JsonNode node, Consumer<StreamEvent> onEvent,
                                    List<ContentBlock> blocks, StringBuilder textBuffer) {
        var subtype = node.path("subtype").asText("");
        if ("success".equals(subtype)) {
            if (!textBuffer.isEmpty()) {
                blocks.add(new TextBlock(textBuffer.toString()));
                textBuffer.setLength(0);
            }
            double costUsd = node.path("total_cost_usd").asDouble(0.0);
            var usage = node.path("usage");
            long inputTokens = usage.path("input_tokens").asLong(0)
                    + usage.path("cache_read_input_tokens").asLong(0)
                    + usage.path("cache_creation_input_tokens").asLong(0);
            long outputTokens = usage.path("output_tokens").asLong(0);
            onEvent.accept(new CostUpdate(new Cost(inputTokens, outputTokens, costUsd)));
        } else if (subtype.startsWith("error")) {
            // error_max_turns, error_tool, etc. — not fatal, just end of turn
            if (!textBuffer.isEmpty()) {
                blocks.add(new TextBlock(textBuffer.toString()));
                textBuffer.setLength(0);
            }
        }
    }

    private void ensureProcess() throws IOException {
        if (process != null && process.isAlive()) return;

        var command = new ArrayList<>(List.of(
                claudePath,
                "--input-format", "stream-json",
                "--output-format", "stream-json",
                "--verbose",
                "--model", model,
                "--permission-mode", permissionMode,
                "--max-turns", "50",
                "--append-system-prompt",
                "You are running inside Jlaude, a Java CLI. "
                + "Always maintain full conversation context across turns. "
                + "When the user makes short follow-up requests, infer the subject from the conversation history. "
                + "Never ask for clarification on something that is already clear from context."
        ));

        if ("bypassPermissions".equals(permissionMode)) {
            command.add("--dangerously-skip-permissions");
        }

        var pb = new ProcessBuilder(command)
                .directory(workingDir);
        pb.environment().remove("ANTHROPIC_API_KEY");
        pb.environment().remove("ANTHROPIC_BASE_URL");
        pb.environment().remove("ANTHROPIC_AUTH_TOKEN");

        process = pb.start();
        stdout = new BufferedReader(new InputStreamReader(process.getInputStream()));
        stdin = new BufferedWriter(new OutputStreamWriter(process.getOutputStream()));

        // Drain stderr
        stderrDrain = Thread.ofVirtual().start(() -> {
            try (var err = new BufferedReader(new InputStreamReader(process.getErrorStream()))) {
                while (err.readLine() != null) { /* discard */ }
            } catch (Exception ignored) {}
        });

        // Skip startup events (hooks, init) — they arrive before or after first user message
        // Don't block waiting for init; the first stream() call will handle all events
        String line;
        while (stdout.ready() && (line = stdout.readLine()) != null) {
            // Drain any immediately available startup events
            if (line.isBlank()) continue;
        }
    }

    private void destroyProcess() {
        if (process != null) {
            process.destroyForcibly();
            process = null;
        }
    }

    @Override
    public void close() {
        if (process != null && process.isAlive()) {
            try {
                stdin.close();
                process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS);
            } catch (Exception _) {
            }
            process.destroyForcibly();
            process = null;
        }
    }

    private String extractLastUserMessage(QueryParams params) {
        var messages = params.messages();
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i) instanceof UserMessage(String content)) {
                return content;
            }
        }
        return null;
    }

    private String summarizeTool(String toolName, JsonNode input) {
        return switch (toolName) {
            case "Bash" -> input.path("command").asText("");
            case "Read" -> input.path("file_path").asText("");
            case "Write" -> input.path("file_path").asText("");
            case "Edit" -> input.path("file_path").asText("");
            case "Glob" -> input.path("pattern").asText("");
            case "Grep" -> input.path("pattern").asText("");
            default -> input.toString().length() > 80
                    ? input.toString().substring(0, 80) + "..." : input.toString();
        };
    }

    /** Callback for asking the user about tool permissions. */
    public interface PermissionPrompter {
        PermissionAnswer ask(String toolName, String summary);
    }

    public enum PermissionAnswer { YES, NO, ALWAYS }
}
