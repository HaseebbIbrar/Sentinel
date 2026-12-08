package com.sentinel.backend.service;

import com.sentinel.backend.config.ApiException;
import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.domain.AppUser;
import com.sentinel.backend.domain.Role;
import com.sentinel.backend.domain.Station;
import com.sentinel.backend.repo.StationRepository;
import com.sentinel.backend.repo.UserRepository;
import com.sentinel.backend.web.Dtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class AdminService {
    private final UserRepository users;
    private final StationRepository stations;
    private final PasswordEncoder encoder;
    private final NotificationService notify;

    public AdminService(UserRepository users, StationRepository stations, PasswordEncoder encoder,
                        NotificationService notify) {
        this.notify = notify;
        this.users = users;
        this.stations = stations;
        this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    public List<UserDto> users() {
        return users.findAllByOrderByRoleAscFullNameAsc().stream().map(Mapper::user).toList();
    }

    @Transactional
    public UserDto create(CreateUserRequest req) {
        Role role;
        try {
            role = Role.valueOf(req.role().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Unknown role " + req.role());
        }
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) throw new ApiException(HttpStatus.CONFLICT, "Email already in use");
        Station station = null;
        if (role == Role.OFFICER || role == Role.SUPERVISOR) {
            if (req.stationId() == null) throw ApiException.badRequest("Officers and supervisors need a station");
            station = stations.findById(req.stationId()).orElseThrow(() -> ApiException.notFound("Station"));
        }
        AppUser u = new AppUser();
        u.fullName = req.fullName().trim();
        u.email = email;
        u.passwordHash = encoder.encode(req.password());
        u.role = role;
        u.station = station;
        u.badgeNumber = req.badgeNumber();
        u.phone = req.phone();
        return Mapper.user(users.save(u));
    }

    @Transactional
    public UserDto setActive(AuthUser me, Long id, boolean active) {
        if (me.id().equals(id) && !active) throw ApiException.badRequest("You can't deactivate your own account");
        AppUser u = users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
        u.active = active;
        return Mapper.user(u);
    }

    /** Sets a temporary password; the user has to choose their own at the next sign-in. */
    @Transactional
    public UserDto resetPassword(AuthUser me, Long id, String newPassword) {
        AppUser u = users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
        if (me.id().equals(id)) throw ApiException.badRequest("Use Change password for your own account");
        u.passwordHash = encoder.encode(newPassword);
        u.mustChangePassword = true;
        notify.send(u, "ACCOUNT", "Password reset", "The administrator reset your password. Please choose a new one.", null, null);
        return Mapper.user(u);
    }

    @Transactional(readOnly = true)
    public List<StationDto> stations() {
        return stations.findAll().stream().map(Mapper::station).toList();
    }

    @Transactional
    public StationDto createStation(CreateStationRequest req) {
        return Mapper.station(stations.save(new Station(req.name().trim(), req.code().trim().toUpperCase(Locale.ROOT),
                req.address(), req.latitude(), req.longitude())));
    }

    @Transactional(readOnly = true)
    public List<UserDto> officersOf(AuthUser me, Long stationId) {
        Long sid = stationId != null ? stationId : me.stationId();
        if (me.is(Role.SUPERVISOR) && !sid.equals(me.stationId())) throw ApiException.forbidden("Not your station");
        return users.findByRoleAndStationIdAndActiveTrueOrderByFullName(Role.OFFICER, sid).stream()
                .map(Mapper::user).toList();
    }
}
