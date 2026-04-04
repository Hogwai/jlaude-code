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

class WriteToolTest {
    @TempDir Path tempDir;

    private String jsonPath(Path p) { return p.toString().replace("\\", "\\\\"); }

    @Test void writesNewFile() throws IOException {
        var file = tempDir.resolve("new.txt");
        var ctx = new ToolContext(tempDir, null, null);
        var result = new WriteTool().execute("{\"file_path\":\"" + jsonPath(file) + "\",\"content\":\"hello world\"}", ctx);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(Files.readString(file)).isEqualTo("hello world");
    }

    @Test void createsParentDirectories() throws IOException {
        var file = tempDir.resolve("sub/dir/new.txt");
        var ctx = new ToolContext(tempDir, null, null);
        var result = new WriteTool().execute("{\"file_path\":\"" + jsonPath(file) + "\",\"content\":\"nested\"}", ctx);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(Files.readString(file)).isEqualTo("nested");
    }

    @Test void overwritesExistingFile() throws IOException {
        var file = tempDir.resolve("existing.txt");
        Files.writeString(file, "old content");
        var ctx = new ToolContext(tempDir, null, null);
        var result = new WriteTool().execute("{\"file_path\":\"" + jsonPath(file) + "\",\"content\":\"new content\"}", ctx);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(Files.readString(file)).isEqualTo("new content");
    }

    @Test
    void rejectsWriteOutsideWorkingDirectory(@TempDir Path workDir) {
        var tool = new WriteTool();
        var outsidePath = workDir.getParent()
                                 .resolve("escape.txt");
        var ctx = new ToolContext(workDir, null, null);
        var result = tool.execute("{\"file_path\":\"" + jsonPath(outsidePath) + "\",\"content\":\"pwned\"}", ctx);
        assertThat(result).isInstanceOf(ToolError.class);
        assertThat(((ToolError) result).error()).contains("Cannot write outside working directory");
    }
}
