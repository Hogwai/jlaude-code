package com.jlaude.adapters.auth;

import com.jlaude.ports.AuthMode;
import com.jlaude.ports.AuthProvider;

public final class ApiKeyAuthProvider implements AuthProvider {

    private final String apiKey;

    public ApiKeyAuthProvider(String apiKey) {
        this.apiKey = apiKey;
    }

    @Override
    public String getToken() {
        return apiKey;
    }

    @Override
    public boolean isValid() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    public void refresh() {
        // No-op for API key auth
    }

    @Override
    public AuthMode mode() {
        return AuthMode.API_KEY;
    }
}
