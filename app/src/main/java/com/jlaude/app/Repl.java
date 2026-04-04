package com.jlaude.app;

import com.jlaude.adapters.terminal.JLineTerminalInput;
import com.jlaude.domain.model.*;
import com.jlaude.ports.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class Repl implements AutoCloseable {
    private final TerminalInput input;
    private final TerminalOutput output;
    private final LlmClient llm;
    private final ToolRegistry tools;
    private final PermissionHandler permissions;
    private final String systemPrompt;
    private final TokenBudget budget;
    private final String model;
    private final List<Message> history = new ArrayList<>();
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final java.util.Set<String> sessionApprovedTools = new java.util.HashSet<>();

    public Repl(TerminalInput input, TerminalOutput output, LlmClient llm,
                ToolRegistry tools, PermissionHandler permissions,
                String systemPrompt, TokenBudget budget, String model) {
        this.input = input;
        this.output = output;
        this.llm = llm;
        this.tools = tools;
        this.permissions = permissions;
        this.systemPrompt = systemPrompt;
        this.budget = budget;
        this.model = model;
    }

    @Override
    public void close() {
        if (llm instanceof AutoCloseable ac) {
            try {
                ac.close();
            } catch (Exception _) {
            }
        }
        if (input instanceof AutoCloseable ac) {
            try {
                ac.close();
            } catch (Exception _) {
            }
        }
    }

    public void run() {
        output.renderText("Welcome to Jlaude Code. Type your message or Ctrl+D to exit.\n");
        if (input instanceof JLineTerminalInput jli) {
            jli.getTerminal()
               .handle(org.jline.terminal.Terminal.Signal.INT, _ -> cancelled.set(true));
        }
        while (true) {
            output.renderInputZone(currentDirectory(), model);
            String userInput;
            try {
                userInput = input.readLine("> ");
            } catch (JLineTerminalInput.JlaudeExitException e) {
                output.renderText("\nGoodbye!");
                break;
            }
            output.renderSeparator();
            if (userInput == null || userInput.isBlank()) continue;
            history.add(new UserMessage(userInput));
            converse();
        }
    }

    private String currentDirectory() {
        return abbreviateHome(Path.of(System.getProperty("user.dir")));
    }

    private static String abbreviateHome(Path path) {
        Path home = Path.of(System.getProperty("user.home"));
        if (path.startsWith(home)) {
            Path relative = home.relativize(path);
            return relative.toString().isEmpty() ? "~" : "~/" + relative;
        }
        return path.toString();
    }

    private void converse() {
        while (true) {
            cancelled.set(false);
            var params = new QueryParams(List.copyOf(history), tools.allDefinitions(), systemPrompt, budget, cancelled);
            var events = new ArrayList<StreamEvent>();
            var textBuffer = new StringBuilder();
            var toolNames = new HashMap<String, String>();

            output.renderSpinner("Thinking...");
            llm.stream(params, event -> {
                events.add(event);
                output.pulse();
                switch (event) {
                    case TextDelta(var text) -> {
                        output.clearSpinner();
                        textBuffer.append(text);
                    }
                    case ToolUseStart(var toolId, var toolName) -> {
                        output.clearSpinner();
                        toolNames.put(toolId, toolName);
                        if (!textBuffer.isEmpty()) {
                            output.renderMarkdown(textBuffer.toString());
                            textBuffer.setLength(0);
                        }
                    }
                    case ToolUseEnd(var toolId, var toolInput) -> {
                        var toolName = toolNames.getOrDefault(toolId, toolId);
                        output.renderToolUse(toolName, toolInput);
                    }
                    case CostUpdate(var cost) -> output.renderCost(cost);
                    case QueryComplete _ -> {
                        output.clearSpinner();
                        if (!textBuffer.isEmpty()) {
                            output.renderMarkdown(textBuffer.toString());
                            textBuffer.setLength(0);
                        }
                    }
                    case QueryError(var error) -> {
                        output.clearSpinner();
                        output.renderText("Error: " + error);
                    }
                    default -> {}
                }
            });

            if (cancelled.get()) {
                output.clearSpinner();
                output.renderText("\n[Cancelled]");
                break;
            }

            var completeEvent = events.stream()
                                      .filter(QueryComplete.class::isInstance)
                    .map(e -> (QueryComplete) e)
                    .findFirst();
            if (completeEvent.isEmpty()) break;

            var assistantMsg = completeEvent.get().message();
            history.add(assistantMsg);

            var toolUses = assistantMsg.blocks().stream()
                                       .filter(ToolUseBlock.class::isInstance)
                    .map(b -> (ToolUseBlock) b)
                    .toList();
            if (toolUses.isEmpty()) break;

            var toolResultBlocks = new ArrayList<ToolResultBlock>();
            if (output instanceof com.jlaude.adapters.terminal.AnsiTerminalOutput ansi) {
                ansi.prepareForInput();
            }
            for (var toolUse : toolUses) {
                var tool = tools.findByName(toolUse.toolName());
                if (tool.isEmpty()) {
                    output.renderToolResult(new ToolError("Unknown tool: " + toolUse.toolName()));
                    toolResultBlocks.add(new ToolResultBlock(toolUse.toolId(), "Unknown tool: " + toolUse.toolName(), true));
                    continue;
                }
                PermissionDecision decision;
                if (sessionApprovedTools.contains(toolUse.toolName())) {
                    decision = PermissionDecision.ALLOW_ONCE;
                } else {
                    decision = permissions.request(tool.get(), toolUse.input());
                    if (decision == PermissionDecision.ALLOW_ALWAYS) {
                        sessionApprovedTools.add(toolUse.toolName());
                    }
                }
                if (decision == PermissionDecision.DENY) {
                    output.renderToolResult(new ToolError("Permission denied"));
                    toolResultBlocks.add(new ToolResultBlock(toolUse.toolId(), "Permission denied", true));
                    continue;
                }
                output.renderSpinner("Running " + tool.get().displayName() + "...");
                var result = tool.get().execute(toolUse.input(),
                        new ToolContext(Path.of(System.getProperty("user.dir")), null, permissions));
                output.clearSpinner();
                output.renderToolResult(result);
                switch ( result ) {
                    case ToolSuccess(var output2) ->
                            toolResultBlocks.add(new ToolResultBlock(toolUse.toolId(), output2, false));
                    case ToolError(var error) ->
                            toolResultBlocks.add(new ToolResultBlock(toolUse.toolId(), error, true));
                }
            }
            history.add(new ToolResultMessage(toolResultBlocks));
        }
    }
}
