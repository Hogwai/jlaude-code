package com.jlaude.adapters.terminal;

import com.jlaude.ports.TerminalInput;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

import java.io.IOException;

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
