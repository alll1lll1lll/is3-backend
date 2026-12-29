package ru.itmo.is2.dto.auth;

import java.time.Instant;

import lombok.Builder;
import lombok.Getter;
import ru.itmo.is2.model.Role;

@Getter
@Builder
public class AuthResponse {
    private final String tokenType;
    private final String accessToken;
    private final Instant accessTokenExpiresAt;
    private final Instant refreshTokenExpiresAt;
    private final String username;
    private final Role role;
}
