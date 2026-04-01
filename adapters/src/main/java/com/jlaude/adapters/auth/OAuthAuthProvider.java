package com.jlaude.adapters.auth;

import com.jlaude.ports.AuthMode;
import com.jlaude.ports.AuthProvider;

import java.nio.file.Path;

public final class OAuthAuthProvider implements AuthProvider {

    private static final long REFRESH_BUFFER_MS = 5 * 60 * 1000; // 5 minutes

    private final Path credentialsFile;
    private String accessToken;
    private String refreshToken;
    private long expiresAt;

    public OAuthAuthProvider(Path credentialsFile) {
        this.credentialsFile = credentialsFile;
        var creds = CredentialsReader.read(credentialsFile)
                .orElseThrow(() -> new IllegalStateException(
                        "No valid OAuth credentials found at " + credentialsFile));
        this.accessToken = creds.accessToken();
        this.refreshToken = creds.refreshToken();
        this.expiresAt = creds.expiresAt();
    }

    @Override
    public String getToken() {
        return accessToken;
    }

    @Override
    public boolean isValid() {
        return System.currentTimeMillis() + REFRESH_BUFFER_MS < expiresAt;
    }

    @Override
    public void refresh() {
        var newCreds = OAuthTokenRefresher.refresh(refreshToken);
        this.accessToken = newCreds.accessToken();
        if (newCreds.refreshToken() != null) {
            this.refreshToken = newCreds.refreshToken();
        }
        this.expiresAt = newCreds.expiresAt();
    }

    @Override
    public AuthMode mode() {
        return AuthMode.OAUTH;
    }
}
