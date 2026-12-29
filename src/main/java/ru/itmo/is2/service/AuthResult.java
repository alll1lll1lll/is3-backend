package ru.itmo.is2.service;

import lombok.AllArgsConstructor;
import lombok.Getter;
import ru.itmo.is2.dto.auth.AuthResponse;
import ru.itmo.is2.security.jwt.IssuedToken;

@Getter
@AllArgsConstructor
public class AuthResult {
    private final AuthResponse response;
    private final IssuedToken refreshToken;
}
