package com.jlaude.adapters.terminal;

import com.jlaude.domain.model.Cost;
import com.jlaude.domain.model.ToolError;
import com.jlaude.domain.model.ToolResult;
import com.jlaude.ports.TerminalOutput;
import org.jline.terminal.Terminal;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

public class AnsiTerminalOutput implements TerminalOutput {
    private static final String RESET = "\033[0m";
    private static final String BOLD = "\033[1m";
    private static final String DIM = "\033[2m";
    private static final String RED = "\033[31m";
    private static final String GREEN = "\033[32m";
    private static final String YELLOW = "\033[33m";
    private static final String CYAN = "\033[36m";

    private static final int MAX_VISIBLE_TOOLS = 5;

    private final PrintStream out;
    private final MarkdownRenderer markdownRenderer;
    private final Terminal terminal; // nullable — fallback to width 80
    private final Object lock = new Object();

    // Spinner state
    private volatile Thread spinnerThread;
    private volatile String spinnerMessage = "";
    private volatile Cost latestCost;
    private volatile long lastActivityMs = System.currentTimeMillis();

    // Tool activity zone
    private final List<ToolEntry> toolEntries = new ArrayList<>();
    private int renderedToolLines = 0;
    private boolean inToolZone = false;

    public AnsiTerminalOutput(PrintStream out, Terminal terminal) {
        this.out = out;
        this.terminal = terminal;
        this.markdownRenderer = new MarkdownRenderer();
    }

    @Override
    public void renderInputZone(String directory, String model) {
        synchronized (lock) {
            out.println();
            out.println(separator());
            out.println(DIM + directory + "  " + model + RESET);
        }
    }

    @Override
    public void renderSeparator() {
        synchronized (lock) {
            out.println(separator());
        }
    }

    private String separator() {
        int width = terminalWidth();
        return "─".repeat(width);
    }

    private int terminalWidth() {
        if (terminal != null) {
            int w = terminal.getWidth();
            if (w > 0) return w;
        }
        return 80;
    }

    @Override
    public void renderText(String text) {
        synchronized (lock) {
            flushToolZone();
            out.println(text);
        }
    }

    @Override
    public void renderMarkdown(String markdown) {
        synchronized (lock) {
            flushToolZone();
            out.println(markdownRenderer.toAnsi(markdown));
        }
    }

    @Override
    public void renderToolUse(String toolName, String input) {
        synchronized (lock) {
            clearSpinnerInternal();
            inToolZone = true;
            for (var entry : toolEntries) {
                if (!entry.done) entry.done = true;
            }
            toolEntries.add(new ToolEntry(toolName, summarizeInput(toolName, input), false));
            redrawToolZone();
        }
        startToolZoneSpinner();
    }

    @Override
    public void renderToolResult(ToolResult result) {
        synchronized (lock) {
            if (!toolEntries.isEmpty()) {
                toolEntries.getLast().done = true;
                if (result instanceof ToolError(String error)) {
                    toolEntries.getLast().error = error;
                }
                redrawToolZone();
            }
        }
    }

    @Override
    public void renderCost(Cost cost) {
        this.latestCost = cost;
        this.lastActivityMs = System.currentTimeMillis();
    }

    @Override
    public void pulse() {
        this.lastActivityMs = System.currentTimeMillis();
    }

