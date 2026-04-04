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
import java.util.regex.Pattern;

public class GrepTool implements Tool {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_RESULTS = 200;
    private static final String PARAM_PATTERN = "pattern";
    private static final String PARAM_PATH = "path";
    private static final String PARAM_GLOB = "glob";
    private static final Set<String> EXCLUDED_DIRS = Set.of(
            ".git", "node_modules", "build", "target", ".gradle", ".idea", "out", "dist");

    @Override public String name() { return "grep"; }
    @Override public String displayName() { return "Grep"; }
    @Override public String description() { return "Searches file contents using regex patterns."; }
    @Override public String inputSchema() {
        return "{\"type\":\"object\",\"properties\":{\"pattern\":{\"type\":\"string\"},\"path\":{\"type\":\"string\"},\"glob\":{\"type\":\"string\"}},\"required\":[\"pattern\"]}";
    }
    @Override public PermissionLevel requiredPermission() { return PermissionLevel.ALWAYS_ALLOW; }

    @Override
    public ToolResult execute(String input, ToolContext context) {
        try {
            var node = MAPPER.readTree(input);
            var regex = Pattern.compile(node.get(PARAM_PATTERN)
                                            .asText());
            var basePath = node.has(PARAM_PATH) ? Path.of(node.get(PARAM_PATH)
                                                              .asText()) : Path.of(System.getProperty("user.dir"));
            PathMatcher globMatcher = node.has(PARAM_GLOB) ? FileSystems.getDefault()
                                                                        .getPathMatcher("glob:" + node.get(PARAM_GLOB)
                                                                                                      .asText()) : null;
            List<String> results = new ArrayList<>();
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
                    if (!attrs.isRegularFile()) return FileVisitResult.CONTINUE;
                    var relative = basePath.relativize(file);
                    if (globMatcher != null && !globMatcher.matches(relative)) return FileVisitResult.CONTINUE;
                    if (isBinary(file)) return FileVisitResult.CONTINUE;
                    try {
                        var lines = Files.readAllLines(file);
                        for (int i = 0; i < lines.size() && results.size() <= MAX_RESULTS; i++) {
                            if (regex.matcher(lines.get(i))
                                     .find()) {
                                results.add(relative + ":" + (i + 1) + ":" + lines.get(i));
                            }
                        }
                    } catch (IOException e) {
                        results.add("[skipped: " + relative + " (" + e.getMessage() + ")]");
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
            if (results.isEmpty()) return new ToolSuccess("No matches found.");
            if (results.size() > MAX_RESULTS) {
                int total = results.size();
                var truncated = new ArrayList<>(results.subList(0, MAX_RESULTS));
                truncated.add("... (" + (total - MAX_RESULTS) + " more results, refine your search)");
                return new ToolSuccess(String.join("\n", truncated));
            }
            return new ToolSuccess(String.join("\n", results));
        } catch (Exception e) { return new ToolError("Grep failed: " + e.getMessage()); }
    }

    private static boolean isBinary(Path file) {
        try (var is = Files.newInputStream(file)) {
            byte[] buf = new byte[512];
            int n = is.read(buf);
            if (n <= 0) return false;
            for (int i = 0; i < n; i++) {
                if (buf[i] == 0) return true;
            }
            return false;
        } catch (IOException _) {
            return true;
        }
    }
}
