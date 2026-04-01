package com.jlaude.adapters.tools;

import com.fasterxml.jackson.databind.JsonNode;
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

public class ReadTool implements Tool {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override public String name() { return "read"; }
    @Override public String displayName() { return "Read"; }
    @Override public String description() { return "Reads a file from the filesystem."; }
    @Override public String inputSchema() {
        return "{\"type\":\"object\",\"properties\":{\"file_path\":{\"type\":\"string\"},\"offset\":{\"type\":\"integer\"},\"limit\":{\"type\":\"integer\"}},\"required\":[\"file_path\"]}";
    }
    @Override public PermissionLevel requiredPermission() { return PermissionLevel.ALWAYS_ALLOW; }

    @Override
    public ToolResult execute(String input, ToolContext context) {
        try {
            JsonNode node = MAPPER.readTree(input);
            var filePath = Path.of(node.get("file_path").asText());
            if (!Files.exists(filePath)) return new ToolError("File not found: " + filePath);
            var lines = Files.readAllLines(filePath);
            int offset = node.has("offset") ? node.get("offset").asInt() : 1;
            int limit = node.has("limit") ? node.get("limit").asInt() : lines.size();
            int startIndex = Math.max(0, offset - 1);
            int endIndex = Math.min(lines.size(), startIndex + limit);
            var output = new StringBuilder();
            for (int i = startIndex; i < endIndex; i++) {
                output.append(i + 1).append('\t').append(lines.get(i)).append('\n');
            }
            return new ToolSuccess(output.toString().stripTrailing());
        } catch (IOException e) { return new ToolError("Failed to read file: " + e.getMessage()); }
    }
}
