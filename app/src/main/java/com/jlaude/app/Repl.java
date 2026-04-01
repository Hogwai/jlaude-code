package com.jlaude.app;

import com.jlaude.adapters.terminal.JLineTerminalInput;
import com.jlaude.domain.model.*;
import com.jlaude.ports.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class Repl {
    private final TerminalInput input;
    private final TerminalOutput output;
    private final LlmClient llm;
    private final ToolRegistry tools;
    private final PermissionHandler permissions;
    private final String systemPrompt;
    private final TokenBudget budget;
    private final String model;
    private final List<Message> history = new ArrayList<>();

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

    public void run() {
        output.renderText("Welcome to Jlaude Code. Type your message or Ctrl+D to exit.\n");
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
            var params = new QueryParams(List.copyOf(history), tools.allDefinitions(), systemPrompt, budget);
            var events = new ArrayList<StreamEvent>();
            var textBuffer = new StringBuilder();
            var toolNames = new HashMap<String, String>();

            output.renderSpinner("Thinking...");
            llm.stream(params, event -> {
                events.add(event);
                if (output instanceof com.jlaude.adapters.terminal.AnsiTerminalOutput ansi) {
                    ansi.pulse();
                }
                switch (event) {
                    case TextDelta td -> {
                        output.clearSpinner();
                        textBuffer.append(td.text());
                    }
                    case ToolUseStart ts -> {
                        output.clearSpinner();
                        toolNames.put(ts.toolId(), ts.toolName());
                        if (!textBuffer.isEmpty()) {
                            output.renderMarkdown(textBuffer.toString());
                            textBuffer.setLength(0);
                        }
                    }
                    case ToolUseEnd te -> {
                        var toolName = toolNames.getOrDefault(te.toolId(), te.toolId());
                        output.renderToolUse(toolName, te.input());
                    }
                    case CostUpdate cu -> output.renderCost(cu.cost());
                    case QueryComplete qc -> {
                        output.clearSpinner();
                        if (!textBuffer.isEmpty()) {
                            output.renderMarkdown(textBuffer.toString());
                            textBuffer.setLength(0);
                        }
                    }
                    case QueryError qe -> {
                        output.clearSpinner();
                        output.renderText("Error: " + qe.error());
                    }
                    default -> {}
                }
            });

            var completeEvent = events.stream()
                    .filter(e -> e instanceof QueryComplete)
                    .map(e -> (QueryComplete) e)
                    .findFirst();
            if (completeEvent.isEmpty()) break;

            var assistantMsg = completeEvent.get().message();
            history.add(assistantMsg);

            var toolUses = assistantMsg.blocks().stream()
                    .filter(b -> b instanceof ToolUseBlock)
                    .map(b -> (ToolUseBlock) b)
                    .toList();
            if (toolUses.isEmpty()) break;

            var resultTexts = new ArrayList<String>();
            for (var toolUse : toolUses) {
                var tool = tools.findByName(toolUse.toolName());
                if (tool.isEmpty()) {
                    output.renderToolResult(new ToolError("Unknown tool: " + toolUse.toolName()));
                    resultTexts.add("[Tool result for " + toolUse.toolId() + ": unknown tool]");
                    continue;
                }
                var decision = permissions.request(tool.get(), toolUse.input());
                if (decision == PermissionDecision.DENY) {
                    output.renderToolResult(new ToolError("Permission denied"));
                    resultTexts.add("[Tool result for " + toolUse.toolId() + ": permission denied]");
                    continue;
                }
                output.renderSpinner("Running " + tool.get().displayName() + "...");
                var result = tool.get().execute(toolUse.input(),
                        new ToolContext(Path.of(System.getProperty("user.dir")), null, permissions));
                output.clearSpinner();
                output.renderToolResult(result);
                var text = switch (result) {
                    case ToolSuccess s -> s.output();
                    case ToolError e -> "Error: " + e.error();
                };
                resultTexts.add("[Tool result for " + toolUse.toolId() + "]\n" + text);
            }
            history.add(new UserMessage(String.join("\n", resultTexts)));
        }
    }
}
