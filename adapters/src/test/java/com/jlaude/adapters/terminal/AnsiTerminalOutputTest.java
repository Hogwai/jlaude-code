package com.jlaude.adapters.terminal;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

import static org.assertj.core.api.Assertions.assertThat;

class AnsiTerminalOutputTest {

    private String stripAnsi(String s) {
        return s.replaceAll("\033\\[[0-9;]*m", "");
    }

    @Test void renderSeparatorOutputsFullWidthLine() {
        var bytes = new ByteArrayOutputStream();
        var out = new AnsiTerminalOutput(new PrintStream(bytes), null); // null terminal → width 80
        out.renderSeparator();
        var text = bytes.toString();
        assertThat(text).contains("─");
        assertThat(stripAnsi(text).strip()).hasSize(80);
    }

    @Test void renderInputZoneContainsDirectoryAndModel() {
        var bytes = new ByteArrayOutputStream();
        var out = new AnsiTerminalOutput(new PrintStream(bytes), null);
        out.renderInputZone("~/sandbox/jlaude-code", "claude-sonnet-4-6");
        var text = stripAnsi(bytes.toString());
        assertThat(text).contains("~/sandbox/jlaude-code");
        assertThat(text).contains("claude-sonnet-4-6");
        assertThat(text).contains("─");
    }
}
