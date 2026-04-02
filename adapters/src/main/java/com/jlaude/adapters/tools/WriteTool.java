package com.jlaude.adapters.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jlaude.domain.model.PermissionLevel;
import com.jlaude.domain.model.ToolError;
import com.jlaude.domain.model.ToolResult;
import com.jlaude.domain.model.ToolSuccess;
import com.jlaude.ports.Tool;
import com.jlaude.ports.ToolContext;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class WriteTool implements Tool {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override public String name() { return "write"; }
    @Override public String displayName() { return "Write"; }
    @Override public String description() { return "Writes content to a file."; }
    @Override public String inputSchema() {
        return "{\"type\":\"object\",\"properties\":{\"file_path\":{\"type\":\"string\"},\"content\":{\"type\":\"string\"}},\"required\":[\"file_path\",\"content\"]}";
    }
    @Override public PermissionLevel requiredPermission() { return PermissionLevel.ASK_USER; }

    @Override
    public ToolResult execute(String input, ToolContext context) {
        try {
            var node = MAPPER.readTree(input);
            var filePath = Path.of(node.get("file_path").asText());
            var absolutePath = filePath.toAbsolutePath()
                                       .normalize();
            var workDir = context.workingDirectory()
                                 .toAbsolutePath()
                                 .normalize();
            if (!absolutePath.startsWith(workDir)) {
                return new ToolError("Cannot write outside working directory: " + filePath);
            }
            var content = node.get("content").asText();
            Files.createDirectories(filePath.getParent());
            Files.writeString(filePath, content);
            return new ToolSuccess("File written: " + filePath);
        } catch (IOException e) { return new ToolError("Failed to write file: " + e.getMessage()); }
    }
}
