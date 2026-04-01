package com.jlaude.adapters.tools;

import com.jlaude.domain.model.ToolSuccess;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class GlobToolTest {
    @TempDir Path tempDir;

    @Test void findsFilesByGlobPattern() throws IOException {
        Files.writeString(tempDir.resolve("App.java"), "class App {}");
        Files.writeString(tempDir.resolve("Test.java"), "class Test {}");
        Files.writeString(tempDir.resolve("readme.md"), "# README");
        var result = new GlobTool().execute("{\"pattern\":\"**/*.java\",\"path\":\"" + tempDir + "\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output).contains("App.java").contains("Test.java");
        assertThat(output).doesNotContain("readme.md");
    }

    @Test void findsFilesInSubdirectories() throws IOException {
        var subDir = tempDir.resolve("src/main");
        Files.createDirectories(subDir);
        Files.writeString(subDir.resolve("Main.java"), "class Main {}");
        var result = new GlobTool().execute("{\"pattern\":\"**/*.java\",\"path\":\"" + tempDir + "\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(((ToolSuccess) result).output()).contains("Main.java");
    }
}
