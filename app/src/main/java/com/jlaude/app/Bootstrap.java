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
import com.jlaude.ports.AuthMode;
import com.jlaude.ports.JlaudeConfig;
import com.jlaude.ports.LlmClient;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public class Bootstrap {

    public static final String CLAUDE = "claude";
    private final String modelOverride; // null = no override
    private final Path configPath;

    public Bootstrap(String modelOverride) {
        this(modelOverride,
             Path.of(System.getProperty("user.home"), ".jlaude", "config.json"));
    }

    // package-private: used by tests
    Bootstrap(String modelOverride, Path configPath) {
        this.modelOverride = modelOverride;
        this.configPath = configPath;
    }

    private boolean hasModelOverride() {
        return modelOverride != null && !modelOverride.isBlank();
    }

    private record BootstrapContext(
            FileConfigProvider configProvider,
            JlaudeConfig config,
            JLineTerminalInput terminalInput
    ) {}

    private BootstrapContext loadContext() throws IOException {
        var configProvider = new FileConfigProvider(configPath);
        var config = configProvider.load();
        if (hasModelOverride()) {
            config = new JlaudeConfig(
                    config.apiKey(), modelOverride, config.toolPermissions(),
                    config.systemPrompt(), config.authMode(), config.permissionMode());
        }
        var terminalInput = new JLineTerminalInput();
        return new BootstrapContext(configProvider, config, terminalInput);
    }

    // package-private: used by tests
    String resolveModel() {
        var config = new FileConfigProvider(configPath).load();
        return hasModelOverride() ? modelOverride : config.model();
    }

    public void setModel(String model) {
        var configProvider = new FileConfigProvider(configPath);
        var config = configProvider.load();
        var updated = new JlaudeConfig(
                config.apiKey(), model, config.toolPermissions(),
                config.systemPrompt(), config.authMode(), config.permissionMode());
        configProvider.save(updated);
        System.out.println("Default model set to: " + model);
    }

    public void runOnce(String prompt) throws IOException {
        var ctx = loadContext();
        try (var _ = ctx.terminalInput()) {
            var terminalOutput = new AnsiTerminalOutput(System.out, null);
            LlmClient llmClient = resolveLlmClient(ctx.config(), ctx.configProvider(), ctx.terminalInput());

            var params = new QueryParams(
                    List.of(new UserMessage(prompt)),
                    List.of(),
                    ctx.config()
                       .systemPrompt()
                       .orElse("You are Jlaude, a concise AI assistant."),
                    new TokenBudget(200_000, 16_000));

            terminalOutput.renderSpinner("Thinking...");
            llmClient.stream(params, event -> {
                switch ( event ) {
                    case TextDelta(var text) -> {
                        terminalOutput.clearSpinner();
                        System.out.print(text);
                    }
                    case ToolUseStart(_, var toolName) -> {
                        terminalOutput.clearSpinner();
                        terminalOutput.renderToolUse(toolName, "");
                    }
                    case QueryComplete _ -> System.out.println();
                    case QueryError(var error) -> {
                        terminalOutput.clearSpinner();
                        System.err.println("Error: " + error);
                    }
                    default -> {
                    }
                }
            });
            if (llmClient instanceof AutoCloseable ac) {
                try {
                    ac.close();
                } catch (Exception _) {
                }
            }
        }
    }

    public void login() throws IOException {
        var ctx = loadContext();
        try (var _ = ctx.terminalInput()) {
            promptAuthChoice(ctx.config(), ctx.configProvider(), ctx.terminalInput());
            System.out.println("Authentication configured.");
        }
    }

    @SuppressWarnings("resource") // terminalInput ownership transfers to the returned Repl
    public Repl initialize() throws IOException {
        var ctx = loadContext();
        var terminalInput = ctx.terminalInput();
        var terminalOutput = new AnsiTerminalOutput(System.out, terminalInput.getTerminal());

        LlmClient llmClient = resolveLlmClient(ctx.config(), ctx.configProvider(), terminalInput);
        var registry = new InMemoryToolRegistry();
        registry.register(new BashTool());
        registry.register(new ReadTool());
        registry.register(new WriteTool());
        registry.register(new EditTool());
        registry.register(new GlobTool());
        registry.register(new GrepTool());

        if (llmClient instanceof ClaudeCliLlmClient cli) {
            cli.setActivityCallback(terminalOutput::pulse);
            // Mark denied tools and respect jlaude's permission levels
            cli.setPermissionPrompter((toolName, summary) -> {
                terminalOutput.markToolsDenied();
                var tool = registry.findByName(toolName.toLowerCase());
                if (tool.isPresent()) {
                    return switch (tool.get().requiredPermission()) {
                        case ALWAYS_ALLOW -> ClaudeCliLlmClient.PermissionAnswer.YES;
                        case DENY -> ClaudeCliLlmClient.PermissionAnswer.NO;
                        case ASK_USER -> askUser(terminalOutput, terminalInput, toolName, summary);
                    };
                }
                return askUser(terminalOutput, terminalInput, toolName, summary);
            });
            // Execute denied tools locally via jlaude's own tool implementations
            var toolContext = new com.jlaude.ports.ToolContext(
                    Path.of(System.getProperty("user.dir")), null, null);
            cli.setToolExecutor((toolName, toolInputJson) -> {
                var tool = registry.findByName(toolName.toLowerCase());
                if (tool.isEmpty()) return null;
                terminalOutput.renderToolUse(toolName, toolInputJson);
                var result = tool.get().execute(toolInputJson, toolContext);
                terminalOutput.renderToolResult(result);
                return switch (result) {
                    case com.jlaude.domain.model.ToolSuccess(var output) -> output;
                    case com.jlaude.domain.model.ToolError(var error) -> "ERROR: " + error;
                };
            });
        }
        var permissionHandler = new TerminalPermissionHandler(
                prompt -> terminalInput.select(prompt, PERMISSION_OPTIONS, PERMISSION_SHORTCUTS));

        var systemPrompt = ctx.config().systemPrompt()
                .orElse("You are Jlaude, an AI assistant for software engineering tasks. " +
                        "You have access to tools for reading, writing, and editing files, " +
                        "running bash commands, and searching codebases.");

        return new Repl(terminalInput, terminalOutput, llmClient, registry,
                permissionHandler, systemPrompt, new TokenBudget(200_000, 16_000),
                ctx.config().model());
    }

    private LlmClient resolveLlmClient(JlaudeConfig config,
            FileConfigProvider configProvider, JLineTerminalInput terminalInput) {

        // If authMode is already set but permission mode is not, ask for it
        if (config.authMode() == AuthMode.OAUTH && config.permissionMode() == null) {
            var permMode = promptPermissionMode(terminalInput);
            var updated = new JlaudeConfig(config.apiKey(), config.model(),
                    config.toolPermissions(), config.systemPrompt(), config.authMode(), permMode);
            configProvider.save(updated);
            return buildCliClient(updated, terminalInput);
        }

        // If authMode is already set, use it
        if (config.authMode() == AuthMode.OAUTH) {
            return buildCliClient(config, terminalInput);
        }
        if (config.authMode() == AuthMode.API_KEY) {
            return new AnthropicLlmClient(new ApiKeyAuthProvider(config.apiKey()), config.model());
        }

        // Check if API key is available (config or env)
        var apiKey = config.apiKey();
        if (apiKey == null || apiKey.isBlank()) apiKey = System.getenv(JlaudeConfig.ANTHROPIC_API_KEY_ENV);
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
                    config.toolPermissions(), config.systemPrompt(), AuthMode.API_KEY, config.permissionMode());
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
            System.out.println("Running `claude auth login`...");
            try {
                var process = new ProcessBuilder(CLAUDE, "auth", "login")
                        .inheritIO()
                        .start();
                int exitCode = process.waitFor();
                if (exitCode != 0) {
                    System.err.println("claude login failed (code " + exitCode + ").");
                    System.exit(1);
                }
            } catch (InterruptedException _) {
                Thread.currentThread()
                      .interrupt();
                System.err.println("claude login interrupted.");
                System.exit(1);
            } catch (Exception e) {
                System.err.println("Error running claude login: " + e.getMessage());
                System.exit(1);
            }
        }

        var permMode = promptPermissionMode(terminalInput);
        var newConfig = new JlaudeConfig(config.apiKey(), config.model(),
                config.toolPermissions(), config.systemPrompt(), AuthMode.OAUTH, permMode);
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

    private static final List<String> PERMISSION_OPTIONS = List.of(
            "Allow once", "Allow always", "Deny");
    private static final List<Character> PERMISSION_SHORTCUTS = List.of('y', 'a', 'n');

    private static ClaudeCliLlmClient.PermissionAnswer askUser(
            AnsiTerminalOutput output, JLineTerminalInput input,
            String toolName, String summary) {
        output.prepareForInput();
        int choice = input.select(
                "  Claude wants to use " + toolName + ": " + summary,
                PERMISSION_OPTIONS, PERMISSION_SHORTCUTS);
        return switch (choice) {
            case 0 -> ClaudeCliLlmClient.PermissionAnswer.YES;
            case 1 -> ClaudeCliLlmClient.PermissionAnswer.ALWAYS;
            default -> ClaudeCliLlmClient.PermissionAnswer.NO;
        };
    }

    private static final boolean IS_WINDOWS = System.getProperty("os.name", "")
                                                    .toLowerCase()
                                                    .startsWith("win");

    private String resolveClaudePath() {
        try {
            var lookupCommand = IS_WINDOWS ? "where" : "which";
            var process = new ProcessBuilder(lookupCommand, CLAUDE)
                    .redirectErrorStream(true)
                    .start();
            if (process.waitFor() == 0) {
                return new String(process.getInputStream()
                                         .readAllBytes()).trim()
                                                         .lines()
                                                         .findFirst()
                                                         .orElse(CLAUDE);
            }
        } catch (InterruptedException _) {
            Thread.currentThread()
                  .interrupt();
        } catch (Exception _) {
            // Fallback to PATH lookup below
        }
        return CLAUDE;
    }

    private boolean isClaudeInstalled() {
        try {
            var lookupCommand = IS_WINDOWS ? "where" : "which";
            var process = new ProcessBuilder(lookupCommand, CLAUDE)
                    .redirectErrorStream(true)
                    .start();
            return process.waitFor() == 0;
        } catch (InterruptedException _) {
            Thread.currentThread()
                  .interrupt();
            return false;
        } catch (Exception _) {
            return false;
        }
    }

    private boolean isClaudeAuthenticated() {
        try {
            var process = new ProcessBuilder(CLAUDE, "auth", "status", "--json")
                    .redirectErrorStream(true)
                    .start();
            if (process.waitFor() == 0) {
                var output = new String(process.getInputStream().readAllBytes());
                return output.contains("\"loggedIn\":true") || output.contains("\"loggedIn\": true");
            }
        } catch (InterruptedException _) {
            Thread.currentThread()
                  .interrupt();
        } catch (Exception _) {
            // Auth check failed, treat as unauthenticated
        }
        return false;
    }
}
