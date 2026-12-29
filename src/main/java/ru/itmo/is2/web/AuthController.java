package ru.itmo.is2.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.itmo.is2.dto.auth.AuthResponse;
import ru.itmo.is2.dto.auth.CurrentUserDto;
import ru.itmo.is2.dto.auth.LoginRequest;
import ru.itmo.is2.dto.auth.RegisterRequest;
import ru.itmo.is2.model.AppUser;
import ru.itmo.is2.security.refresh.RefreshTokenCookie;
import ru.itmo.is2.security.user.CurrentUserService;
import ru.itmo.is2.service.AuthResult;
import ru.itmo.is2.service.AuthService;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final RefreshTokenCookie refreshTokenCookie;
    private final CurrentUserService currentUser;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return withCookie(HttpStatus.CREATED, authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return withCookie(HttpStatus.OK, authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken) {
        return withCookie(HttpStatus.OK, authService.refresh(refreshToken));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken) {
        authService.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.cleared().toString())
                .build();
    }

    @GetMapping("/me")
    public CurrentUserDto me() {
        AppUser user = currentUser.get();
        return new CurrentUserDto(user.getUsername(), user.getRole());
    }

    private ResponseEntity<AuthResponse> withCookie(HttpStatus status, AuthResult result) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.of(result.getRefreshToken()).toString())
                .body(result.getResponse());
    }
}
