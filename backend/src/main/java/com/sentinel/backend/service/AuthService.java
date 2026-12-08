package com.sentinel.backend.service;

import com.sentinel.backend.config.ApiException;
import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.config.JwtService;
import com.sentinel.backend.domain.AppUser;
import com.sentinel.backend.domain.Role;
import com.sentinel.backend.repo.UserRepository;
import com.sentinel.backend.web.Dtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    /** Public sign-up is for citizens only. Officer accounts are created by an admin. */
    public AuthResponse registerCitizen(RegisterRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        AppUser u = new AppUser();
        u.fullName = req.fullName().trim();
        u.email = email;
        u.passwordHash = encoder.encode(req.password());
        u.role = Role.CITIZEN;
        u.phone = req.phone();
        users.save(u);
        return new AuthResponse(jwt.issue(u), Mapper.user(u));
    }

    public AuthResponse login(LoginRequest req) {
        AppUser u = users.findByEmailIgnoreCase(req.email().trim())
                .filter(x -> encoder.matches(req.password(), x.passwordHash))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Wrong email or password"));
        if (!u.active) throw new ApiException(HttpStatus.FORBIDDEN, "This account has been deactivated");
        return new AuthResponse(jwt.issue(u), Mapper.user(u));
    }

    @Transactional
    public UserDto changePassword(AuthUser me, ChangePasswordRequest req) {
        AppUser u = users.findById(me.id()).orElseThrow(() -> ApiException.notFound("User"));
        if (!encoder.matches(req.currentPassword(), u.passwordHash)) {
            throw ApiException.badRequest("Your current password isn't right");
        }
        if (req.currentPassword().equals(req.newPassword())) {
            throw ApiException.badRequest("Choose a password different from the current one");
        }
        u.passwordHash = encoder.encode(req.newPassword());
        u.mustChangePassword = false;
        return Mapper.user(u);
    }

    public UserDto me(AuthUser me) {
        return Mapper.user(users.findById(me.id()).orElseThrow(() -> ApiException.notFound("User")));
    }
}
