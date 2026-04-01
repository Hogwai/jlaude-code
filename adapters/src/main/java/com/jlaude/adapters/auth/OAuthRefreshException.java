package com.jlaude.adapters.auth;

public class OAuthRefreshException extends RuntimeException {
    public OAuthRefreshException(String message) {
        super(message);
    }

    public OAuthRefreshException(String message, Throwable cause) {
        super(message, cause);
    }
}
