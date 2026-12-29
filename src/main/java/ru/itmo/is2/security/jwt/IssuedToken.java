package ru.itmo.is2.security.jwt;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class IssuedToken {
    private final String value;
    private final Instant expiresAt;
}
