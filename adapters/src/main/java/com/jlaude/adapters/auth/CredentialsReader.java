package com.jlaude.adapters.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

public final class CredentialsReader {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private CredentialsReader() {}

    public static Optional<OAuthCredentials> read(Path credentialsFile) {
        if (!Files.exists(credentialsFile)) {
            return Optional.empty();
        }
        try {
            JsonNode root = MAPPER.readTree(credentialsFile.toFile());
            JsonNode oauth = root.get("claudeAiOauth");
            if (oauth == null || oauth.isMissingNode()) {
                return Optional.empty();
            }
            String accessToken = oauth.has("accessToken") ? oauth.get("accessToken").asText() : null;
            String refreshToken = oauth.has("refreshToken") ? oauth.get("refreshToken").asText() : null;
            long expiresAt = oauth.has("expiresAt") ? oauth.get("expiresAt").asLong() : 0;
            if (accessToken == null || refreshToken == null) {
                return Optional.empty();
            }
            return Optional.of(new OAuthCredentials(accessToken, refreshToken, expiresAt));
        } catch (Exception _) {
            return Optional.empty();
        }
    }
}
