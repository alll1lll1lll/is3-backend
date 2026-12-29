package ru.itmo.is2.dto.user;

import java.util.Date;

import lombok.AllArgsConstructor;
import lombok.Getter;
import ru.itmo.is2.model.Role;

@Getter
@AllArgsConstructor
public class UserDto {
    private Integer id;
    private String username;
    private Role role;
    private Date createdAt;
}
