package ru.itmo.is2.security.jwt;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {
    private String secret;
    private Duration accessTokenTtl;
    private Duration refreshTokenTtl;
    private String cleanupCron;
    private boolean cookieSecure = true;
}
