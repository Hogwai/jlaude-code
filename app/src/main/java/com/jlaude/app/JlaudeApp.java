package com.jlaude.app;

public class JlaudeApp {

    private static final String VERSION = "0.1.0";

    public static void main(String[] args) {
        try {
            // Pre-pass: extract --model <id> if present
            String modelOverride = null;
            if (args.length >= 2 && "--model".equals(args[0])) {
                modelOverride = args[1];
                args = java.util.Arrays.copyOfRange(args, 2, args.length);
            } else if (args.length == 1 && "--model".equals(args[0])) {
                System.err.println("Usage: jlaude --model <model-id> [command]");
                System.exit(1);
                return;
            }

            if (args.length > 0) {
                switch (args[0]) {
                    case "--help", "-h" -> { printHelp(); return; }
                    case "--version", "-v" -> { System.out.println("jlaude " + VERSION); return; }
                    case "-p" -> {
                        if (args.length < 2) {
                            System.err.println("Usage: jlaude -p \"your prompt\"");
                            System.exit(1);
                        }
                        var prompt = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
                        new Bootstrap(modelOverride).runOnce(prompt);
                        return;
                    }
                    case "login" -> {
                        new Bootstrap(modelOverride).login();
                        return;
                    }
                    case "config" -> {
                        if (args.length >= 3 && "set-model".equals(args[1])) {
                            new Bootstrap(null).setModel(args[2]);
                        } else {
                            System.err.println("Usage: jlaude config set-model <model-id>");
                            System.exit(1);
                        }
                        return;
                    }
                    default -> {
                        var prompt = String.join(" ", args);
                        new Bootstrap(modelOverride).runOnce(prompt);
                        return;
                    }
                }
            }
            try (var repl = new Bootstrap(modelOverride).initialize()) {
                repl.run();
            }
        } catch (Exception e) {
            System.err.println("Fatal error: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void printHelp() {
        System.out.println("""
                jlaude - AI assistant for software engineering

                Usage:
                  jlaude                             Start interactive REPL
                  jlaude --model <model-id>          Start REPL with model override (session only)
                  jlaude -p "prompt"                 One-shot prompt (print and exit)
                  jlaude --model <id> -p "prompt"    One-shot with model override
                  jlaude "prompt"                    Same as -p
                  jlaude login                       Configure authentication
                  jlaude config set-model <model-id> Set default model permanently
                  jlaude --help                      Show this help
                  jlaude --version                   Show version

                Authentication:
                  On first run, jlaude will ask you to choose:
                    1) Anthropic API Key
                    2) Claude Code session (Pro/Max subscription)

                  Option 2 requires Claude Code installed (npm i -g @anthropic-ai/claude-code)
                  and authenticated (claude login).

                Config: ~/.jlaude/config.json""");
    }
}
