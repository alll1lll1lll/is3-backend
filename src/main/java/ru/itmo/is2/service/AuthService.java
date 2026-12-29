package ru.itmo.is2.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.is2.dto.auth.AuthResponse;
import ru.itmo.is2.dto.auth.LoginRequest;
import ru.itmo.is2.dto.auth.RegisterRequest;
import ru.itmo.is2.exception.InvalidRefreshTokenException;
import ru.itmo.is2.exception.UsernameTakenException;
import ru.itmo.is2.model.AppUser;
import ru.itmo.is2.repository.AppUserRepository;
import ru.itmo.is2.security.jwt.IssuedToken;
import ru.itmo.is2.security.jwt.JwtService;
import ru.itmo.is2.security.refresh.RefreshTokenService;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {
    private static final String TOKEN_TYPE = "Bearer";

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    @Transactional
    public AuthResult register(RegisterRequest request) {
        String username = request.getUsername().trim();
        if (userRepository.existsByUsername(username)) {
            throw new UsernameTakenException(username);
        }
        AppUser user = userRepository.saveAndFlush(
                new AppUser(username, passwordEncoder.encode(request.getPassword())));
        logAuthEvent("user_registered", username);
        return issueTokens(user);
    }

    @Transactional
    public AuthResult login(LoginRequest request) {
        String username = request.getUsername().trim();
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, request.getPassword()));
        } catch (AuthenticationException e) {
            log.atWarn()
                    .setMessage("Login failed")
                    .addKeyValue("event", "login_failed")
                    .addKeyValue("username", username)
                    .addKeyValue("reason", e.getClass().getSimpleName())
                    .log();
            throw e;
        }
        AppUser user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BadCredentialsException("User not found"));
        logAuthEvent("login_succeeded", username);
        return issueTokens(user);
    }

    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public AuthResult refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new InvalidRefreshTokenException();
        }
        AppUser user = refreshTokenService.consume(refreshToken);
        logAuthEvent("tokens_refreshed", user.getUsername());
        return issueTokens(user);
    }

    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokenService.revoke(refreshToken)
                .ifPresent(username -> logAuthEvent("logged_out", username));
    }

    private static void logAuthEvent(String event, String username) {
        log.atInfo()
                .setMessage("Authentication event")
                .addKeyValue("event", event)
                .addKeyValue("username", username)
                .log();
    }

    private AuthResult issueTokens(AppUser user) {
        IssuedToken accessToken = jwtService.issueAccessToken(user.getUsername());
        IssuedToken refreshToken = refreshTokenService.issue(user);
        AuthResponse response = AuthResponse.builder()
                .tokenType(TOKEN_TYPE)
                .accessToken(accessToken.getValue())
                .accessTokenExpiresAt(accessToken.getExpiresAt())
                .refreshTokenExpiresAt(refreshToken.getExpiresAt())
                .username(user.getUsername())
                .role(user.getRole())
                .build();
        return new AuthResult(response, refreshToken);
    }
}
