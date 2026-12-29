package ru.itmo.is2.security.user;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import ru.itmo.is2.service.UserService;

@Component
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {
    private final AdminProperties properties;
    private final UserService userService;

    @Override
    public void run(ApplicationArguments args) {
        userService.promoteToAdmin(properties.getUsernames());
    }
}
