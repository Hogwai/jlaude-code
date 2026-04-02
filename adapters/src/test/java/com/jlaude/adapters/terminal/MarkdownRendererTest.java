package com.jlaude.adapters.terminal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MarkdownRendererTest {
    private final MarkdownRenderer renderer = new MarkdownRenderer();

    @Test void rendersBoldText() {
        assertThat(renderer.toAnsi("hello **world**")).isEqualTo("hello \033[1mworld\033[0m");
    }

    @Test void rendersInlineCode() {
        assertThat(renderer.toAnsi("use `foo()` here")).isEqualTo("use \033[36mfoo()\033[0m here");
    }

    @Test void rendersCodeBlock() {
        var md = "before\n```java\nint x = 1;\n```\nafter";
        var result = renderer.toAnsi(md);
        assertThat(result).contains("int x = 1;").contains("before").contains("after");
    }

    @Test void rendersPlainTextUnchanged() {
        assertThat(renderer.toAnsi("just plain text")).isEqualTo("just plain text");
    }

    @Test void rendersItalicText() {
        assertThat(renderer.toAnsi("hello *world*")).isEqualTo("hello \033[3mworld\033[0m");
    }

    @Test
    void codeBlockContentNotTransformed() {
        var renderer = new MarkdownRenderer();
        var input = "Before\n```java\n**not bold** and `not inline`\n```\nAfter **bold**";
        var result = renderer.toAnsi(input);
        // Inside code block: **not bold** should NOT be bolded
        assertThat(result).contains("**not bold**");
        // Outside code block: **bold** SHOULD be bolded
        assertThat(result).contains("\033[1mbold\033[0m");
    }
}
