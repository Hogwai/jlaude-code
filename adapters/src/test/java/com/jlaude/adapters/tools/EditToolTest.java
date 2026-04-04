package com.jlaude.adapters.tools;

import com.jlaude.domain.model.ToolError;
import com.jlaude.domain.model.ToolSuccess;
import com.jlaude.ports.ToolContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class EditToolTest {
    @TempDir Path tempDir;

    private String jsonPath(Path p) { return p.toString().replace("\\", "\\\\"); }

    @Test void replacesUniqueString() throws IOException {
        var file = tempDir.resolve("test.java");
        Files.writeString(file, "public class Foo {\n    int x = 1;\n}");
        var ctx = new ToolContext(tempDir, null, null);
        var result = new EditTool().execute("{\"file_path\":\"" + jsonPath(file) + "\",\"old_string\":\"int x = 1;\",\"new_string\":\"int x = 42;\"}", ctx);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(Files.readString(file)).isEqualTo("public class Foo {\n    int x = 42;\n}");
    }

    @Test void failsWhenOldStringNotFound() throws IOException {
        var file = tempDir.resolve("test.java");
        Files.writeString(file, "hello world");
        var ctx = new ToolContext(tempDir, null, null);
        var result = new EditTool().execute("{\"file_path\":\"" + jsonPath(file) + "\",\"old_string\":\"not here\",\"new_string\":\"replacement\"}", ctx);
        assertThat(result).isInstanceOf(ToolError.class);
        assertThat(((ToolError) result).error()).contains("not found");
    }

    @Test void failsWhenOldStringNotUnique() throws IOException {
        var file = tempDir.resolve("test.java");
        Files.writeString(file, "foo bar foo");
        var ctx = new ToolContext(tempDir, null, null);
        var result = new EditTool().execute("{\"file_path\":\"" + jsonPath(file) + "\",\"old_string\":\"foo\",\"new_string\":\"baz\"}", ctx);
        assertThat(result).isInstanceOf(ToolError.class);
        assertThat(((ToolError) result).error()).contains("not unique");
    }

    @Test void replacesAllWhenFlagSet() throws IOException {
        var file = tempDir.resolve("test.java");
        Files.writeString(file, "foo bar foo");
        var ctx = new ToolContext(tempDir, null, null);
        var result = new EditTool().execute("{\"file_path\":\"" + jsonPath(file) + "\",\"old_string\":\"foo\",\"new_string\":\"baz\",\"replace_all\":true}", ctx);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(Files.readString(file)).isEqualTo("baz bar baz");
    }

    @Test
    void rejectsEditOutsideWorkingDirectory(@TempDir Path workDir) throws Exception {
        var outsideFile = workDir.getParent()
                                 .resolve("escape.txt");
        Files.writeString(outsideFile, "original");
        var tool = new EditTool();
        var ctx = new ToolContext(workDir, null, null);
        var result = tool.execute("{\"file_path\":\"" + jsonPath(outsideFile) + "\",\"old_string\":\"original\",\"new_string\":\"modified\"}", ctx);
        assertThat(result).isInstanceOf(ToolError.class);
        assertThat(((ToolError) result).error()).contains("Cannot write outside working directory");
        assertThat(Files.readString(outsideFile)).isEqualTo("original");
    }
}
