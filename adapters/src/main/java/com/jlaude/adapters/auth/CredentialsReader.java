package com.jlaude.adapters.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

public final class CredentialsReader {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String KEY_OAUTH = "claudeAiOauth";
    private static final String KEY_ACCESS_TOKEN = "accessToken";
    private static final String KEY_REFRESH_TOKEN = "refreshToken";
    private static final String KEY_EXPIRES_AT = "expiresAt";

    private CredentialsReader() {}

    public static Optional<OAuthCredentials> read(Path credentialsFile) {
        if (!Files.exists(credentialsFile)) {
            return Optional.empty();
        }
        try {
            JsonNode root = MAPPER.readTree(credentialsFile.toFile());
            JsonNode oauth = root.get(KEY_OAUTH);
            if (oauth == null || oauth.isMissingNode()) {
                return Optional.empty();
            }
            String accessToken = oauth.has(KEY_ACCESS_TOKEN) ? oauth.get(KEY_ACCESS_TOKEN)
                                                                    .asText() : null;
            String refreshToken = oauth.has(KEY_REFRESH_TOKEN) ? oauth.get(KEY_REFRESH_TOKEN)
                                                                      .asText() : null;
            long expiresAt = oauth.has(KEY_EXPIRES_AT) ? oauth.get(KEY_EXPIRES_AT)
                                                              .asLong() : 0;
            if (accessToken == null || refreshToken == null) {
                return Optional.empty();
            }
            return Optional.of(new OAuthCredentials(accessToken, refreshToken, expiresAt));
        } catch (Exception e) {
            System.err.println("Warning: failed to read credentials from " + credentialsFile + ": " + e.getMessage());
            return Optional.empty();
        }
    }
}
