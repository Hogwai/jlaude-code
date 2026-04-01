package com.jlaude.app;

import com.jlaude.adapters.anthropic.AnthropicLlmClient;
import com.jlaude.adapters.auth.ApiKeyAuthProvider;
import com.jlaude.adapters.cli.ClaudeCliLlmClient;
import com.jlaude.adapters.config.FileConfigProvider;
import com.jlaude.adapters.registry.InMemoryToolRegistry;
import com.jlaude.adapters.terminal.AnsiTerminalOutput;
import com.jlaude.adapters.terminal.JLineTerminalInput;
import com.jlaude.adapters.tools.*;
import com.jlaude.domain.model.*;
import com.jlaude.ports.JlaudeConfig;
import com.jlaude.ports.LlmClient;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public class Bootstrap {

    public void runOnce(String prompt) throws IOException {
        var configPath = Path.of(System.getProperty("user.home"), ".jlaude", "config.json");
        var configProvider = new FileConfigProvider(configPath);
        var config = configProvider.load();

        var terminalInput = new JLineTerminalInput();
        var terminalOutput = new AnsiTerminalOutput(System.out, null);
        LlmClient llmClient = resolveLlmClient(config, configProvider, terminalInput);

        var params = new QueryParams(
                List.of(new UserMessage(prompt)),
                List.of(),
                config.systemPrompt().orElse("You are Jlaude, a concise AI assistant."),
                new TokenBudget(200_000, 16_000));

        terminalOutput.renderSpinner("Thinking...");
        llmClient.stream(params, event -> {
            switch (event) {
                case TextDelta td -> {
                    terminalOutput.clearSpinner();
                    System.out.print(td.text());
                }
                case ToolUseStart ts -> {
                    terminalOutput.clearSpinner();
                    terminalOutput.renderToolUse(ts.toolName(), "");
                }
                case QueryComplete _ -> System.out.println();
                case QueryError qe -> {
                    terminalOutput.clearSpinner();
                    System.err.println("Error: " + qe.error());
                }
                default -> {}
            }
        });
    }

    public void login() throws IOException {
        var configPath = Path.of(System.getProperty("user.home"), ".jlaude", "config.json");
        var configProvider = new FileConfigProvider(configPath);
        var config = configProvider.load();
        var terminalInput = new JLineTerminalInput();
        promptAuthChoice(config, configProvider, terminalInput);
        System.out.println("Authentication configured.");
    }

    public Repl initialize() throws IOException {
        var configPath = Path.of(System.getProperty("user.home"), ".jlaude", "config.json");
        var configProvider = new FileConfigProvider(configPath);
        var config = configProvider.load();

        var terminalInput = new JLineTerminalInput();
        var terminalOutput = new AnsiTerminalOutput(System.out, terminalInput.getTerminal());

        LlmClient llmClient = resolveLlmClient(config, configProvider, terminalInput);
        if (llmClient instanceof ClaudeCliLlmClient cli) {
            cli.setActivityCallback(terminalOutput::pulse);
        }
        var permissionHandler = new TerminalPermissionHandler(terminalInput::readLine);

        var registry = new InMemoryToolRegistry();
        registry.register(new BashTool());
        registry.register(new ReadTool());
        registry.register(new WriteTool());
        registry.register(new EditTool());
        registry.register(new GlobTool());
        registry.register(new GrepTool());

        var systemPrompt = config.systemPrompt()
                .orElse("You are Jlaude, an AI assistant for software engineering tasks. " +
                        "You have access to tools for reading, writing, and editing files, " +
                        "running bash commands, and searching codebases.");

        return new Repl(terminalInput, terminalOutput, llmClient, registry,
                permissionHandler, systemPrompt, new TokenBudget(200_000, 16_000),
                config.model());
    }

    private LlmClient resolveLlmClient(JlaudeConfig config,
            FileConfigProvider configProvider, JLineTerminalInput terminalInput) {

        // If authMode is already set but permission mode is not, ask for it
        if (config.authMode() != null && "oauth".equals(config.authMode())
                && config.permissionMode() == null) {
            var permMode = promptPermissionMode(terminalInput);
            var updated = new JlaudeConfig(config.apiKey(), config.model(),
                    config.toolPermissions(), config.systemPrompt(), config.authMode(), permMode);
            configProvider.save(updated);
            return buildCliClient(updated, terminalInput);
        }

        // If authMode is already set, use it
        if ("oauth".equals(config.authMode())) {
            return buildCliClient(config, terminalInput);
        }
        if ("api_key".equals(config.authMode())) {
            return new AnthropicLlmClient(new ApiKeyAuthProvider(config.apiKey()), config.model());
        }

        // Check if API key is available (config or env)
        var apiKey = config.apiKey();
        if (apiKey == null || apiKey.isBlank()) apiKey = System.getenv("ANTHROPIC_API_KEY");
        if (apiKey != null && !apiKey.isBlank()) {
            return new AnthropicLlmClient(new ApiKeyAuthProvider(apiKey), config.model());
        }

        // Nothing configured -- prompt user
        return promptAuthChoice(config, configProvider, terminalInput);
    }

    private LlmClient promptAuthChoice(JlaudeConfig config,
            FileConfigProvider configProvider, JLineTerminalInput terminalInput) {

        System.out.println("No authentication configured.");
        System.out.println("1) Anthropic API Key");
        System.out.println("2) Claude Code session (Pro/Max subscription)");
        String choice = terminalInput.readLine("> ");

        if ("1".equals(choice != null ? choice.trim() : "")) {
            String apiKey = terminalInput.readLine("Enter your API key: ");
            if (apiKey == null || apiKey.isBlank()) {
                System.err.println("Invalid API key.");
                System.exit(1);
            }
            var newConfig = new JlaudeConfig(apiKey.trim(), config.model(),
                    config.toolPermissions(), config.systemPrompt(), "api_key", config.permissionMode());
            configProvider.save(newConfig);
            return new AnthropicLlmClient(new ApiKeyAuthProvider(apiKey.trim()), config.model());
        }

        // Choice 2: Claude CLI
        if (!isClaudeInstalled()) {
            System.err.println("Claude Code is not installed.");
            System.err.println("Install it with: npm install -g @anthropic-ai/claude-code");
            System.exit(1);
        }

        // Verify claude is authenticated
        if (!isClaudeAuthenticated()) {
            System.out.println("Running `claude login`...");
            try {
                var process = new ProcessBuilder("claude", "login")
                        .inheritIO()
                        .start();
                int exitCode = process.waitFor();
                if (exitCode != 0) {
                    System.err.println("claude login failed (code " + exitCode + ").");
                    System.exit(1);
                }
            } catch (Exception e) {
                System.err.println("Error running claude login: " + e.getMessage());
                System.exit(1);
            }
        }

        var permMode = promptPermissionMode(terminalInput);
        var newConfig = new JlaudeConfig(config.apiKey(), config.model(),
                config.toolPermissions(), config.systemPrompt(), "oauth", permMode);
        configProvider.save(newConfig);
        return buildCliClient(newConfig, terminalInput);
    }

    private String promptPermissionMode(JLineTerminalInput terminalInput) {
        System.out.println();
        System.out.println("Permission mode for tool execution:");
        System.out.println("1) default       — Ask before each tool use");
        System.out.println("2) acceptEdits   — Auto-approve file edits, ask for bash");
        System.out.println("3) bypassPermissions — Skip all permission checks (use in sandbox only)");
        String choice = terminalInput.readLine("> ");
        return switch (choice != null ? choice.trim() : "") {
            case "2" -> "acceptEdits";
            case "3" -> "bypassPermissions";
            default -> "default";
        };
    }

    private ClaudeCliLlmClient buildCliClient(JlaudeConfig config, JLineTerminalInput terminalInput) {
        var claudePath = resolveClaudePath();
        var client = new ClaudeCliLlmClient(claudePath, config.model(),
                config.effectivePermissionMode());
        // Wire up permission prompting
        client.setPermissionPrompter((toolName, summary) -> {
            System.out.println("\n  Claude wants to use " + toolName + ": " + summary);
            var answer = terminalInput.readLine("  Allow? [y/n/always] ");
            if (answer == null) return ClaudeCliLlmClient.PermissionAnswer.NO;
            return switch (answer.trim().toLowerCase()) {
                case "y", "yes" -> ClaudeCliLlmClient.PermissionAnswer.YES;
                case "a", "always" -> ClaudeCliLlmClient.PermissionAnswer.ALWAYS;
                default -> ClaudeCliLlmClient.PermissionAnswer.NO;
            };
        });
        return client;
    }

    private String resolveClaudePath() {
        try {
            var process = new ProcessBuilder("which", "claude")
                    .redirectErrorStream(true)
                    .start();
            if (process.waitFor() == 0) {
                return new String(process.getInputStream().readAllBytes()).trim();
            }
        } catch (Exception ignored) {}
        return "claude"; // fallback to PATH lookup
    }

    private boolean isClaudeInstalled() {
        try {
            var process = new ProcessBuilder("which", "claude")
                    .redirectErrorStream(true)
                    .start();
            return process.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isClaudeAuthenticated() {
        try {
            var process = new ProcessBuilder("claude", "auth", "status", "--output-format", "json")
                    .redirectErrorStream(true)
                    .start();
            if (process.waitFor() == 0) {
                var output = new String(process.getInputStream().readAllBytes());
                return output.contains("\"loggedIn\":true") || output.contains("\"loggedIn\": true");
            }
        } catch (Exception ignored) {}
        return false;
    }
}
