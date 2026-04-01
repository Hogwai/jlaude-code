package com.jlaude.adapters.tools;

import com.jlaude.domain.model.ToolSuccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class GrepToolTest {
    @TempDir Path tempDir;

    @Test void findsMatchingLines() throws IOException {
        Files.writeString(tempDir.resolve("App.java"), "class App {\n    int count = 0;\n}");
        Files.writeString(tempDir.resolve("Test.java"), "class Test {\n    int count = 1;\n}");
        var result = new GrepTool().execute("{\"pattern\":\"count\",\"path\":\"" + tempDir + "\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output).contains("count").contains("App.java").contains("Test.java");
    }

    @Test void supportsRegexPatterns() throws IOException {
        Files.writeString(tempDir.resolve("code.java"), "int x = 42;\nString name = \"test\";\nint y = 99;");
        var result = new GrepTool().execute("{\"pattern\":\"int \\\\w+ = \\\\d+\",\"path\":\"" + tempDir + "\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output).contains("int x = 42").contains("int y = 99");
        assertThat(output).doesNotContain("String name");
    }

    @Test void filtersWithGlobPattern() throws IOException {
        Files.writeString(tempDir.resolve("App.java"), "hello world");
        Files.writeString(tempDir.resolve("readme.md"), "hello world");
        var result = new GrepTool().execute("{\"pattern\":\"hello\",\"path\":\"" + tempDir + "\",\"glob\":\"*.java\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output).contains("App.java");
        assertThat(output).doesNotContain("readme.md");
    }
}
