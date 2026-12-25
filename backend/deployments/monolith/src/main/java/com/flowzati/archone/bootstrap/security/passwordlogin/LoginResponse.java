package com.flowzati.archone.bootstrap.security.passwordlogin;

import java.time.Instant;
import org.springframework.security.oauth2.jwt.Jwt;

record LoginResponse(String accessToken, Instant expiresAt) {

    static LoginResponse from(Jwt accessToken) {
        return new LoginResponse(accessToken.getTokenValue(), accessToken.getExpiresAt());
    }
}
