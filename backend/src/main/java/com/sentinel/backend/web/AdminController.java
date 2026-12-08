package com.sentinel.backend.web;

import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.service.AdminService;
import com.sentinel.backend.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {
    private final AdminService admin;

    public AdminController(AdminService admin) { this.admin = admin; }

    @GetMapping("/users")
    public List<UserDto> users() { return admin.users(); }

    @PostMapping("/users")
    public UserDto create(@Valid @RequestBody CreateUserRequest req) { return admin.create(req); }

    @PostMapping("/users/{id}/active")
    public UserDto active(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @RequestBody ActiveRequest req) {
        return admin.setActive(me, id, req.active());
    }

    @PostMapping("/users/{id}/password")
    public UserDto resetPassword(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                 @Valid @RequestBody ResetPasswordRequest req) {
        return admin.resetPassword(me, id, req.newPassword());
    }

    @PostMapping("/stations")
    public StationDto createStation(@Valid @RequestBody CreateStationRequest req) { return admin.createStation(req); }
}
