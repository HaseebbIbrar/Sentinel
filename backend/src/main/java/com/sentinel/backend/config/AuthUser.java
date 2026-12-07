package com.sentinel.backend.config;

import com.sentinel.backend.domain.Role;

/** The signed-in user, as put on the request by {@link JwtAuthFilter}. */
public record AuthUser(Long id, String email, String fullName, Role role, Long stationId) {

    public boolean is(Role r) { return role == r; }
}
