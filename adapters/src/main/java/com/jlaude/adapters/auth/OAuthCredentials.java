package com.jlaude.adapters.auth;

public record OAuthCredentials(
        String accessToken,
        String refreshToken,
        long expiresAt
) {}