    @Override
    public void renderSpinner(String message) {
        clearSpinner();
        spinnerMessage = message;
        var startTime = System.currentTimeMillis();
        spinnerThread = Thread.ofVirtual().start(() -> {
            var frames = new String[]{"⠋", "⠙", "⠹", "⠸", "⠼", "⠴", "⠦", "⠧", "⠇", "⠏"};
            int i = 0;
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    var now = System.currentTimeMillis();
                    var elapsed = (now - startTime) / 1000;
                    var sinceLast = (now - lastActivityMs) / 1000;
                    var alive = sinceLast < 3 ? GREEN + " ●" + RESET : (sinceLast < 10 ? YELLOW + " ○" + RESET : RED + " ○" + RESET);
                    var timeStr = elapsed >= 5 ? DIM + " " + elapsed + "s" + RESET : "";
                    var costStr = formatCost();
                    synchronized (lock) {
                        out.print("\r\033[2K" + YELLOW + frames[i % frames.length] + " " + spinnerMessage + RESET + alive + timeStr + costStr);
                        out.flush();
                    }
                    i++;
                    Thread.sleep(80);
                }
            } catch (InterruptedException _) {}
            synchronized (lock) {
                out.print("\r\033[2K");
                out.flush();
            }
        });
    }

    @Override
    public void clearSpinner() {
        if (spinnerThread != null) {
            spinnerThread.interrupt();
            try { spinnerThread.join(200); } catch (InterruptedException _) { Thread.currentThread().interrupt(); }
            spinnerThread = null;
        }
    }

    private void clearSpinnerInternal() {
        // Called from within synchronized(lock) — just interrupt, no join (avoids deadlock)
        var thread = spinnerThread;
        if (thread != null) {
            thread.interrupt();
            spinnerThread = null;
        }
    }

    @Override
    public void clear() {
        out.print("\033[2J\033[H");
        out.flush();
    }

    private void startToolZoneSpinner() {
        clearSpinner();
        spinnerThread = Thread.ofVirtual().start(() -> {
            var frames = new String[]{"⠋", "⠙", "⠹", "⠸", "⠼", "⠴", "⠦", "⠧", "⠇", "⠏"};
            int i = 0;
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    var costStr = formatCost();
                    synchronized (lock) {
                        out.print("\r\033[2K" + DIM + "  " + frames[i % frames.length] + " Working..." + costStr + RESET);
                        out.flush();
                    }
                    i++;
                    Thread.sleep(80);
                }
            } catch (InterruptedException _) {}
            synchronized (lock) {
                out.print("\r\033[2K");
                out.flush();
            }
        });
    }

    private void redrawToolZone() {
        if (renderedToolLines > 0) {
            out.print("\033[" + renderedToolLines + "A");
            for (int i = 0; i < renderedToolLines; i++) {
                out.print("\033[2K\n");
            }
            out.print("\033[" + renderedToolLines + "A");
        }

        int start = Math.max(0, toolEntries.size() - MAX_VISIBLE_TOOLS);
        int count = 0;

        if (start > 0) {
            out.println(DIM + "  ... " + start + " more" + RESET);
            count++;
        }

        for (int i = start; i < toolEntries.size(); i++) {
            var entry = toolEntries.get(i);
            if (entry.error != null) {
                out.println(RED + "  X " + entry.toolName + RESET + DIM + " " + entry.summary + RESET);
            } else if (entry.denied) {
                out.println(YELLOW + "  - " + RESET + DIM + entry.toolName + " " + entry.summary + RESET);
            } else if (entry.done) {
                out.println(GREEN + "  + " + RESET + CYAN + entry.toolName + RESET + DIM + " " + entry.summary + RESET);
            } else {
                out.println(YELLOW + "  * " + RESET + CYAN + entry.toolName + RESET + DIM + " " + entry.summary + RESET);
            }
            count++;
        }

        out.flush();
        renderedToolLines = count;
    }

    /** Mark all current tool entries as denied and redraw. */
    public void markToolsDenied() {
        synchronized (lock) {
            for (var entry : toolEntries) {
                if (!entry.done) {
                    entry.done = true;
                    entry.denied = true;
                }
            }
            if (!toolEntries.isEmpty()) {
                redrawToolZone();
            }
        }
    }

    /** Flush the tool zone and clear spinner, preparing for interactive input. */
    public void prepareForInput() {
        clearSpinner(); // Stop spinner first, outside lock (join safely)
        synchronized (lock) {
            if (inToolZone) {
                for (var entry : toolEntries) {
                    entry.done = true;
                }
                if (!toolEntries.isEmpty()) {
                    redrawToolZone();
                    out.println();
                }
                toolEntries.clear();
                renderedToolLines = 0;
                inToolZone = false;
            }
        }
    }

    private void flushToolZone() {
        if (inToolZone) {
            clearSpinner();
            for (var entry : toolEntries) {
                entry.done = true;
            }
            if (!toolEntries.isEmpty()) {
                redrawToolZone();
                out.println();
            }
            toolEntries.clear();
            renderedToolLines = 0;
            inToolZone = false;
        }
    }

    private String formatCost() {
        if (latestCost == null) return "";
        if (latestCost.dollars() > 0) {
            return DIM + "  $" + String.format("%.4f", latestCost.dollars()) + RESET;
        }
        return DIM + "  " + latestCost.inputTokens() + " in / " + latestCost.outputTokens() + " out" + RESET;
    }

    private String summarizeInput(String toolName, String input) {
        if (input == null || input.isBlank()) return "";
        try {
            var node = new com.fasterxml.jackson.databind.ObjectMapper().readTree(input);
            return switch (toolName.toLowerCase()) {
                case "bash" -> truncate(node.path("command").asText(""), 80);
                case "read" -> node.path("file_path").asText("");
                case "write" -> node.path("file_path").asText("");
                case "edit" -> node.path("file_path").asText("");
                case "glob" -> node.path("pattern").asText("");
                case "grep" -> node.path("pattern").asText("");
                default -> truncate(input, 60);
            };
        } catch (Exception _) {
            return truncate(input, 60);
        }
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "";
        s = s.replace("\n", " ").replace("\r", "");
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "…";
    }

    private static class ToolEntry {
        final String toolName;
        final String summary;
        boolean done;
        boolean denied;
        String error;

        ToolEntry(String toolName, String summary, boolean done) {
            this.toolName = toolName;
            this.summary = summary;
            this.done = done;
        }
    }
}
