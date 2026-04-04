package com.jlaude.adapters.tools;

import com.jlaude.domain.model.ToolSuccess;
import com.jlaude.ports.ToolContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class GrepToolTest {
    @TempDir Path tempDir;

    private String jsonPath(Path p) { return p.toString().replace("\\", "\\\\"); }

    private ToolContext ctx() {
        return new ToolContext(Path.of(System.getProperty("user.dir")), null, null);
    }

    @Test void findsMatchingLines() throws IOException {
        Files.writeString(tempDir.resolve("App.java"), "class App {\n    int count = 0;\n}");
        Files.writeString(tempDir.resolve("Test.java"), "class Test {\n    int count = 1;\n}");
        var result = new GrepTool().execute("{\"pattern\":\"count\",\"path\":\"" + jsonPath(tempDir) + "\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output).contains("count").contains("App.java").contains("Test.java");
    }

    @Test void supportsRegexPatterns() throws IOException {
        Files.writeString(tempDir.resolve("code.java"), "int x = 42;\nString name = \"test\";\nint y = 99;");
        var result = new GrepTool().execute("{\"pattern\":\"int \\\\w+ = \\\\d+\",\"path\":\"" + jsonPath(tempDir) + "\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output).contains("int x = 42").contains("int y = 99");
        assertThat(output).doesNotContain("String name");
    }

    @Test void filtersWithGlobPattern() throws IOException {
        Files.writeString(tempDir.resolve("App.java"), "hello world");
        Files.writeString(tempDir.resolve("readme.md"), "hello world");
        var result = new GrepTool().execute("{\"pattern\":\"hello\",\"path\":\"" + jsonPath(tempDir) + "\",\"glob\":\"*.java\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output).contains("App.java");
        assertThat(output).doesNotContain("readme.md");
    }

    @Test
    void excludesGitDirectory(@TempDir Path tempDir) throws Exception {
        var gitDir = tempDir.resolve(".git/refs");
        Files.createDirectories(gitDir);
        Files.writeString(gitDir.resolve("HEAD"), "findme");
        Files.writeString(tempDir.resolve("source.txt"), "findme here");

        var tool = new GrepTool();
        var result = tool.execute("{\"pattern\":\"findme\",\"path\":\"" + jsonPath(tempDir) + "\"}", ctx());
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(((ToolSuccess) result).output()).contains("source.txt");
        assertThat(((ToolSuccess) result).output()).doesNotContain(".git");
    }

    @Test
    void skipsBinaryFiles(@TempDir Path tempDir) throws Exception {
        Files.write(tempDir.resolve("binary.bin"), new byte[]{0x00, 0x01, 0x02, 0x48, 0x65, 0x6C, 0x6C, 0x6F});
        Files.writeString(tempDir.resolve("text.txt"), "Hello world");

        var tool = new GrepTool();
        var result = tool.execute("{\"pattern\":\"Hello\",\"path\":\"" + jsonPath(tempDir) + "\"}", ctx());
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(((ToolSuccess) result).output()).contains("text.txt");
        assertThat(((ToolSuccess) result).output()).doesNotContain("binary.bin");
    }

    @Test
    void truncatesAtMaxResults(@TempDir Path tempDir) throws Exception {
        var sb = new StringBuilder();
        for (int i = 0; i < 250; i++) {
            sb.append("match line ")
              .append(i)
              .append("\n");
        }
        Files.writeString(tempDir.resolve("bigfile.txt"), sb.toString());

        var tool = new GrepTool();
        var result = tool.execute("{\"pattern\":\"match\",\"path\":\"" + jsonPath(tempDir) + "\"}", ctx());
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output).contains("... (");
        assertThat(output).contains("more results, refine your search)");
    }
}
