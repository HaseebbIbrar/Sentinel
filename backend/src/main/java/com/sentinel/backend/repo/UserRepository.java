package com.sentinel.backend.repo;

import com.sentinel.backend.domain.AppUser;
import com.sentinel.backend.domain.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<AppUser> findByRoleAndStationIdAndActiveTrueOrderByFullName(Role role, Long stationId);

    List<AppUser> findAllByOrderByRoleAscFullNameAsc();

    long countByRole(Role role);

    List<AppUser> findByRoleAndActiveTrue(Role role);

    long countByRoleAndStationId(Role role, Long stationId);
}
