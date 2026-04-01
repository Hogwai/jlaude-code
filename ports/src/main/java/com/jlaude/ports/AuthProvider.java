package com.jlaude.ports;

public interface AuthProvider {
    String getToken();
    boolean isValid();
    void refresh();
    AuthMode mode();
}
