package com.jlaude.adapters.auth;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OAuthTokenRefresherTest {

    @Test
    void buildsCorrectFormBody() {
        String body = OAuthTokenRefresher.buildRefreshBody("my-refresh-token");

        assertThat(body).contains("grant_type=refresh_token");
        assertThat(body).contains("refresh_token=my-refresh-token");
        assertThat(body).contains("client_id=9d1c250a-e61b-44d9-88ed-5944d1962f5e");
    }

    @Test
    void parsesValidTokenResponse() {
        String json = """
                {
                  "access_token": "new-access",
                  "refresh_token": "new-refresh",
                  "expires_in": 3600
                }
                """;

        var creds = OAuthTokenRefresher.parseTokenResponse(json);

        assertThat(creds.accessToken()).isEqualTo("new-access");
        assertThat(creds.refreshToken()).isEqualTo("new-refresh");
        assertThat(creds.expiresAt()).isGreaterThan(System.currentTimeMillis());
    }

    @Test
    void throwsOnErrorResponse() {
        String json = """
                {
                  "error": "invalid_grant",
                  "error_description": "Token has been revoked"
                }
                """;

        assertThatThrownBy(() -> OAuthTokenRefresher.parseTokenResponse(json))
                .isInstanceOf(OAuthRefreshException.class)
                .hasMessageContaining("invalid_grant");
    }
}
