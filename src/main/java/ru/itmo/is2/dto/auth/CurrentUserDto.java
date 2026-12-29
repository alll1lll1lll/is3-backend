package ru.itmo.is2.dto.auth;

import lombok.AllArgsConstructor;
import lombok.Getter;
import ru.itmo.is2.model.Role;

@Getter
@AllArgsConstructor
public class CurrentUserDto {
    private String username;
    private Role role;
}
