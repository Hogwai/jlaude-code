package com.jlaude.ports;

import com.jlaude.domain.model.Cost;
import com.jlaude.domain.model.ToolResult;

public interface TerminalOutput {
    void renderText(String text);
    void renderMarkdown(String markdown);
    void renderToolUse(String toolName, String input);
    void renderToolResult(ToolResult result);
    void renderCost(Cost cost);
    void renderSpinner(String message);
    void clearSpinner();
    void clear();
    void renderInputZone(String directory, String model);
    void renderSeparator();

    default void pulse() {
    }
}
