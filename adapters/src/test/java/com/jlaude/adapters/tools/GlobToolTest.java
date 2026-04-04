package com.jlaude.adapters.tools;

import com.jlaude.domain.model.ToolSuccess;
import com.jlaude.ports.ToolContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class GlobToolTest {
    @TempDir Path tempDir;

    private String jsonPath(Path p) { return p.toString().replace("\\", "\\\\"); }

    @Test void findsFilesByGlobPattern() throws IOException {
        Files.writeString(tempDir.resolve("App.java"), "class App {}");
        Files.writeString(tempDir.resolve("Test.java"), "class Test {}");
        Files.writeString(tempDir.resolve("readme.md"), "# README");
        var result = new GlobTool().execute("{\"pattern\":\"**/*.java\",\"path\":\"" + jsonPath(tempDir) + "\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output).contains("App.java").contains("Test.java");
        assertThat(output).doesNotContain("readme.md");
    }

    @Test void findsFilesInSubdirectories() throws IOException {
        var subDir = tempDir.resolve("src/main");
        Files.createDirectories(subDir);
        Files.writeString(subDir.resolve("Main.java"), "class Main {}");
        var result = new GlobTool().execute("{\"pattern\":\"**/*.java\",\"path\":\"" + jsonPath(tempDir) + "\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(((ToolSuccess) result).output()).contains("Main.java");
    }

    @Test
    void excludesGitDirectory(@TempDir Path tempDir) throws Exception {
        var gitDir = tempDir.resolve(".git/objects");
        Files.createDirectories(gitDir);
        Files.writeString(gitDir.resolve("pack.idx"), "binary");
        Files.writeString(tempDir.resolve("real.txt"), "content");

        var tool = new GlobTool();
        var result = tool.execute("{\"pattern\":\"**/*\",\"path\":\"" + jsonPath(tempDir) + "\"}", ctx());
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(((ToolSuccess) result).output()).contains("real.txt");
        assertThat(((ToolSuccess) result).output()).doesNotContain("pack.idx");
    }

    @Test
    void truncatesAtMaxResults(@TempDir Path tempDir) throws Exception {
        for (int i = 0; i < 250; i++) {
            Files.writeString(tempDir.resolve("file" + String.format("%03d", i) + ".txt"), "x");
        }
        var tool = new GlobTool();
        var result = tool.execute("{\"pattern\":\"**/*.txt\",\"path\":\"" + jsonPath(tempDir) + "\"}", ctx());
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output).contains("... (50 more results, refine your search)");
        assertThat(output.lines()
                         .filter(l -> l.endsWith(".txt"))
                         .count()).isEqualTo(200);
    }

    private ToolContext ctx() {
        return new ToolContext(Path.of(System.getProperty("user.dir")), null, null);
    }
}
