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
    private static final String PARAM_FILE_PATH = "file_path";
    private static final String PARAM_OFFSET = "offset";
    private static final String PARAM_LIMIT = "limit";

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
            var filePath = Path.of(node.get(PARAM_FILE_PATH)
                                       .asText());
            if (!Files.exists(filePath)) return new ToolError("File not found: " + filePath);

            int offset = node.has(PARAM_OFFSET) ? node.get(PARAM_OFFSET)
                                                      .asInt() : 1;
            int limit = node.has(PARAM_LIMIT) ? node.get(PARAM_LIMIT)
                                                    .asInt() : Integer.MAX_VALUE;
            int startLine = Math.max(1, offset);

            var output = new StringBuilder();
            try (var reader = Files.newBufferedReader(filePath)) {
                String line;
                int lineNum = 0;
                int collected = 0;
                while ((line = reader.readLine()) != null) {
                    lineNum++;
                    if (lineNum < startLine) continue;
                    if (collected >= limit) break;
                    output.append(lineNum)
                          .append('\t')
                          .append(line)
                          .append('\n');
                    collected++;
                }
            }
            return new ToolSuccess(output.toString().stripTrailing());
        } catch (IOException e) { return new ToolError("Failed to read file: " + e.getMessage()); }
    }
}
