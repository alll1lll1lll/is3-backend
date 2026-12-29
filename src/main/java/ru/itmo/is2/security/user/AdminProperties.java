package ru.itmo.is2.security.user;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.admin")
public class AdminProperties {
    private List<String> usernames = new ArrayList<>();
}
