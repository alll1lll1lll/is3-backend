package ru.itmo.is2.dto.user;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import ru.itmo.is2.model.Role;

@Getter
@Setter
@NoArgsConstructor
public class RoleChangeRequest {
    @NotNull(message = "role is required")
    private Role role;
}
