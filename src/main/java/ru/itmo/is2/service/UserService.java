package ru.itmo.is2.service;

import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.is2.dto.user.UserDto;
import ru.itmo.is2.exception.BadRequestException;
import ru.itmo.is2.exception.ResourceNotFoundException;
import ru.itmo.is2.mapper.DtoMapper;
import ru.itmo.is2.model.AppUser;
import ru.itmo.is2.model.Role;
import ru.itmo.is2.repository.AppUserRepository;
import ru.itmo.is2.security.user.CurrentUserService;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class UserService {
    private final AppUserRepository userRepository;
    private final CurrentUserService currentUser;

    @Transactional(readOnly = true)
    public List<UserDto> findAll() {
        return userRepository.findAll(Sort.by("id")).stream()
                .map(DtoMapper::toDto)
                .toList();
    }

    public UserDto changeRole(String username, Role role) {
        AppUser user = userRepository.findByUsername(username)
                .orElseThrow(() -> ResourceNotFoundException.user(username));
        AppUser admin = currentUser.get();
        if (user.getId().equals(admin.getId()) && role != Role.ADMIN) {
            throw new BadRequestException("You cannot remove the administrator role from yourself");
        }
        setRole(user, role, admin.getUsername());
        return DtoMapper.toDto(user);
    }

    public void promoteToAdmin(Collection<String> usernames) {
        usernames.stream()
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .forEach(name -> userRepository.findByUsername(name).ifPresentOrElse(
                        user -> setRole(user, Role.ADMIN, "configuration"),
                        () -> log.atWarn()
                                .setMessage("Configured administrator is not registered")
                                .addKeyValue("username", name)
                                .log()));
    }

    private void setRole(AppUser user, Role role, String changedBy) {
        if (user.getRole() == role) {
            return;
        }
        user.setRole(role);
        userRepository.saveAndFlush(user);
        log.atInfo()
                .setMessage("User role changed")
                .addKeyValue("event", "role_changed")
                .addKeyValue("username", user.getUsername())
                .addKeyValue("role", role)
                .addKeyValue("changedBy", changedBy)
                .log();
    }
}
