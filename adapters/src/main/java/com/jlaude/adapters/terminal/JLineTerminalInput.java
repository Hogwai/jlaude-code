package com.jlaude.adapters.terminal;

import com.jlaude.ports.TerminalInput;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

import java.io.IOException;
import java.util.List;

public class JLineTerminalInput implements TerminalInput, AutoCloseable {
    private final LineReader reader;

    public JLineTerminalInput() throws IOException {
        Terminal terminal = TerminalBuilder.builder().system(true).build();
        this.reader = LineReaderBuilder.builder()
                .terminal(terminal)
                .option(LineReader.Option.DISABLE_EVENT_EXPANSION, true)
                .variable(LineReader.SECONDARY_PROMPT_PATTERN, "  ")
                .build();
    }

    @Override
    public String readLine(String prompt) {
        try {
            return reader.readLine(prompt);
        } catch (UserInterruptException _) {
            return null; // Ctrl+C
        } catch (EndOfFileException _) {
            throw new JlaudeExitException(); // Ctrl+D
        }
    }

    /**
     * Prompt-based selector using readLine. Displays options with shortcut keys,
     * user types a shortcut letter + Enter.
     * Returns the index of the selected option, or -1 if cancelled.
     */
    public int select(String prompt, List<String> options, List<Character> shortcuts) {
        var writer = reader.getTerminal().writer();
        writer.println(prompt);
        for (int i = 0; i < options.size(); i++) {
            writer.println("  (" + shortcuts.get(i) + ") " + options.get(i));
        }
        writer.flush();
        var answer = readLine("  > ");
        if (answer == null || answer.isBlank()) return -1;
        char ch = answer.trim().toLowerCase().charAt(0);
        for (int i = 0; i < shortcuts.size(); i++) {
            if (shortcuts.get(i) == ch) return i;
        }
        return -1;
    }

    public Terminal getTerminal() {
        return reader.getTerminal();
    }

    @Override
    public void close() {
        try {
            reader.getTerminal()
                  .close();
        } catch (Exception _) {
        }
    }

    public static class JlaudeExitException extends RuntimeException {
        public JlaudeExitException() { super("User requested exit"); }
    }
}
