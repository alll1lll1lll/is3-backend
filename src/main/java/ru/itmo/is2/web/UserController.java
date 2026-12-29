package ru.itmo.is2.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ru.itmo.is2.dto.user.RoleChangeRequest;
import ru.itmo.is2.dto.user.UserDto;
import ru.itmo.is2.service.UserService;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {
    private final UserService userService;

    @GetMapping
    public List<UserDto> list() {
        return userService.findAll();
    }

    @PutMapping("/{username}/role")
    public UserDto changeRole(@PathVariable String username, @Valid @RequestBody RoleChangeRequest request) {
        return userService.changeRole(username, request.getRole());
    }
}
