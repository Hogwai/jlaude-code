package com.jlaude.adapters.terminal;

import java.util.regex.Pattern;

public class MarkdownRenderer {
    private static final String RESET = "\033[0m";
    private static final String BOLD = "\033[1m";
    private static final String ITALIC = "\033[3m";
    private static final String DIM = "\033[2m";
    private static final String CYAN = "\033[36m";
    private static final String GREEN = "\033[32m";
    private static final String YELLOW = "\033[33m";
    private static final String UNDERLINE = "\033[4m";

    private static final Pattern CODE_BLOCK = Pattern.compile("```\\w*\\n(.*?)```", Pattern.DOTALL);
    private static final Pattern INLINE_CODE = Pattern.compile("`([^`]+)`");
    private static final Pattern BOLD_TEXT = Pattern.compile("\\*\\*(.+?)\\*\\*");
    private static final Pattern ITALIC_TEXT = Pattern.compile("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)");
    private static final Pattern LINK = Pattern.compile("\\[([^]]+)]\\(([^)]+)\\)");
    private static final Pattern HEADING = Pattern.compile("^(#{1,3})\\s+(.+)$", Pattern.MULTILINE);
    private static final Pattern BULLET = Pattern.compile("^(\\s*)[-*]\\s+", Pattern.MULTILINE);
    private static final Pattern NUMBERED = Pattern.compile("^(\\s*)\\d+\\.\\s+", Pattern.MULTILINE);
    private static final Pattern HORIZONTAL_RULE = Pattern.compile("^---+$", Pattern.MULTILINE);

    public String toAnsi(String markdown) {
        // Extract code blocks into placeholders to protect their content
        var codeBlocks = new java.util.ArrayList<String>();
        var result = CODE_BLOCK.matcher(markdown)
                               .replaceAll(m -> {
                                   int index = codeBlocks.size();
                                   codeBlocks.add(DIM + "  " + m.group(1)
                                                                .stripTrailing()
                                                                .replace("\n", "\n  ") + RESET);
                                   return "\0CODEBLOCK_" + index + "\0";
                               });

        // Headings
        result = HEADING.matcher(result).replaceAll(m -> {
            int level = m.group(1).length();
            return switch (level) {
                case 1 -> BOLD + CYAN + m.group(2) + RESET;
                case 2 -> BOLD + m.group(2) + RESET;
                default -> BOLD + DIM + m.group(2) + RESET;
            };
        });

        // Horizontal rules
        result = HORIZONTAL_RULE.matcher(result).replaceAll(DIM + "─".repeat(40) + RESET);

        // Links
        result = LINK.matcher(result).replaceAll(m -> UNDERLINE + CYAN + m.group(1) + RESET);

        // Inline code
        result = INLINE_CODE.matcher(result).replaceAll(m -> CYAN + m.group(1) + RESET);

        // Bold
        result = BOLD_TEXT.matcher(result).replaceAll(m -> BOLD + m.group(1) + RESET);

        // Italic
        result = ITALIC_TEXT.matcher(result).replaceAll(m -> ITALIC + m.group(1) + RESET);

        // Bullets
        result = BULLET.matcher(result).replaceAll(m -> m.group(1) + GREEN + "  • " + RESET);

        // Numbered lists
        result = NUMBERED.matcher(result).replaceAll(m -> m.group(1) + "  " + m.group(0).trim() + " ");

        // Restore code blocks
        for (int i = 0; i < codeBlocks.size(); i++) {
            result = result.replace("\0CODEBLOCK_" + i + "\0", codeBlocks.get(i));
        }

        return result;
    }
}
