package com.jlaude.adapters.tools;

import com.jlaude.domain.model.ToolError;
import com.jlaude.domain.model.ToolSuccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ReadToolTest {
    @TempDir Path tempDir;

    @Test void readsFileContent() throws IOException {
        var file = tempDir.resolve("test.txt");
        Files.writeString(file, "line1\nline2\nline3");
        var result = new ReadTool().execute("{\"file_path\":\"" + file + "\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(((ToolSuccess) result).output()).contains("1\tline1").contains("2\tline2").contains("3\tline3");
    }

    @Test void readsWithOffsetAndLimit() throws IOException {
        var file = tempDir.resolve("test.txt");
        Files.writeString(file, "line1\nline2\nline3\nline4\nline5");
        var result = new ReadTool().execute("{\"file_path\":\"" + file + "\",\"offset\":2,\"limit\":2}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output).contains("2\tline2").contains("3\tline3");
        assertThat(output).doesNotContain("line1").doesNotContain("line4");
    }

    @Test void returnsErrorForMissingFile() {
        var result = new ReadTool().execute("{\"file_path\":\"/nonexistent/file.txt\"}", null);
        assertThat(result).isInstanceOf(ToolError.class);
        assertThat(((ToolError) result).error()).contains("not found");
    }
}
