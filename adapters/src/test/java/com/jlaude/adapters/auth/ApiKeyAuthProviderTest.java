package com.jlaude.adapters.auth;

import com.jlaude.ports.AuthMode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApiKeyAuthProviderTest {

    @Test
    void returnsApiKeyAsToken() {
        var provider = new ApiKeyAuthProvider("sk-ant-test123");
        assertThat(provider.getToken()).isEqualTo("sk-ant-test123");
    }

    @Test
    void isValidWhenKeyNotBlank() {
        assertThat(new ApiKeyAuthProvider("sk-ant-test123").isValid()).isTrue();
        assertThat(new ApiKeyAuthProvider("").isValid()).isFalse();
        assertThat(new ApiKeyAuthProvider("  ").isValid()).isFalse();
    }

    @Test
    void modeIsApiKey() {
        var provider = new ApiKeyAuthProvider("sk-ant-test123");
        assertThat(provider.mode()).isEqualTo(AuthMode.API_KEY);
    }

    @Test
    void refreshIsNoOp() {
        var provider = new ApiKeyAuthProvider("sk-ant-test123");
        provider.refresh(); // should not throw
        assertThat(provider.getToken()).isEqualTo("sk-ant-test123");
    }
}
