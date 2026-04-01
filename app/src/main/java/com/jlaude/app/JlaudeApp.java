package com.jlaude.app;

public class JlaudeApp {

    private static final String VERSION = "0.1.0";

    static void main(String[] args) {
        try {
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
                        new Bootstrap().runOnce(prompt);
                        return;
                    }
                    case "login" -> {
                        new Bootstrap().login();
                        return;
                    }
                    default -> {
                        // Treat everything as a prompt
                        var prompt = String.join(" ", args);
                        new Bootstrap().runOnce(prompt);
                        return;
                    }
                }
            }
            new Bootstrap().initialize().run();
        } catch (Exception e) {
            System.err.println("Fatal error: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void printHelp() {
        System.out.println("""
                jlaude - AI assistant for software engineering

                Usage:
                  jlaude                  Start interactive REPL
                  jlaude -p "prompt"      One-shot prompt (print and exit)
                  jlaude "prompt"         Same as -p
                  jlaude login            Configure authentication
                  jlaude --help           Show this help
                  jlaude --version        Show version

                Authentication:
                  On first run, jlaude will ask you to choose:
                    1) Anthropic API Key
                    2) Claude Code session (Pro/Max subscription)

                  Option 2 requires Claude Code installed (npm i -g @anthropic-ai/claude-code)
                  and authenticated (claude login).

                Config: ~/.jlaude/config.json""");
    }
}
