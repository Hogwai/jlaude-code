package com.jlaude.adapters.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

public final class OAuthTokenRefresher {

    private static final String TOKEN_URL = "https://platform.claude.com/v1/oauth/token";
    private static final String CLIENT_ID = "9d1c250a-e61b-44d9-88ed-5944d1962f5e";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();
    private static final String KEY_REFRESH_TOKEN = "refresh_token";

    private OAuthTokenRefresher() {}

    public static OAuthCredentials refresh(String refreshToken) {
        try {
            var body = buildRefreshBody(refreshToken);
            var request = HttpRequest.newBuilder()
                    .uri(URI.create(TOKEN_URL))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            var response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new OAuthRefreshException(
                        "Token refresh failed (HTTP " + response.statusCode() + "): " + response.body());
            }
            return parseTokenResponse(response.body());
        } catch (IOException | InterruptedException e) {
            throw new OAuthRefreshException("Token refresh request failed", e);
        }
    }

    static String buildRefreshBody(String refreshToken) {
        return "grant_type=" + encode(KEY_REFRESH_TOKEN)
                + "&" + KEY_REFRESH_TOKEN + "=" + encode(refreshToken)
                + "&client_id=" + encode(CLIENT_ID);
    }

    static OAuthCredentials parseTokenResponse(String json) {
        try {
            JsonNode root = MAPPER.readTree(json);
            if (root.has("error")) {
                String error = root.get("error").asText();
                String desc = root.has("error_description")
                        ? root.get("error_description").asText() : "";
                throw new OAuthRefreshException("OAuth error: " + error + " - " + desc);
            }
            String accessToken = root.get("access_token").asText();
            String refreshToken = root.has(KEY_REFRESH_TOKEN)
                    ? root.get(KEY_REFRESH_TOKEN)
                          .asText() : null;
            long expiresIn = root.has("expires_in") ? root.get("expires_in").asLong() : 3600;
            long expiresAt = System.currentTimeMillis() + (expiresIn * 1000);
            return new OAuthCredentials(accessToken, refreshToken, expiresAt);
        } catch (OAuthRefreshException e) {
            throw e;
        } catch (Exception e) {
            throw new OAuthRefreshException("Failed to parse token response: " + json, e);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
