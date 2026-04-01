package com.jlaude.adapters.tools;

import com.jlaude.domain.model.ToolError;
import com.jlaude.domain.model.ToolSuccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class EditToolTest {
    @TempDir Path tempDir;

    @Test void replacesUniqueString() throws IOException {
        var file = tempDir.resolve("test.java");
        Files.writeString(file, "public class Foo {\n    int x = 1;\n}");
        var result = new EditTool().execute("{\"file_path\":\"" + file + "\",\"old_string\":\"int x = 1;\",\"new_string\":\"int x = 42;\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(Files.readString(file)).isEqualTo("public class Foo {\n    int x = 42;\n}");
    }

    @Test void failsWhenOldStringNotFound() throws IOException {
        var file = tempDir.resolve("test.java");
        Files.writeString(file, "hello world");
        var result = new EditTool().execute("{\"file_path\":\"" + file + "\",\"old_string\":\"not here\",\"new_string\":\"replacement\"}", null);
        assertThat(result).isInstanceOf(ToolError.class);
        assertThat(((ToolError) result).error()).contains("not found");
    }

    @Test void failsWhenOldStringNotUnique() throws IOException {
        var file = tempDir.resolve("test.java");
        Files.writeString(file, "foo bar foo");
        var result = new EditTool().execute("{\"file_path\":\"" + file + "\",\"old_string\":\"foo\",\"new_string\":\"baz\"}", null);
        assertThat(result).isInstanceOf(ToolError.class);
        assertThat(((ToolError) result).error()).contains("not unique");
    }

    @Test void replacesAllWhenFlagSet() throws IOException {
        var file = tempDir.resolve("test.java");
        Files.writeString(file, "foo bar foo");
        var result = new EditTool().execute("{\"file_path\":\"" + file + "\",\"old_string\":\"foo\",\"new_string\":\"baz\",\"replace_all\":true}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(Files.readString(file)).isEqualTo("baz bar baz");
    }
}
