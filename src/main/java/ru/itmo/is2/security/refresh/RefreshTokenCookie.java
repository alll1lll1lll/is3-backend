package ru.itmo.is2.security.refresh;

import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import ru.itmo.is2.security.jwt.IssuedToken;
import ru.itmo.is2.security.jwt.JwtProperties;

@Component
@RequiredArgsConstructor
public class RefreshTokenCookie {
    public static final String NAME = "refresh_token";
    private static final String PATH = "/api/auth";
    private static final String SAME_SITE = "Strict";

    private final JwtProperties properties;

    public ResponseCookie of(IssuedToken token) {
        Duration maxAge = Duration.between(Instant.now(), token.getExpiresAt());
        return base(token.getValue()).maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge).build();
    }

    public ResponseCookie cleared() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(properties.isCookieSecure())
                .sameSite(SAME_SITE)
                .path(PATH);
    }
}
