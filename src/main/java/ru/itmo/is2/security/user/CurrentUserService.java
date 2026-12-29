package ru.itmo.is2.security.user;

import java.util.Objects;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ru.itmo.is2.exception.ForbiddenException;
import ru.itmo.is2.model.AppUser;
import ru.itmo.is2.model.Role;
import ru.itmo.is2.repository.AppUserRepository;

@Service
@RequiredArgsConstructor
public class CurrentUserService {
    private final AppUserRepository userRepository;

    @Transactional(readOnly = true)
    public AppUser get() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required");
        }
        return userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("User no longer exists"));
    }

    public void checkOwner(AppUser owner, String entity, Integer id) {
        AppUser current = get();
        if (current.getRole() == Role.ADMIN) {
            return;
        }
        if (owner == null || !Objects.equals(owner.getId(), current.getId())) {
            throw new ForbiddenException(entity + " #" + id + " belongs to another user");
        }
    }
}
