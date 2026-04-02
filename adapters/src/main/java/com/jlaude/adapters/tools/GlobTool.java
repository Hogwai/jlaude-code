package com.jlaude.adapters.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jlaude.domain.model.PermissionLevel;
import com.jlaude.domain.model.ToolError;
import com.jlaude.domain.model.ToolResult;
import com.jlaude.domain.model.ToolSuccess;
import com.jlaude.ports.Tool;
import com.jlaude.ports.ToolContext;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class GlobTool implements Tool {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_RESULTS = 200;
    private static final String PARAM_PATTERN = "pattern";
    private static final String PARAM_PATH = "path";
    private static final Set<String> EXCLUDED_DIRS = Set.of(
            ".git", "node_modules", "build", "target", ".gradle", ".idea", "out", "dist");
    @Override public String name() { return "glob"; }
    @Override public String displayName() { return "Glob"; }
    @Override public String description() { return "Finds files matching a glob pattern."; }
    @Override public String inputSchema() {
        return "{\"type\":\"object\",\"properties\":{\"pattern\":{\"type\":\"string\"},\"path\":{\"type\":\"string\"}},\"required\":[\"pattern\"]}";
    }
    @Override public PermissionLevel requiredPermission() { return PermissionLevel.ALWAYS_ALLOW; }

    @Override
    public ToolResult execute(String input, ToolContext context) {
        try {
            var node = MAPPER.readTree(input);
            var pattern = node.get(PARAM_PATTERN)
                              .asText();
            var basePath = node.has(PARAM_PATH) ? Path.of(node.get(PARAM_PATH)
                                                              .asText()) : Path.of(System.getProperty("user.dir"));
            var matcher = FileSystems.getDefault().getPathMatcher("glob:" + pattern);
            List<String> matches = new ArrayList<>();
            Files.walkFileTree(basePath, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (EXCLUDED_DIRS.contains(dir.getFileName()
                                                  .toString()) && !dir.equals(basePath)) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    var relative = basePath.relativize(file);
                    if (matcher.matches(relative) || matcher.matches(file))
                        matches.add(relative.toString());
                    return FileVisitResult.CONTINUE;
                }
            });
            if (matches.isEmpty()) return new ToolSuccess("No files matched pattern: " + pattern);
            matches.sort(String::compareTo);
            if (matches.size() > MAX_RESULTS) {
                int total = matches.size();
                var truncated = new ArrayList<>(matches.subList(0, MAX_RESULTS));
                truncated.add("... (" + (total - MAX_RESULTS) + " more results, refine your search)");
                return new ToolSuccess(String.join("\n", truncated));
            }
            return new ToolSuccess(String.join("\n", matches));
        } catch (IOException e) { return new ToolError("Glob search failed: " + e.getMessage()); }
    }
}
