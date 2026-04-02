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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class EditTool implements Tool {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String PARAM_FILE_PATH = "file_path";
    private static final String PARAM_OLD_STRING = "old_string";
    private static final String PARAM_NEW_STRING = "new_string";
    private static final String PARAM_REPLACE_ALL = "replace_all";

    @Override public String name() { return "edit"; }
    @Override public String displayName() { return "Edit"; }
    @Override public String description() { return "Performs exact string replacements in files."; }
    @Override public String inputSchema() {
        return "{\"type\":\"object\",\"properties\":{\"file_path\":{\"type\":\"string\"},\"old_string\":{\"type\":\"string\"},\"new_string\":{\"type\":\"string\"},\"replace_all\":{\"type\":\"boolean\",\"default\":false}},\"required\":[\"file_path\",\"old_string\",\"new_string\"]}";
    }
    @Override public PermissionLevel requiredPermission() { return PermissionLevel.ASK_USER; }

    @Override
    public ToolResult execute(String input, ToolContext context) {
        try {
            var node = MAPPER.readTree(input);
            var filePath = Path.of(node.get(PARAM_FILE_PATH)
                                       .asText());
            var absolutePath = filePath.toAbsolutePath()
                                       .normalize();
            var workDir = context.workingDirectory()
                                 .toAbsolutePath()
                                 .normalize();
            if (!absolutePath.startsWith(workDir)) {
                return new ToolError("Cannot write outside working directory: " + filePath);
            }
            var oldString = node.get(PARAM_OLD_STRING)
                                .asText();
            var newString = node.get(PARAM_NEW_STRING)
                                .asText();
            boolean replaceAll = node.has(PARAM_REPLACE_ALL) && node.get(PARAM_REPLACE_ALL)
                                                                    .asBoolean();

            if (!Files.exists(filePath)) return new ToolError("File not found: " + filePath);
            var content = Files.readString(filePath);
            if (!content.contains(oldString)) return new ToolError("old_string not found in " + filePath);

            if (!replaceAll) {
                int first = content.indexOf(oldString);
                int second = content.indexOf(oldString, first + 1);
                if (second != -1) return new ToolError("old_string is not unique in " + filePath + ". Use replace_all or provide more context.");
            }

            var updated = replaceAll
                    ? content.replace(oldString, newString)
                    : content.replaceFirst(Pattern.quote(oldString), Matcher.quoteReplacement(newString));

            Files.writeString(filePath, updated);
            return new ToolSuccess("File edited: " + filePath);
        } catch (IOException e) { return new ToolError("Failed to edit file: " + e.getMessage()); }
    }
}
