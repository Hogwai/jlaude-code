package com.jlaude.adapters.tools;

import com.jlaude.domain.model.ToolSuccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class WriteToolTest {
    @TempDir Path tempDir;

    @Test void writesNewFile() throws IOException {
        var file = tempDir.resolve("new.txt");
        var result = new WriteTool().execute("{\"file_path\":\"" + file + "\",\"content\":\"hello world\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(Files.readString(file)).isEqualTo("hello world");
    }

    @Test void createsParentDirectories() throws IOException {
        var file = tempDir.resolve("sub/dir/new.txt");
        var result = new WriteTool().execute("{\"file_path\":\"" + file + "\",\"content\":\"nested\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(Files.readString(file)).isEqualTo("nested");
    }

    @Test void overwritesExistingFile() throws IOException {
        var file = tempDir.resolve("existing.txt");
        Files.writeString(file, "old content");
        var result = new WriteTool().execute("{\"file_path\":\"" + file + "\",\"content\":\"new content\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(Files.readString(file)).isEqualTo("new content");
    }
}
